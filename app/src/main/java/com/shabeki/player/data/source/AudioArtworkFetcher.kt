package com.shabeki.player.data.source

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.core.graphics.drawable.toDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.request.Options
import java.io.File

/**
 * Custom Coil request key + fetcher for local audio files.
 * Prioritizes Android Q+ album/track thumbnails, then reliable FD-backed MediaMetadataRetriever
 * embedded ID3/FLAC artwork extraction, sibling folder cover images, and legacy albumart URI.
 */
data class LocalAudioCoverRequest(
    val trackContentUri: String,
    val albumArtUri: String?,
    val albumId: Long? = null,
    val targetSizePx: Int = 360,
    val localFilePath: String? = null
)

/**
 * Upgrades legacy or downscaled CDN cover URLs (Google/YouTube Music & Apple mzstatic)
 * so both freshly fetched and previously saved tracks render sharply at [targetSizePx].
 */
internal fun resolveArtworkDisplayUrl(rawUrl: String?, targetSizePx: Int): String? {
    val url = rawUrl?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val googlePx = when {
        targetSizePx >= 640 -> 1200
        targetSizePx >= 320 -> 720
        else -> 480
    }
    return when {
        url.contains("googleusercontent.com", ignoreCase = true) ||
            url.contains("ggpht.com", ignoreCase = true) -> {
            url.replace(Regex("""=w\d+-h\d+"""), "=w${googlePx}-h${googlePx}")
                .replace(Regex("""=s\d+\b"""), "=s$googlePx")
        }
        url.contains("mzstatic.com", ignoreCase = true) -> {
            val applePx = if (targetSizePx >= 480) 1000 else 500
            url.replace(Regex("""\d+x\d+bb"""), "${applePx}x${applePx}bb")
        }
        else -> url
    }
}

class LocalAudioCoverFetcher(
    private val context: Context,
    private val data: LocalAudioCoverRequest
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val resolver: ContentResolver = context.contentResolver
        val trackUri = Uri.parse(data.trackContentUri)
        val reqSize = data.targetSizePx.coerceIn(96, 1024)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (data.albumId != null && data.albumId > 0L) {
                val albumUri = ContentUris.withAppendedId(
                    MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI,
                    data.albumId
                )
                val albumBmp = runCatching {
                    resolver.loadThumbnail(albumUri, Size(reqSize, reqSize), null)
                }.getOrNull()
                if (albumBmp != null) {
                    return DrawableResult(
                        drawable = albumBmp.toDrawable(context.resources),
                        isSampled = true,
                        dataSource = DataSource.DISK
                    )
                }
            }

            val trackBmp = runCatching {
                resolver.loadThumbnail(trackUri, Size(reqSize, reqSize), null)
            }.getOrNull()
            if (trackBmp != null) {
                return DrawableResult(
                    drawable = trackBmp.toDrawable(context.resources),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        // Open via ContentResolver FileDescriptor first (most reliable on Android 10+ scoped storage),
        // then fall back to direct Uri or local path.
        val embedded = extractEmbeddedBitmap(resolver, trackUri, data.localFilePath, reqSize)
        if (embedded != null) {
            return DrawableResult(
                drawable = embedded.toDrawable(context.resources),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }

        val siblingBmp = extractSiblingFolderArtwork(data.localFilePath, reqSize)
        if (siblingBmp != null) {
            return DrawableResult(
                drawable = siblingBmp.toDrawable(context.resources),
                isSampled = true,
                dataSource = DataSource.DISK
            )
        }

        if (!data.albumArtUri.isNullOrBlank()) {
            val legacyBmp = runCatching {
                val artUri = Uri.parse(data.albumArtUri)
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(artUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
                opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, reqSize)
                opts.inJustDecodeBounds = false
                resolver.openInputStream(artUri)?.use { BitmapFactory.decodeStream(it, null, opts) }
            }.getOrNull()
            if (legacyBmp != null) {
                return DrawableResult(
                    drawable = legacyBmp.toDrawable(context.resources),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }

        return null
    }

    private fun extractEmbeddedBitmap(
        resolver: ContentResolver,
        trackUri: Uri,
        localFilePath: String?,
        reqSize: Int
    ): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            val loaded = runCatching {
                resolver.openFileDescriptor(trackUri, "r")?.use { pfd ->
                    retriever.setDataSource(pfd.fileDescriptor)
                    true
                } ?: false
            }.getOrDefault(false)

            val ready = loaded ||
                runCatching { retriever.setDataSource(context, trackUri); true }.getOrDefault(false) ||
                (!localFilePath.isNullOrBlank() && runCatching {
                    retriever.setDataSource(localFilePath)
                    true
                }.getOrDefault(false))

            if (ready) {
                retriever.embeddedPicture?.let { bytes -> decodeSampledByteArray(bytes, reqSize) }
            } else null
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractSiblingFolderArtwork(localFilePath: String?, reqSize: Int): Bitmap? {
        if (localFilePath.isNullOrBlank()) return null
        val audioFile = File(localFilePath)
        val parent = audioFile.parentFile ?: return null
        if (!parent.exists() || !parent.isDirectory) return null

        val stem = audioFile.nameWithoutExtension
        val candidates = listOf(
            "$stem.jpg", "$stem.jpeg", "$stem.png", "$stem.webp",
            "cover.jpg", "cover.jpeg", "cover.png", "Cover.jpg", "Cover.png",
            "folder.jpg", "folder.jpeg", "folder.png", "Folder.jpg",
            "front.jpg", "albumart.jpg", "AlbumArtSmall.jpg"
        )
        for (name in candidates) {
            val img = File(parent, name)
            if (img.exists() && img.isFile && img.canRead() && img.length() in 512L..15_000_000L) {
                val bmp = runCatching { decodeSampledFile(img, reqSize) }.getOrNull()
                if (bmp != null) return bmp
            }
        }
        return null
    }

    private fun decodeSampledFile(file: File, reqSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, opts)
        opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, reqSize)
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeFile(file.absolutePath, opts)
    }

    private fun decodeSampledByteArray(bytes: ByteArray, reqSize: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        opts.inSampleSize = computeInSampleSize(opts.outWidth, opts.outHeight, reqSize)
        opts.inJustDecodeBounds = false
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun computeInSampleSize(width: Int, height: Int, reqSize: Int): Int {
        var inSampleSize = 1
        if (height > reqSize || width > reqSize) {
            val halfHeight = height / 2
            val halfWidth = width / 2
            while ((halfHeight / inSampleSize) >= reqSize && (halfWidth / inSampleSize) >= reqSize) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    class Factory(private val context: Context) : Fetcher.Factory<LocalAudioCoverRequest> {
        override fun create(
            data: LocalAudioCoverRequest,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = LocalAudioCoverFetcher(context, data)
    }
}

/**
 * Resolves symbolic `nd-art://<coverId>` URIs dynamically via [NavidromeProvider]
 * so signed Subsonic auth URLs are never stored inside `Track` rows or exports.
 */
class NavidromeCoverFetcher(
    private val context: Context,
    private val httpClient: okhttp3.OkHttpClient,
    private val navidromeProvider: NavidromeProvider,
    private val rawUri: String
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val resolvedUrl = navidromeProvider.resolveCoverArtUrl(rawUri) ?: return null
        val req = okhttp3.Request.Builder()
            .url(resolvedUrl)
            .header("User-Agent", SHABEKI_USER_AGENT)
            .build()
        return kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (bytes.isEmpty()) return@withContext null
                val buffer = okio.Buffer().write(bytes)
                coil.fetch.SourceResult(
                    source = coil.decode.ImageSource(buffer, context = context),
                    mimeType = resp.header("Content-Type"),
                    dataSource = DataSource.NETWORK
                )
            }
        }
    }

    class UriFactory(
        private val httpClient: okhttp3.OkHttpClient,
        private val navidromeProvider: NavidromeProvider
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (data.scheme != NavidromeProvider.SYMBOLIC_ART_SCHEME) return null
            return NavidromeCoverFetcher(options.context, httpClient, navidromeProvider, data.toString())
        }
    }

    class StringFactory(
        private val httpClient: okhttp3.OkHttpClient,
        private val navidromeProvider: NavidromeProvider
    ) : Fetcher.Factory<String> {
        override fun create(data: String, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (!data.startsWith("${NavidromeProvider.SYMBOLIC_ART_SCHEME}://")) return null
            return NavidromeCoverFetcher(options.context, httpClient, navidromeProvider, data)
        }
    }
}

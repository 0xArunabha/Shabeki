package com.shabeki.player.data.source

import android.content.Context
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.shabeki.player.data.model.AudiobookChapter
import com.shabeki.player.data.model.BookImage
import com.shabeki.player.data.model.BookItem
import com.shabeki.player.data.model.BookMediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.TimeUnit

/**
 * Handles downloading, caching, and reading E-Books (EPUB / TXT) and Audiobook chapters
 * inside app-private storage (`sabeki_books_cache/`) for offline reading & listening.
 */
class BookCacheManager(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val canDownloadNow: () -> String? = { null },
    private val onCacheMutated: suspend (String?) -> Unit = {}
) {
    private val booksDir = File(context.filesDir, "sabeki_books_cache").apply { mkdirs() }
    val cacheDirectory: File
        get() = booksDir

    private val downloadClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private val _downloadingBookIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingBookIds: StateFlow<Set<String>> = _downloadingBookIds.asStateFlow()

    fun getCachedEbookFile(bookId: String, format: String): File {
        val ext = if (format.equals("EPUB", ignoreCase = true)) "epub" else "txt"
        return File(booksDir, "${safeFileKey(bookId)}.$ext")
    }

    private fun getBookImagesDir(bookId: String): File =
        File(booksDir, "${safeFileKey(bookId)}_imgs").apply { mkdirs() }

    private fun epubImageExtractor(bookId: String): (String, InputStream) -> BookImage? {
        val imagesDir = getBookImagesDir(bookId)
        return { zipPath, stream ->
            val ext = zipPath.substringAfterLast('.', "img").lowercase()
                .takeIf { it in setOf("jpg", "jpeg", "png", "webp", "gif") } ?: "img"
            val dest = File(imagesDir, "${zipPath.hashCode().toUInt()}.$ext")
            if (!dest.exists() || dest.length() == 0L) {
                val tmp = File(imagesDir, "${dest.name}.part")
                FileOutputStream(tmp).use { out -> stream.copyTo(out, bufferSize = 8192) }
                if (tmp.length() > 0L) {
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) {
                        tmp.copyTo(dest, overwrite = true)
                        tmp.delete()
                    }
                } else {
                    tmp.delete()
                }
            }
            if (dest.exists() && dest.length() > 0L) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(dest.absolutePath, bounds)
                BookImage(
                    path = dest.absolutePath,
                    width = bounds.outWidth.coerceAtLeast(0),
                    height = bounds.outHeight.coerceAtLeast(0)
                )
            } else {
                null
            }
        }
    }

    fun getCachedAudioChapterFile(bookId: String, chapterIndex: Int, streamUrl: String): File? {
        val dir = File(booksDir, safeFileKey(bookId))
        val ext = streamUrl.substringAfterLast('.').substringBefore('?').lowercase()
            .takeIf { it in setOf("mp3", "ogg", "m4b", "m4a") } ?: "mp3"
        val target = File(dir, "ch_${chapterIndex.toString().padStart(3, '0')}.$ext")
        return target.takeIf { it.exists() && it.length() > 1024L }
    }

    fun isBookDownloadedOffline(book: BookItem): Boolean {
        val local = book.localFilePath?.let(::File)
        if (local != null && local.exists()) {
            val valid = if (local.isDirectory) {
                local.listFiles()?.isNotEmpty() == true
            } else {
                local.length() > 0L && (!local.extension.equals("epub", true) || hasZipMagicHeader(local))
            }
            if (valid) return true
        }
        return if (book.mediaType == BookMediaType.EBOOK) {
            val f = getCachedEbookFile(book.id, book.sourceFormat)
            f.exists() && f.length() > 0L && (!f.extension.equals("epub", true) || hasZipMagicHeader(f))
        } else {
            val dir = File(booksDir, safeFileKey(book.id))
            dir.exists() && (dir.listFiles()?.any { it.isFile && !it.name.endsWith(".part") && it.length() > 1024L } == true)
        }
    }

    suspend fun cacheEbookIfNeeded(book: BookItem): File? = withContext(Dispatchers.IO) {
        val existingLocal = book.localFilePath?.let(::File)?.takeIf {
            it.exists() && it.length() > 0L && (!it.extension.equals("epub", true) || hasZipMagicHeader(it))
        }
        if (existingLocal != null) return@withContext existingLocal

        val cached = getCachedEbookFile(book.id, book.sourceFormat)
        if (cached.exists() && cached.length() > 0L) {
            if (!cached.extension.equals("epub", true) || hasZipMagicHeader(cached)) {
                return@withContext cached
            }
            runCatching { cached.delete() }
        }

        val url = book.downloadUrl ?: return@withContext null
        downloadToFile(book.id, url, cached)
    }

    suspend fun downloadBookOffline(book: BookItem): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            canDownloadNow()?.let { blockedReason -> error(blockedReason) }
            _downloadingBookIds.update { it + book.id }
            try {
                if (book.mediaType == BookMediaType.EBOOK) {
                    val file = cacheEbookIfNeeded(book)
                        ?: error("No downloadable EPUB/TXT source available for this edition.")
                    file.setLastModified(System.currentTimeMillis())
                    onCacheMutated(book.id)
                    file.absolutePath
                } else {
                    val chapters = book.chapters
                    if (chapters.isEmpty()) error("No audiobook chapter streams available.")
                    val dir = File(booksDir, safeFileKey(book.id)).apply { mkdirs() }
                    chapters.forEach { ch ->
                        val ext = ch.streamUrl.substringAfterLast('.').substringBefore('?').lowercase()
                            .takeIf { it in setOf("mp3", "ogg", "m4b", "m4a") } ?: "mp3"
                        val outFile = File(dir, "ch_${ch.index.toString().padStart(3, '0')}.$ext")
                        if (!outFile.exists() || outFile.length() < 1024L) {
                            downloadUrlToFile(ch.streamUrl, outFile)
                        }
                        outFile.setLastModified(System.currentTimeMillis())
                    }
                    onCacheMutated(book.id)
                    dir.absolutePath
                }
            } finally {
                _downloadingBookIds.update { it - book.id }
            }
        }
    }

    suspend fun parseEbookContent(book: BookItem): EpubTextParser.ParsedBookContent = withContext(Dispatchers.IO) {
        val extractor = epubImageExtractor(book.id)
        val localUri = book.localFilePath
        if (!localUri.isNullOrBlank() && localUri.startsWith("content://")) {
            val parsedFromContent = runCatching {
                context.contentResolver.openInputStream(Uri.parse(localUri))?.use { inp ->
                    if (book.sourceFormat.equals("EPUB", true)) {
                        EpubTextParser.parseEpub(inp, book.title, extractor)
                    } else {
                        EpubTextParser.parsePlainTextBook(readBoundedUtf8Text(inp), book.title)
                    }
                }
            }.getOrNull()
            if (parsedFromContent != null) return@withContext parsedFromContent
        }

        val file = cacheEbookIfNeeded(book)
            ?: error("Unable to open book file.")
        file.setLastModified(System.currentTimeMillis())
        val isZipEpub = hasZipMagicHeader(file)
        return@withContext if (isZipEpub || book.sourceFormat.equals("EPUB", true) || file.extension.equals("epub", true)) {
            FileInputStream(file).use { inp ->
                EpubTextParser.parseEpub(inp, book.title, extractor)
            }
        } else {
            val raw = FileInputStream(file).use { inp -> readBoundedUtf8Text(inp) }
            EpubTextParser.parsePlainTextBook(raw, book.title)
        }
    }

    suspend fun importLocalBook(uri: Uri, displayName: String?): BookItem? = withContext(Dispatchers.IO) {
        val name = displayName?.ifBlank { null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Book"
        val format = resolveEbookFormat(uri, name) ?: return@withContext null
        val id = "local_eb_${uri.toString().hashCode().toUInt()}"
        val destFile = copyAndParseEbook(id, format, uri, name.substringBeforeLast('.').replace('_', ' ').trim())
            ?: return@withContext null
        val parsed = destFile.second
        val targetFile = destFile.first
        val coverUri = parsed.coverImagePath?.let { path ->
            File(path).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() }
        }
        BookItem(
            id = id,
            archiveId = null,
            title = parsed.title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').replace('_', ' ').trim(),
            author = parsed.author?.takeIf { it.isNotBlank() } ?: "Local Edition",
            mediaType = BookMediaType.EBOOK,
            description = "${parsed.chapters.size} chapters.",
            coverUri = coverUri,
            sourceFormat = format,
            localFilePath = targetFile.absolutePath,
            chapterCount = parsed.chapters.size.coerceAtLeast(1),
            fileSizeBytes = targetFile.length(),
            addedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun attachLocalEbookToBook(
        book: BookItem,
        uri: Uri,
        displayName: String?
    ): BookItem? = withContext(Dispatchers.IO) {
        val name = displayName?.ifBlank { null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: ""
        val format = resolveEbookFormat(uri, name) ?: return@withContext null
        val result = copyAndParseEbook(book.id, format, uri, book.title) ?: return@withContext null
        val destFile = result.first
        val parsed = result.second
        val extractedCoverUri = if (book.coverUri.isNullOrBlank() && !parsed.coverImagePath.isNullOrBlank()) {
            File(parsed.coverImagePath).takeIf { it.exists() }?.let { Uri.fromFile(it).toString() }
        } else {
            book.coverUri
        }
        book.copy(
            mediaType = BookMediaType.EBOOK,
            coverUri = extractedCoverUri,
            sourceFormat = format,
            localFilePath = destFile.absolutePath,
            availabilityNote = "",
            chapterCount = parsed.chapters.size.coerceAtLeast(1),
            fileSizeBytes = destFile.length(),
            chapters = emptyList(),
            addedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun attachLocalAudioToBook(
        book: BookItem,
        files: List<Pair<Uri, String?>>
    ): BookItem? = withContext(Dispatchers.IO) {
        if (files.isEmpty()) return@withContext null
        val audioDir = File(booksDir, safeFileKey(book.id))
        val stagingDir = File(booksDir, "${safeFileKey(book.id)}.staging_${System.currentTimeMillis()}")
        stagingDir.mkdirs()

        try {
            val sortedInputs = files.sortedBy { (uri, name) ->
                (name ?: uri.lastPathSegment.orEmpty()).lowercase()
            }

            val stagedChapters = mutableListOf<AudiobookChapter>()
            var primaryFormat = "AUDIO"
            sortedInputs.forEachIndexed { idx, (uri, rawName) ->
                val name = rawName?.ifBlank { null }
                    ?: uri.lastPathSegment?.substringAfterLast('/')
                    ?: "Chapter ${idx + 1}"
                val ext = detectAudioExtension(name) ?: "mp3"
                if (idx == 0) primaryFormat = ext.uppercase()
                val stagedFile = File(stagingDir, "ch_${idx.toString().padStart(3, '0')}.$ext")
                val copied = runCatching {
                    context.contentResolver.openInputStream(uri)?.use { inp ->
                        FileOutputStream(stagedFile).use { out -> inp.copyTo(out) }
                        true
                    } ?: false
                }.getOrDefault(false)
                if (copied && stagedFile.length() > 0L) {
                    val durMs = readAudioDurationMs(stagedFile)
                    val cleanTitle = name.substringBeforeLast('.').replace('_', ' ').trim()
                        .ifBlank { "Chapter ${idx + 1}" }
                    val finalFile = File(audioDir, stagedFile.name)
                    stagedChapters += AudiobookChapter(
                        index = stagedChapters.size,
                        title = cleanTitle,
                        streamUrl = Uri.fromFile(finalFile).toString(),
                        durationMs = durMs,
                        sizeBytes = stagedFile.length()
                    )
                }
            }
            if (stagedChapters.isEmpty()) return@withContext null

            if (audioDir.exists()) audioDir.deleteRecursively()
            if (!stagingDir.renameTo(audioDir)) {
                audioDir.mkdirs()
                stagingDir.listFiles()?.forEach { f ->
                    f.copyTo(File(audioDir, f.name), overwrite = true)
                }
                stagingDir.deleteRecursively()
            }

            book.copy(
                mediaType = BookMediaType.AUDIOBOOK,
                sourceFormat = primaryFormat,
                localFilePath = audioDir.absolutePath,
                availabilityNote = "",
                chapterCount = stagedChapters.size,
                totalDurationMs = stagedChapters.sumOf { it.durationMs },
                fileSizeBytes = stagedChapters.sumOf { it.sizeBytes },
                chapters = stagedChapters,
                addedAtMs = System.currentTimeMillis()
            )
        } finally {
            if (stagingDir.exists()) stagingDir.deleteRecursively()
        }
    }

    private fun resolveEbookFormat(uri: Uri, name: String): String? {
        inferLocalBookFormat(name)?.let { return it }
        val mimeType = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        inferLocalBookFormat(name, mimeType)?.let { return it }
        val head = runCatching {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                val buf = ByteArray(8)
                val read = inp.read(buf)
                if (read > 0) buf.copyOf(read) else null
            }
        }.getOrNull()
        return inferLocalBookFormat(name, mimeType, head)
    }

    private fun detectAudioExtension(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext.takeIf { it in setOf("mp3", "m4b", "m4a", "aac", "ogg", "opus", "flac", "wav") }
    }

    private fun copyAndParseEbook(
        bookId: String,
        format: String,
        uri: Uri,
        fallbackTitle: String
    ): Pair<File, EpubTextParser.ParsedBookContent>? {
        val destFile = getCachedEbookFile(bookId, format)
        val copied = context.contentResolver.openInputStream(uri)?.use { inp ->
            FileOutputStream(destFile).use { out -> inp.copyTo(out) }
            true
        } ?: false
        if (!copied || !destFile.exists() || destFile.length() == 0L) return null

        val parsed = runCatching {
            if (format == "EPUB") {
                FileInputStream(destFile).use { EpubTextParser.parseEpub(it, fallbackTitle, epubImageExtractor(bookId)) }
            } else {
                EpubTextParser.parsePlainTextBook(destFile.readText(Charsets.UTF_8), fallbackTitle)
            }
        }.getOrNull()
        if (parsed == null || parsed.chapters.isEmpty()) {
            removeOfflineBook(bookId)
            return null
        }
        return destFile to parsed
    }

    private fun readAudioDurationMs(file: File): Long = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(file.absolutePath)
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 300_000L
        } finally {
            mmr.release()
        }
    }.getOrDefault(300_000L)

    fun removeOfflineBook(bookId: String) {
        getCachedEbookFile(bookId, "EPUB").delete()
        getCachedEbookFile(bookId, "TXT").delete()
        File(booksDir, safeFileKey(bookId)).deleteRecursively()
        File(booksDir, "${safeFileKey(bookId)}_imgs").deleteRecursively()
    }

    suspend fun totalCachedBytes(): Long = withContext(Dispatchers.IO) {
        booksDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun clearAllCachedBooks() = withContext(Dispatchers.IO) {
        booksDir.listFiles()?.forEach { it.deleteRecursively() }
        Unit
    }

    private fun downloadToFile(bookId: String, url: String, dest: File): File? {
        _downloadingBookIds.update { it + bookId }
        return try {
            downloadUrlToFile(url, dest)
            dest
        } catch (_: Throwable) {
            null
        } finally {
            _downloadingBookIds.update { it - bookId }
        }
    }

    private fun downloadUrlToFile(url: String, dest: File) {
        dest.parentFile?.mkdirs()
        val tmp = File(dest.parentFile, "${dest.name}.part")
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", SHABEKI_USER_AGENT)
                .build()
            downloadClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("Empty download body")
                body.byteStream().use { inp ->
                    FileOutputStream(tmp).use { out ->
                        inp.copyTo(out)
                    }
                }
            }
            if (dest.extension.equals("epub", ignoreCase = true) && !hasZipMagicHeader(tmp)) {
                error("Server did not return a valid EPUB package.")
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
            }
        } finally {
            runCatching { if (tmp.exists()) tmp.delete() }
        }
    }

    fun resolveChapterPlaybackUri(book: BookItem, chapter: AudiobookChapter): String {
        val local = getCachedAudioChapterFile(book.id, chapter.index, chapter.streamUrl)
        if (local != null) {
            local.setLastModified(System.currentTimeMillis())
        }
        return if (local != null) Uri.fromFile(local).toString() else chapter.streamUrl
    }

    private fun readBoundedUtf8Text(input: InputStream, maxBytes: Int = 16 * 1024 * 1024): String {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0
        while (total < maxBytes) {
            val toRead = minOf(buffer.size, maxBytes - total)
            val n = input.read(buffer, 0, toRead)
            if (n <= 0) break
            out.write(buffer, 0, n)
            total += n
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun safeFileKey(raw: String): String =
        Companion.safeFileKey(raw)

    companion object {
        fun safeFileKey(raw: String): String =
            raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")
    }
}

internal fun inferLocalBookFormat(
    fileName: String?,
    mimeType: String? = null,
    headBytes: ByteArray? = null
): String? {
    val cleanName = fileName?.trim().orEmpty()
    when {
        cleanName.endsWith(".epub", ignoreCase = true) -> return "EPUB"
        cleanName.endsWith(".txt", ignoreCase = true) -> return "TXT"
    }
    val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase().orEmpty()
    when (cleanMime) {
        "application/epub+zip", "application/x-epub+zip" -> return "EPUB"
        "text/plain" -> return "TXT"
    }
    if (headBytes != null &&
        headBytes.size >= 4 &&
        headBytes[0] == 0x50.toByte() &&
        headBytes[1] == 0x4B.toByte() &&
        headBytes[2] == 0x03.toByte() &&
        headBytes[3] == 0x04.toByte() &&
        (cleanMime.isEmpty() || cleanMime == "application/octet-stream" || cleanMime == "application/zip")
    ) {
        return "EPUB"
    }
    return null
}

internal fun formatBatchImportSummary(importedTitles: List<String>, skippedCount: Int): String = when {
    importedTitles.isEmpty() -> "Pick an EPUB or TXT file."
    importedTitles.size == 1 && skippedCount == 0 -> "Saved '${importedTitles.single()}'"
    importedTitles.size == 1 && skippedCount > 0 ->
        "Saved '${importedTitles.single()}'. $skippedCount unsupported skipped."
    skippedCount > 0 ->
        "Saved ${importedTitles.size} books. $skippedCount unsupported skipped."
    else -> "Saved ${importedTitles.size} books"
}

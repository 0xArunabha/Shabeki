package com.kissa.player.data.source

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.kissa.player.data.model.AudiobookChapter
import com.kissa.player.data.model.BookItem
import com.kissa.player.data.model.BookMediaType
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
import java.util.concurrent.TimeUnit

/**
 * Handles downloading, caching, and reading E-Books (EPUB / TXT) and Audiobook chapters
 * inside app-private storage (`sabeki_books_cache/`) for offline reading & listening.
 */
class BookCacheManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val booksDir = File(context.filesDir, "sabeki_books_cache").apply { mkdirs() }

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
            val valid = if (local.isDirectory) (local.listFiles()?.isNotEmpty() == true) else (local.length() > 0L)
            if (valid) return true
        }
        return if (book.mediaType == BookMediaType.EBOOK) {
            val f = getCachedEbookFile(book.id, book.sourceFormat)
            f.exists() && f.length() > 0L
        } else {
            val dir = File(booksDir, safeFileKey(book.id))
            dir.exists() && (dir.listFiles()?.isNotEmpty() == true)
        }
    }

    suspend fun cacheEbookIfNeeded(book: BookItem): File? = withContext(Dispatchers.IO) {
        val existingLocal = book.localFilePath?.let(::File)?.takeIf { it.exists() && it.length() > 0L }
        if (existingLocal != null) return@withContext existingLocal

        val cached = getCachedEbookFile(book.id, book.sourceFormat)
        if (cached.exists() && cached.length() > 0L) return@withContext cached

        val url = book.downloadUrl ?: return@withContext null
        downloadToFile(book.id, url, cached)
    }

    suspend fun downloadBookOffline(book: BookItem): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            _downloadingBookIds.update { it + book.id }
            try {
                if (book.mediaType == BookMediaType.EBOOK) {
                    val file = cacheEbookIfNeeded(book)
                        ?: error("No downloadable EPUB/TXT source available for this edition.")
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
                    }
                    dir.absolutePath
                }
            } finally {
                _downloadingBookIds.update { it - book.id }
            }
        }
    }

    suspend fun parseEbookContent(book: BookItem): EpubTextParser.ParsedBookContent = withContext(Dispatchers.IO) {
        val localUri = book.localFilePath
        if (!localUri.isNullOrBlank() && localUri.startsWith("content://")) {
            context.contentResolver.openInputStream(Uri.parse(localUri))?.use { inp ->
                return@withContext if (book.sourceFormat.equals("EPUB", true)) {
                    EpubTextParser.parseEpub(inp, book.title)
                } else {
                    EpubTextParser.parsePlainTextBook(inp.bufferedReader().readText(), book.title)
                }
            }
        }

        val file = cacheEbookIfNeeded(book)
            ?: error("Unable to open book file.")
        return@withContext if (book.sourceFormat.equals("EPUB", true) || file.extension.equals("epub", true)) {
            FileInputStream(file).use { inp ->
                EpubTextParser.parseEpub(inp, book.title)
            }
        } else {
            val raw = file.readText(Charsets.UTF_8)
            EpubTextParser.parsePlainTextBook(raw, book.title)
        }
    }

    suspend fun importLocalBook(uri: Uri, displayName: String?): BookItem? = withContext(Dispatchers.IO) {
        val name = displayName?.ifBlank { null } ?: uri.lastPathSegment?.substringAfterLast('/') ?: "Imported Book"
        val format = detectEbookFormat(name) ?: return@withContext null
        val id = "local_eb_${uri.toString().hashCode().toUInt()}"
        val destFile = copyAndParseEbook(id, format, uri, name.substringBeforeLast('.').replace('_', ' ').trim())
            ?: return@withContext null
        val parsed = destFile.second
        val targetFile = destFile.first
        BookItem(
            id = id,
            archiveId = null,
            title = parsed.title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').replace('_', ' ').trim(),
            author = parsed.author?.takeIf { it.isNotBlank() } ?: "Local Edition",
            mediaType = BookMediaType.EBOOK,
            description = "Imported local $format file · ${parsed.chapters.size} sections.",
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
        val format = detectEbookFormat(name) ?: return@withContext null
        val result = copyAndParseEbook(book.id, format, uri, book.title) ?: return@withContext null
        val destFile = result.first
        val parsed = result.second
        book.copy(
            mediaType = BookMediaType.EBOOK,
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
        if (audioDir.exists()) audioDir.deleteRecursively()
        audioDir.mkdirs()

        val sortedInputs = files.sortedBy { (uri, name) ->
            (name ?: uri.lastPathSegment.orEmpty()).lowercase()
        }

        val chapters = mutableListOf<AudiobookChapter>()
        var primaryFormat = "AUDIO"
        sortedInputs.forEachIndexed { idx, (uri, rawName) ->
            val name = rawName?.ifBlank { null }
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "Chapter ${idx + 1}"
            val ext = detectAudioExtension(name) ?: "mp3"
            if (idx == 0) primaryFormat = ext.uppercase()
            val outFile = File(audioDir, "ch_${idx.toString().padStart(3, '0')}.$ext")
            val copied = context.contentResolver.openInputStream(uri)?.use { inp ->
                FileOutputStream(outFile).use { out -> inp.copyTo(out) }
                true
            } ?: false
            if (copied && outFile.length() > 0L) {
                val durMs = readAudioDurationMs(outFile)
                val cleanTitle = name.substringBeforeLast('.').replace('_', ' ').trim()
                    .ifBlank { "Chapter ${idx + 1}" }
                chapters += AudiobookChapter(
                    index = chapters.size,
                    title = cleanTitle,
                    streamUrl = Uri.fromFile(outFile).toString(),
                    durationMs = durMs,
                    sizeBytes = outFile.length()
                )
            }
        }
        if (chapters.isEmpty()) return@withContext null

        book.copy(
            mediaType = BookMediaType.AUDIOBOOK,
            sourceFormat = primaryFormat,
            localFilePath = audioDir.absolutePath,
            availabilityNote = "",
            chapterCount = chapters.size,
            totalDurationMs = chapters.sumOf { it.durationMs },
            fileSizeBytes = chapters.sumOf { it.sizeBytes },
            chapters = chapters,
            addedAtMs = System.currentTimeMillis()
        )
    }

    private fun detectEbookFormat(name: String): String? = when {
        name.endsWith(".epub", ignoreCase = true) -> "EPUB"
        name.endsWith(".txt", ignoreCase = true) -> "TXT"
        else -> null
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
                FileInputStream(destFile).use { EpubTextParser.parseEpub(it, fallbackTitle) }
            } else {
                EpubTextParser.parsePlainTextBook(destFile.readText(Charsets.UTF_8), fallbackTitle)
            }
        }.getOrNull() ?: return null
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
    }

    fun totalCachedBytes(): Long {
        return booksDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun clearAllCachedBooks() {
        booksDir.listFiles()?.forEach { it.deleteRecursively() }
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
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ShabekiPlayer/1.0.0")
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
        if (dest.exists()) dest.delete()
        if (!tmp.renameTo(dest)) {
            tmp.copyTo(dest, overwrite = true)
            tmp.delete()
        }
    }

    fun resolveChapterPlaybackUri(book: BookItem, chapter: AudiobookChapter): String {
        val local = getCachedAudioChapterFile(book.id, chapter.index, chapter.streamUrl)
        return if (local != null) Uri.fromFile(local).toString() else chapter.streamUrl
    }

    private fun safeFileKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_")
}

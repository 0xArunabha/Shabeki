package com.kissa.player.data.source

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.kissa.player.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AppUpdateRelease(
    val versionName: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val assetName: String,
    val sizeBytes: Long
)

enum class AppUpdatePhase {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    PERMISSION_REQUIRED,
    ERROR
}

data class AppUpdateUiState(
    val isSheetVisible: Boolean = false,
    val phase: AppUpdatePhase = AppUpdatePhase.IDLE,
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val release: AppUpdateRelease? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = 0L,
    val downloadedFilePath: String? = null,
    val errorMessage: String? = null,
    val canInstallUpdates: Boolean = true,
    val pendingInstallAfterPermission: Boolean = false
)

sealed interface AppUpdateCheckOutcome {
    data class UpdateAvailable(val release: AppUpdateRelease) : AppUpdateCheckOutcome
    data object UpToDate : AppUpdateCheckOutcome
    data class Failed(val message: String) : AppUpdateCheckOutcome
}

private data class ParsedVersion(
    val segments: List<Int>,
    val isPreRelease: Boolean
)

/**
 * Checks GitHub Releases for newer Shabeki editions, downloads the release package with smooth
 * progress callbacks into cache, and opens Android's system installer via FileProvider.
 */
class AppUpdateManager(
    private val context: Context,
    private val httpClient: OkHttpClient
) {
    private val updatesDir: File
        get() = File(context.cacheDir, UPDATES_DIR_NAME).apply { mkdirs() }

    private val downloadClient: OkHttpClient by lazy {
        httpClient.newBuilder()
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME
    ): AppUpdateCheckOutcome = checkReleaseEndpoints(
        httpClient = httpClient,
        currentVersion = currentVersion,
        latestReleaseUrl = LATEST_RELEASE_API_URL,
        releasesListUrl = RELEASES_LIST_API_URL
    )

    suspend fun downloadReleaseApk(
        release: AppUpdateRelease,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = downloadApkToDir(
        httpClient = downloadClient,
        updatesDir = updatesDir,
        release = release,
        userAgentVersion = BuildConfig.VERSION_NAME,
        onProgress = onProgress
    )

    fun existingDownloadedFile(versionName: String, expectedSizeBytes: Long = 0L): File? {
        val file = File(updatesDir, sanitizeApkFileName(versionName))
        if (!file.exists() || file.length() <= 0L) return null
        if (expectedSizeBytes > 0L && file.length() != expectedSizeBytes) return null
        if (!hasZipMagicHeader(file)) {
            runCatching { file.delete() }
            return null
        }
        return file
    }

    fun canRequestPackageInstalls(): Boolean =
        runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)

    fun launchInstaller(apkFile: File): Boolean {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openInstallPermissionSettings(): Boolean {
        return runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        const val REPO_OWNER = "0xArunabha"
        const val REPO_NAME = "Shabeki"
        const val LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases/latest"
        const val RELEASES_LIST_API_URL =
            "https://api.github.com/repos/$REPO_OWNER/$REPO_NAME/releases?per_page=10"
        private const val UPDATES_DIR_NAME = "app_updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private val NO_STORE_CACHE_CONTROL = CacheControl.Builder()
            .noCache()
            .noStore()
            .build()

        internal suspend fun checkReleaseEndpoints(
            httpClient: OkHttpClient,
            currentVersion: String,
            latestReleaseUrl: String,
            releasesListUrl: String
        ): AppUpdateCheckOutcome = withContext(Dispatchers.IO) {
            try {
                executeApiGet(httpClient, latestReleaseUrl, currentVersion).use { response ->
                    when {
                        response.isSuccessful -> {
                            val body = response.body?.string().orEmpty()
                            if (body.isBlank()) {
                                AppUpdateCheckOutcome.UpToDate
                            } else {
                                val release = parseLatestReleaseJson(body, currentVersion)
                                if (release != null) {
                                    AppUpdateCheckOutcome.UpdateAvailable(release)
                                } else {
                                    AppUpdateCheckOutcome.UpToDate
                                }
                            }
                        }

                        // GitHub returns 404 on /releases/latest whenever a repo has 0 published
                        // stable releases (none created yet, or only drafts/pre-releases).
                        response.code == 404 -> {
                            checkFallbackReleasesList(httpClient, releasesListUrl, currentVersion)
                        }

                        response.code == 403 || response.code == 429 -> {
                            AppUpdateCheckOutcome.Failed(
                                "GitHub rate limit reached. Please try checking again in a few minutes."
                            )
                        }

                        else -> {
                            AppUpdateCheckOutcome.Failed(
                                "Couldn't check for updates right now (HTTP ${response.code}). Please try again in a moment."
                            )
                        }
                    }
                }
            } catch (_: IOException) {
                AppUpdateCheckOutcome.Failed(
                    "Couldn't reach the update service. Check your connection and try again."
                )
            } catch (_: Throwable) {
                AppUpdateCheckOutcome.Failed(
                    "Couldn't check for updates right now. Please try again in a moment."
                )
            }
        }

        private fun checkFallbackReleasesList(
            httpClient: OkHttpClient,
            releasesListUrl: String,
            currentVersion: String
        ): AppUpdateCheckOutcome {
            return executeApiGet(httpClient, releasesListUrl, currentVersion).use { fallback ->
                when {
                    fallback.isSuccessful -> {
                        val listBody = fallback.body?.string().orEmpty()
                        val release = parseReleasesArrayJson(listBody, currentVersion)
                        if (release != null) {
                            AppUpdateCheckOutcome.UpdateAvailable(release)
                        } else {
                            AppUpdateCheckOutcome.UpToDate
                        }
                    }

                    fallback.code == 403 || fallback.code == 429 -> {
                        AppUpdateCheckOutcome.Failed(
                            "GitHub rate limit reached. Please try checking again in a few minutes."
                        )
                    }

                    else -> {
                        AppUpdateCheckOutcome.Failed(
                            "Couldn't check for updates right now. Please try again in a moment."
                        )
                    }
                }
            }
        }

        private fun executeApiGet(
            httpClient: OkHttpClient,
            url: String,
            currentVersion: String
        ) = httpClient.newCall(
            Request.Builder()
                .url(url)
                .cacheControl(CacheControl.FORCE_NETWORK)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Shabeki-Android/$currentVersion")
                .build()
        ).execute()

        internal suspend fun downloadApkToDir(
            httpClient: OkHttpClient,
            updatesDir: File,
            release: AppUpdateRelease,
            userAgentVersion: String,
            onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
        ): Result<File> = withContext(Dispatchers.IO) {
            updatesDir.mkdirs()
            val safeName = sanitizeApkFileName(release.versionName)
            val targetFile = File(updatesDir, safeName)
            if (targetFile.exists() && targetFile.length() > 0L &&
                (release.sizeBytes <= 0L || targetFile.length() == release.sizeBytes) &&
                hasZipMagicHeader(targetFile)
            ) {
                onProgress(targetFile.length(), targetFile.length())
                return@withContext Result.success(targetFile)
            } else if (targetFile.exists()) {
                runCatching { targetFile.delete() }
            }

            // Remove older cached editions so update cache stays small.
            updatesDir.listFiles()?.forEach { file ->
                if (file.name != safeName) {
                    runCatching { file.delete() }
                }
            }

            val partFile = File(updatesDir, "$safeName.part")
            runCatching { partFile.delete() }

            val request = Request.Builder()
                .url(release.downloadUrl)
                .cacheControl(NO_STORE_CACHE_CONTROL)
                .header("User-Agent", "Shabeki-Android/$userAgentVersion")
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@withContext Result.failure(
                            IOException("Couldn't download the update right now. Please try again.")
                        )
                    }
                    val body = response.body ?: return@withContext Result.failure(
                        IOException("Couldn't download the update right now. Please try again.")
                    )
                    val totalBytes = body.contentLength().takeIf { it > 0L } ?: release.sizeBytes.coerceAtLeast(0L)
                    var downloaded = 0L
                    var lastEmitAt = 0L
                    var lastEmitPct = -1

                    onProgress(0L, totalBytes)

                    body.byteStream().use { input ->
                        FileOutputStream(partFile).use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                val read = input.read(buffer)
                                if (read < 0) break
                                output.write(buffer, 0, read)
                                downloaded += read

                                val now = System.currentTimeMillis()
                                val pct = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt() else -1
                                if (now - lastEmitAt >= 60L || (pct in 0..100 && pct != lastEmitPct)) {
                                    lastEmitAt = now
                                    lastEmitPct = pct
                                    onProgress(downloaded, totalBytes)
                                }
                            }
                            output.flush()
                        }
                    }

                    if (downloaded <= 0L || (totalBytes > 0L && downloaded < totalBytes)) {
                        runCatching { partFile.delete() }
                        return@withContext Result.failure(
                            IOException("Download was interrupted before finishing. Please try again.")
                        )
                    }

                    if (!hasZipMagicHeader(partFile)) {
                        runCatching { partFile.delete() }
                        return@withContext Result.failure(
                            IOException("Downloaded package is invalid or incomplete. Please try again.")
                        )
                    }

                    if (targetFile.exists()) targetFile.delete()
                    if (!partFile.renameTo(targetFile)) {
                        partFile.copyTo(targetFile, overwrite = true)
                        partFile.delete()
                    }
                    onProgress(downloaded, totalBytes.coerceAtLeast(downloaded))
                    Result.success(targetFile)
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                runCatching { partFile.delete() }
                throw ce
            } catch (_: Throwable) {
                runCatching { partFile.delete() }
                Result.failure(IOException("Couldn't finish the download. Check your connection and try again."))
            }
        }

        fun parseReleasesArrayJson(
            rawJson: String,
            currentVersion: String
        ): AppUpdateRelease? {
            val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return null
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val parsed = parseReleaseObject(obj, currentVersion)
                if (parsed != null) return parsed
            }
            return null
        }

        fun parseLatestReleaseJson(
            rawJson: String,
            currentVersion: String
        ): AppUpdateRelease? {
            val obj = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
            return parseReleaseObject(obj, currentVersion)
        }

        private fun parseReleaseObject(
            obj: JSONObject,
            currentVersion: String
        ): AppUpdateRelease? {
            if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) {
                return null
            }

            val tagName = obj.optString("tag_name").trim()
            val normalizedVersion = normalizeVersionLabel(tagName)
                .ifBlank { normalizeVersionLabel(obj.optString("name")) }
            if (normalizedVersion.isBlank() || !isNewerVersion(normalizedVersion, currentVersion)) {
                return null
            }

            val assets = obj.optJSONArray("assets") ?: return null
            var bestApkName = ""
            var bestApkUrl = ""
            var bestApkSize = 0L
            var fallbackApkName = ""
            var fallbackApkUrl = ""
            var fallbackApkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                val url = asset.optString("browser_download_url").trim()
                val size = asset.optLong("size", 0L).coerceAtLeast(0L)
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                if (!url.startsWith("https://", ignoreCase = true) &&
                    !url.startsWith("http://", ignoreCase = true)
                ) continue

                if (fallbackApkUrl.isBlank()) {
                    fallbackApkName = name
                    fallbackApkUrl = url
                    fallbackApkSize = size
                }
                val isDebugOrCi = name.contains("debug", ignoreCase = true) ||
                    name.contains(".ci", ignoreCase = true)
                if (!isDebugOrCi) {
                    bestApkName = name
                    bestApkUrl = url
                    bestApkSize = size
                    break
                }
            }

            val finalUrl = bestApkUrl.ifBlank { fallbackApkUrl }
            val finalName = bestApkName.ifBlank { fallbackApkName }
            val finalSize = if (bestApkUrl.isNotBlank()) bestApkSize else fallbackApkSize
            if (finalUrl.isBlank()) return null

            val rawTitle = obj.optString("name").trim()
            val cleanTitle = rawTitle
                .takeIf { it.isNotBlank() && !it.equals(tagName, ignoreCase = true) }
                ?: "Shabeki $normalizedVersion"

            return AppUpdateRelease(
                versionName = normalizedVersion,
                title = cleanTitle,
                notes = formatReleaseNotes(obj.optString("body")),
                downloadUrl = finalUrl,
                assetName = finalName,
                sizeBytes = finalSize
            )
        }

        fun normalizeVersionLabel(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isBlank()) return ""
            val match = Regex("""v?(\d+(?:\.\d+)+(?:[-+][A-Za-z0-9.]+)?)""").find(trimmed)
            return match?.groupValues?.getOrNull(1)?.trim().orEmpty()
        }

        fun isNewerVersion(candidateRaw: String, currentRaw: String): Boolean {
            val candidate = parseVersion(candidateRaw) ?: return false
            val current = parseVersion(currentRaw) ?: return false
            val maxLen = maxOf(candidate.segments.size, current.segments.size)
            for (i in 0 until maxLen) {
                val c = candidate.segments.getOrElse(i) { 0 }
                val cur = current.segments.getOrElse(i) { 0 }
                if (c != cur) return c > cur
            }
            // Final release (1.2.0) beats pre-release (1.2.0-rc1).
            return current.isPreRelease && !candidate.isPreRelease
        }

        private fun parseVersion(raw: String): ParsedVersion? {
            val normalized = normalizeVersionLabel(raw).ifBlank { raw.trim().removePrefix("v").removePrefix("V") }
            if (normalized.isBlank()) return null
            val beforePlus = normalized.substringBefore('+')
            val hasDash = '-' in beforePlus
            val core = beforePlus.substringBefore('-')
            val parts = core.split('.')
                .mapNotNull { it.trim().toIntOrNull() }
            if (parts.isEmpty()) return null
            return ParsedVersion(segments = parts, isPreRelease = hasDash)
        }

        fun formatReleaseNotes(rawBody: String): String {
            if (rawBody.isBlank()) {
                return "A fresh edition of Shabeki is ready with refinements and fixes."
            }
            val lines = rawBody
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .lines()
                .mapNotNull { line ->
                    var cleaned = line.trim()
                    if (cleaned.isBlank()) return@mapNotNull ""
                    // Strip headings, bold/italic markers, inline code ticks, and markdown links.
                    cleaned = cleaned.replace(Regex("^#{1,6}\\s+"), "")
                    cleaned = cleaned.replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
                    cleaned = cleaned.replace("**", "")
                        .replace("__", "")
                        .replace("`", "")
                    // Remove GitHub autogenerated PR boilerplate so notes read cleanly.
                    if (cleaned.equals("What's Changed", ignoreCase = true) ||
                        cleaned.startsWith("Full Changelog:", ignoreCase = true) ||
                        cleaned.startsWith("New Contributors", ignoreCase = true)
                    ) {
                        return@mapNotNull null
                    }
                    cleaned = cleaned.replace(Regex("""\s+by\s+@[\w-]+\s+in\s+https?://\S+$""", RegexOption.IGNORE_CASE), "")
                    cleaned = cleaned.replace(Regex("""\s+in\s+https?://\S+$""", RegexOption.IGNORE_CASE), "")
                    cleaned = cleaned.replace(Regex("^[-*]\\s+"), "• ")
                    cleaned.trim()
                }

            val collapsed = buildList {
                var lastBlank = true
                for (line in lines) {
                    if (line.isEmpty()) {
                        if (!lastBlank) {
                            add("")
                            lastBlank = true
                        }
                    } else {
                        add(line)
                        lastBlank = false
                    }
                }
            }.joinToString("\n").trim()

            return collapsed.ifBlank {
                "A fresh edition of Shabeki is ready with refinements and fixes."
            }
        }

        fun formatMegabytes(bytes: Long): String {
            if (bytes <= 0L) return ""
            val mb = bytes / (1024.0 * 1024.0)
            return String.format(Locale.US, "%.1f MB", mb)
        }

        private fun sanitizeApkFileName(versionName: String): String {
            val safe = versionName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            return "shabeki-$safe.apk"
        }
    }
}

internal fun hasZipMagicHeader(file: File): Boolean {
    if (!file.exists() || file.length() < 4L) return false
    return runCatching {
        file.inputStream().use { input ->
            val magic = ByteArray(4)
            input.read(magic) == 4 &&
                magic[0] == 0x50.toByte() &&
                magic[1] == 0x4B.toByte() &&
                magic[2] == 0x03.toByte() &&
                magic[3] == 0x04.toByte()
        }
    }.getOrDefault(false)
}

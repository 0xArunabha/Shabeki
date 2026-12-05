package com.shabeki.player.data.source

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.shabeki.player.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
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
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

data class AppUpdateRelease(
    val versionName: String,
    val title: String,
    val notes: String,
    val downloadUrl: String,
    val assetName: String,
    val sizeBytes: Long,
    val htmlUrl: String = ""
)

sealed interface InstallerLaunchOutcome {
    data object Launched : InstallerLaunchOutcome
    data class Failed(val userMessage: String) : InstallerLaunchOutcome
}

internal class NonRetryableUpdateDownloadException(
    message: String,
    val isMissingReleaseAsset: Boolean = false
) : IOException(message)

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
            .cache(null)
            .followSslRedirects(false)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(90, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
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

    fun launchInstaller(apkFile: File, launcherContext: Context? = null): Boolean =
        launchInstallerWithReason(apkFile, launcherContext) is InstallerLaunchOutcome.Launched

    fun launchInstallerWithReason(apkFile: File, launcherContext: Context? = null): InstallerLaunchOutcome {
        val signatureError = verifyDownloadedApk(apkFile)
        if (signatureError != null) {
            runCatching { apkFile.delete() }
            return InstallerLaunchOutcome.Failed(signatureError)
        }
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val activity = unwrapActivity(launcherContext)
            val host = activity ?: context
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, APK_MIME_TYPE)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (activity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            host.startActivity(intent)
            InstallerLaunchOutcome.Launched
        } catch (_: ActivityNotFoundException) {
            InstallerLaunchOutcome.Failed(
                "No Android installer could open this package. Use Download in Browser below to install directly."
            )
        } catch (_: SecurityException) {
            InstallerLaunchOutcome.Failed(
                "Android blocked opening the installer automatically. Tap Try Again, or use Download in Browser below."
            )
        } catch (err: Throwable) {
            InstallerLaunchOutcome.Failed(
                "Couldn't open the installer (${err.javaClass.simpleName}). Tap Try Again, or use Download in Browser below."
            )
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyDownloadedApk(apkFile: File): String? {
        if (!apkFile.exists() || !hasZipMagicHeader(apkFile)) {
            return "Downloaded update file is damaged. Try again."
        }
        val pm = context.packageManager
        val archiveInfo = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
            } else {
                pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull() ?: return "Could not verify the update file. Download it again."

        if (archiveInfo.packageName != context.packageName) {
            return "Update package does not match Shabeki."
        }

        val isDebugApp = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        if (!isDebugApp) {
            val installedDigests = installedSignatureDigests(pm, context.packageName)
            val archiveDigests = packageInfoSignatureDigests(archiveInfo)
            if (installedDigests.isEmpty() || archiveDigests.isEmpty() || installedDigests.intersect(archiveDigests).isEmpty()) {
                return "Update signature could not be verified. Download from GitHub instead."
            }
        }
        return null
    }

    @Suppress("DEPRECATION")
    private fun installedSignatureDigests(pm: PackageManager, pkg: String): Set<String> = runCatching {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES)
        }
        packageInfoSignatureDigests(info)
    }.getOrDefault(emptySet())

    @Suppress("DEPRECATION")
    private fun packageInfoSignatureDigests(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners ?: info.signatures
        } else {
            info.signatures
        } ?: return emptySet()
        val md = MessageDigest.getInstance("SHA-256")
        return sigs.map { sig ->
            md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun openReleaseInBrowser(release: AppUpdateRelease?, launcherContext: Context? = null): Boolean {
        val targetUrl = release?.htmlUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: release?.downloadUrl?.takeIf { it.startsWith("https://", ignoreCase = true) }
            ?: LATEST_RELEASE_WEB_URL
        return runCatching {
            val activity = unwrapActivity(launcherContext)
            val host = activity ?: context
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)).apply {
                if (activity == null) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            host.startActivity(intent)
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
        const val LATEST_RELEASE_WEB_URL =
            "https://github.com/$REPO_OWNER/$REPO_NAME/releases/latest"
        private const val UPDATES_DIR_NAME = "app_updates"
        private const val APK_MIME_TYPE = "application/vnd.android.package-archive"
        private const val MAX_DOWNLOAD_ATTEMPTS = 3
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
                                "GitHub rate limit reached. Try again in a few minutes."
                            )
                        }

                        else -> {
                            AppUpdateCheckOutcome.Failed(
                                "Could not check for updates (HTTP ${response.code}). Try again."
                            )
                        }
                    }
                }
            } catch (_: IOException) {
                AppUpdateCheckOutcome.Failed(
                    "Could not reach update service. Check your connection."
                )
            } catch (_: Throwable) {
                AppUpdateCheckOutcome.Failed(
                    "Could not check for updates right now. Try again."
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
                            "GitHub rate limit reached. Try again in a few minutes."
                        )
                    }

                    else -> {
                        AppUpdateCheckOutcome.Failed(
                            "Could not check for updates right now. Try again."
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

            val partFileName = "$safeName.part"
            updatesDir.listFiles()?.forEach { file ->
                if (file.name != safeName && file.name != partFileName) {
                    runCatching { file.delete() }
                }
            }

            val partFile = File(updatesDir, partFileName)
            if (partFile.exists()) {
                val invalidPartial = (partFile.length() >= 4L && !hasZipMagicHeader(partFile)) ||
                    (release.sizeBytes > 0L && partFile.length() >= release.sizeBytes)
                if (invalidPartial) {
                    runCatching { partFile.delete() }
                }
            }

            var lastFailure: IOException? = null
            for (attempt in 1..MAX_DOWNLOAD_ATTEMPTS) {
                currentCoroutineContext().ensureActive()
                val attemptResult = executeSingleDownloadAttempt(
                    httpClient = httpClient,
                    partFile = partFile,
                    targetFile = targetFile,
                    release = release,
                    userAgentVersion = userAgentVersion,
                    onProgress = onProgress
                )
                if (attemptResult.isSuccess) {
                    return@withContext attemptResult
                }
                val failure = attemptResult.exceptionOrNull()
                if (failure is kotlinx.coroutines.CancellationException) {
                    runCatching { partFile.delete() }
                    throw failure
                }
                if (failure is NonRetryableUpdateDownloadException) {
                    runCatching { partFile.delete() }
                    return@withContext Result.failure(failure)
                }
                lastFailure = failure as? IOException
                    ?: IOException("Couldn't finish the download (${failure?.javaClass?.simpleName ?: "error"}). Check your connection and try again.")
                if (attempt < MAX_DOWNLOAD_ATTEMPTS) {
                    delay(if (attempt == 1) 450L else 1200L)
                }
            }

            runCatching { partFile.delete() }
            Result.failure(
                lastFailure ?: IOException("Couldn't finish the download. Check your connection and try again.")
            )
        }

        private suspend fun executeSingleDownloadAttempt(
            httpClient: OkHttpClient,
            partFile: File,
            targetFile: File,
            release: AppUpdateRelease,
            userAgentVersion: String,
            onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
        ): Result<File> {
            val expectedHttps = release.downloadUrl.startsWith("https://", ignoreCase = true)
            val resumeOffset = if (partFile.exists() && partFile.length() >= 4L && hasZipMagicHeader(partFile)) {
                partFile.length()
            } else {
                if (partFile.exists()) runCatching { partFile.delete() }
                0L
            }

            val requestBuilder = Request.Builder()
                .url(release.downloadUrl)
                .cacheControl(NO_STORE_CACHE_CONTROL)
                .header("User-Agent", "Shabeki-Android/$userAgentVersion")
            if (resumeOffset > 0L) {
                requestBuilder.header("Range", "bytes=$resumeOffset-")
            }

            return try {
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (expectedHttps && response.request.url.scheme.equals("http", ignoreCase = true)) {
                        return Result.failure(
                            NonRetryableUpdateDownloadException(
                                "Your Wi-Fi network redirected the download to a sign-in page. Connect directly and try again."
                            )
                        )
                    }
                    if (response.code == 416 && resumeOffset > 0L) {
                        runCatching { partFile.delete() }
                        return Result.failure(
                            IOException("Restarting interrupted download from the beginning. Please try again.")
                        )
                    }
                    if (!response.isSuccessful) {
                        val msg = "Download failed (HTTP ${response.code}). Try again."
                        return if (response.code in setOf(400, 401, 403, 404, 410, 451)) {
                            Result.failure(
                                NonRetryableUpdateDownloadException(
                                    message = msg,
                                    isMissingReleaseAsset = response.code == 404 || response.code == 410
                                )
                            )
                        } else {
                            Result.failure(IOException(msg))
                        }
                    }

                    val contentType = response.header("Content-Type").orEmpty()
                    if (contentType.contains("text/html", ignoreCase = true)) {
                        return Result.failure(
                            NonRetryableUpdateDownloadException(
                                "Received a web page instead of the update file. Check Wi-Fi and try again."
                            )
                        )
                    }

                    val body = response.body ?: return Result.failure(
                        IOException("Download failed. Try again.")
                    )
                    val isPartialResume = response.code == 206 && resumeOffset > 0L &&
                        parseContentRangeStart(response.header("Content-Range")) == resumeOffset
                    val existingBytes = if (isPartialResume) resumeOffset else 0L
                    if (!isPartialResume && partFile.exists()) {
                        runCatching { partFile.delete() }
                    }

                    val contentRangeTotal = if (isPartialResume) {
                        parseContentRangeTotal(response.header("Content-Range"))
                    } else {
                        -1L
                    }
                    val reportedTotal = when {
                        contentRangeTotal > 0L -> contentRangeTotal
                        body.contentLength() > 0L -> existingBytes + body.contentLength()
                        else -> 0L
                    }
                    val totalBytes = maxOf(reportedTotal, release.sizeBytes.coerceAtLeast(0L))

                    var downloaded = existingBytes
                    var lastEmitAt = 0L
                    var lastEmitPct = -1
                    onProgress(downloaded, totalBytes)

                    body.byteStream().use { input ->
                        FileOutputStream(partFile, isPartialResume).use { output ->
                            try {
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
                            } finally {
                                runCatching { output.flush() }
                            }
                        }
                    }

                    if (downloaded <= 0L || (totalBytes > 0L && downloaded < totalBytes)) {
                        return Result.failure(
                            IOException("Download stopped before finishing ($downloaded bytes). Please try again.")
                        )
                    }

                    if (!hasZipMagicHeader(partFile)) {
                        runCatching { partFile.delete() }
                        return Result.failure(
                            NonRetryableUpdateDownloadException(
                                "Downloaded file is not a valid APK package (possible Wi-Fi sign-in or corrupted stream). Please try again."
                            )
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
                throw ce
            } catch (err: NonRetryableUpdateDownloadException) {
                Result.failure(err)
            } catch (err: Throwable) {
                Result.failure(
                    IOException(
                        "Couldn't finish the download (${err.javaClass.simpleName}). Check your connection and try again.",
                        err
                    )
                )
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
                if (!url.startsWith("https://", ignoreCase = true)) continue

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

            val htmlUrl = obj.optString("html_url").trim()
                .takeIf { it.startsWith("https://", ignoreCase = true) }
                ?: LATEST_RELEASE_WEB_URL

            return AppUpdateRelease(
                versionName = normalizedVersion,
                title = cleanTitle,
                notes = formatReleaseNotes(obj.optString("body")),
                downloadUrl = finalUrl,
                assetName = finalName,
                sizeBytes = finalSize,
                htmlUrl = htmlUrl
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

        private fun unwrapActivity(ctx: Context?): Activity? {
            var current = ctx
            var depth = 0
            while (current is ContextWrapper && depth < 12) {
                if (current is Activity) return current
                current = current.baseContext
                depth++
            }
            return current as? Activity
        }

        private fun parseContentRangeStart(header: String?): Long {
            val raw = header?.trim() ?: return -1L
            val match = Regex("""bytes\s+(\d+)-\d+/(\d+|\*)""", RegexOption.IGNORE_CASE).find(raw)
                ?: return -1L
            return match.groupValues[1].toLongOrNull() ?: -1L
        }

        private fun parseContentRangeTotal(header: String?): Long {
            val raw = header?.trim() ?: return -1L
            val match = Regex("""bytes\s+\d+-\d+/(\d+)""", RegexOption.IGNORE_CASE).find(raw)
                ?: return -1L
            return match.groupValues[1].toLongOrNull() ?: -1L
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

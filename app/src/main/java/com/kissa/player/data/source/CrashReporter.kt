package com.kissa.player.data.source

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.kissa.player.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CrashReportSummary(
    val recordedAtLabel: String,
    val previewLine: String,
    val fullText: String,
    val sizeBytes: Long
)

/**
 * Captures the most recent uncaught exception on-device under app-private storage so
 * a user can inspect and manually share it from Settings -> About. Nothing is ever sent automatically.
 */
object CrashReporter {

    private const val CRASH_DIR = "crash_reports"
    private const val CRASH_FILE = "last_crash_report.txt"
    private const val SHARE_FILE = "shabeki-crash-report.txt"
    private const val MAX_REPORT_CHARS = 32_000

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        val appContext = context.applicationContext ?: context
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                val reportText = formatCrashReport(
                    threadName = thread.name,
                    throwable = throwable,
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                    sdkInt = Build.VERSION.SDK_INT,
                    deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
                )
                saveCrashReportToFile(crashFile(appContext), reportText)
            }
            previousHandler?.uncaughtException(thread, throwable)
        }
        installed = true
    }

    fun crashFile(context: Context): File =
        File(File(context.filesDir, CRASH_DIR), CRASH_FILE)

    fun saveCrashReportToFile(file: File, reportText: String) {
        file.parentFile?.mkdirs()
        file.writeText(reportText.take(MAX_REPORT_CHARS), Charsets.UTF_8)
    }

    fun formatCrashReport(
        threadName: String,
        throwable: Throwable,
        versionName: String,
        versionCode: Int,
        sdkInt: Int,
        deviceLabel: String,
        timestampMs: Long = System.currentTimeMillis()
    ): String {
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date(timestampMs))
        val trace = throwable.stackTraceToString()
        return buildString {
            appendLine("Shabeki Crash Report")
            appendLine("Timestamp: $stamp")
            appendLine("App: $versionName ($versionCode)")
            appendLine("Device: ${deviceLabel.ifBlank { "Android" }} · SDK $sdkInt")
            appendLine("Thread: $threadName")
            appendLine("Exception: ${throwable::class.java.name}: ${throwable.message.orEmpty()}")
            appendLine()
            append(trace)
        }.take(MAX_REPORT_CHARS)
    }

    fun readSummary(file: File): CrashReportSummary? {
        if (!file.exists() || file.length() <= 0L) return null
        val text = runCatching { file.readText(Charsets.UTF_8) }.getOrNull()?.takeIf { it.isNotBlank() }
            ?: return null
        val lines = text.lineSequence().toList()
        val stampLine = lines.firstOrNull { it.startsWith("Timestamp:") }
            ?.removePrefix("Timestamp:")
            ?.trim()
            ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date(file.lastModified()))
        val excLine = lines.firstOrNull { it.startsWith("Exception:") }
            ?.removePrefix("Exception:")
            ?.trim()
            ?.take(140)
            ?: lines.firstOrNull()?.take(140).orEmpty()
        return CrashReportSummary(
            recordedAtLabel = stampLine,
            previewLine = excLine,
            fullText = text,
            sizeBytes = file.length()
        )
    }

    suspend fun readLastCrashReportAsync(context: Context): CrashReportSummary? =
        withContext(Dispatchers.IO) { readLastCrashReport(context) }

    suspend fun clearLastCrashReportAsync(context: Context) {
        withContext(Dispatchers.IO) { clearLastCrashReport(context) }
    }

    suspend fun buildShareIntentAsync(context: Context): Result<Intent> =
        withContext(Dispatchers.IO) { buildShareIntent(context) }

    fun readLastCrashReport(context: Context): CrashReportSummary? =
        readSummary(crashFile(context))

    fun clearLastCrashReport(context: Context) {
        crashFile(context).delete()
        File(File(context.cacheDir, CRASH_DIR), SHARE_FILE).delete()
    }

    fun buildShareIntent(context: Context): Result<Intent> = runCatching {
        val src = crashFile(context)
        if (!src.exists() || src.length() <= 0L) {
            error("No crash report stored on this device.")
        }
        val shareDir = File(context.cacheDir, CRASH_DIR).apply { mkdirs() }
        val shareFile = File(shareDir, SHARE_FILE)
        src.copyTo(shareFile, overwrite = true)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Shabeki ${BuildConfig.VERSION_NAME} Crash Report")
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_TEXT,
                "Shabeki v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) local crash report"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        Intent.createChooser(sendIntent, "Share crash report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
}

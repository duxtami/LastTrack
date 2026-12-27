package LasTrack.duxtami.app.ui.logs

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Lightweight, zero-dependency crash & diagnostic logger persisted locally inside `filesDir/logs/`.
 * Captures uncaught exceptions (with device/app header & full stack trace) plus key navigation/map events
 * so users can inspect, copy, or share logs directly from Settings.
 */
object AppLogger {
    private const val TAG = "LastTrack"
    private const val DIR_NAME = "logs"
    private const val LOG_FILE_NAME = "lasttrack_logs.txt"
    private const val CRASH_FLAG_FILE = "has_recent_crash.flag"
    private const val MAX_LOG_BYTES = 200 * 1024L // ~200 KB cap

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var installed = false

    private val lock = Any()
    private val writer = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "LastTrack-Logger").apply { isDaemon = true }
    }

    private fun logFile(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME).also { it.mkdirs() }
        return File(dir, LOG_FILE_NAME)
    }

    private fun crashFlagFile(context: Context): File {
        val dir = File(context.filesDir, DIR_NAME).also { it.mkdirs() }
        return File(dir, CRASH_FLAG_FILE)
    }

    private fun timestamp(): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(Date())

    private fun deviceHeader(context: Context): String {
        val pkgInfo = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
        val version = pkgInfo?.versionName ?: "unknown"
        val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pkgInfo?.longVersionCode ?: -1L
        } else {
            @Suppress("DEPRECATION")
            pkgInfo?.versionCode?.toLong() ?: -1L
        }
        return "App: LastTrack v$version ($versionCode) | Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) | ${Build.MANUFACTURER} ${Build.MODEL}"
    }

    fun install(context: Context) {
        appContext = context.applicationContext
        if (installed) return
        installed = true

        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrash(context.applicationContext, thread, throwable)
            } catch (_: Throwable) {
                // Never swallow the real crash if logging fails
            } finally {
                previousHandler?.uncaughtException(thread, throwable)
            }
        }
        i("App", "Started — ${deviceHeader(context.applicationContext)}")
    }

    private fun writeCrash(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val entry = buildString {
            append("\n========================================\n")
            append("[${timestamp()}] FATAL CRASH on thread '${thread.name}'\n")
            append("${deviceHeader(context)}\n")
            append(sw.toString())
            append("========================================\n")
        }
        synchronized(lock) {
            appendLocked(context, entry)
            runCatching { crashFlagFile(context).writeText(timestamp()) }
        }
        Log.e(TAG, entry)
    }

    fun i(tag: String, message: String) {
        Log.i("$TAG/$tag", message)
        val ctx = appContext ?: return
        appendAsync(ctx, "[${timestamp()}] I/$tag: $message\n")
    }

    fun w(tag: String, message: String, throwable: Throwable? = null) {
        Log.w("$TAG/$tag", message, throwable)
        val ctx = appContext ?: return
        val extra = throwable?.let { "\n${Log.getStackTraceString(it)}" }.orEmpty()
        appendAsync(ctx, "[${timestamp()}] W/$tag: $message$extra\n")
    }

    fun e(tag: String, message: String, throwable: Throwable? = null) {
        Log.e("$TAG/$tag", message, throwable)
        val ctx = appContext ?: return
        val extra = throwable?.let { "\n${Log.getStackTraceString(it)}" }.orEmpty()
        appendAsync(ctx, "[${timestamp()}] E/$tag: $message$extra\n")
    }

    fun hasRecentCrash(context: Context): Boolean =
        runCatching { crashFlagFile(context).exists() }.getOrDefault(false)

    fun readLogs(context: Context): String = synchronized(lock) {
        runCatching {
            val file = logFile(context)
            if (file.exists()) file.readText() else ""
        }.getOrDefault("")
    }

    fun clearLogs(context: Context) = synchronized(lock) {
        runCatching { logFile(context).delete() }
        runCatching { crashFlagFile(context).delete() }
    }

    private fun appendAsync(context: Context, text: String) {
        runCatching {
            writer.execute {
                runCatching {
                    synchronized(lock) {
                        appendLocked(context, text)
                    }
                }
            }
        }
    }

    private fun appendLocked(context: Context, text: String) {
        val file = logFile(context)
        if (file.exists() && file.length() > MAX_LOG_BYTES) {
            val existing = runCatching { file.readText() }.getOrDefault("")
            val kept = if (existing.length > MAX_LOG_BYTES / 2) {
                existing.takeLast((MAX_LOG_BYTES / 2).toInt())
            } else {
                existing
            }
            file.writeText("--- Older logs trimmed ---\n$kept")
        }
        file.appendText(text)
    }
}

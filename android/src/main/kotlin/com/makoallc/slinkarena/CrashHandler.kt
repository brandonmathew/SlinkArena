package com.makoallc.slinkarena

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Own crash handler (plan §8, day-1 integration). An uncaught exception
 * writes a full report — stack trace, app version, device/Android versions,
 * timestamp — to internal storage. On the next launch [hasCrash] is true and
 * the launcher activity routes to the crash screen (restart / view).
 */
object CrashHandler {
    private const val DIR = "crashes"
    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appContext = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeReport(appContext, thread, throwable)
            } catch (_: Exception) {
                // Never let the crash handler crash the crash path.
            }
            previous?.uncaughtException(thread, throwable)
        }
    }

    private fun crashFile(context: Context): File =
        File(File(context.filesDir, DIR).apply { mkdirs() }, FILE_NAME)

    private fun writeReport(context: Context, thread: Thread, throwable: Throwable) {
        val sw = StringWriter()
        throwable.printStackTrace(PrintWriter(sw))
        val ts = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val report = buildString {
            appendLine("Slink Arena crash report")
            appendLine("Time: $ts")
            appendLine("App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            appendLine(sw.toString())
        }
        crashFile(context).writeText(report)
        AppLogger.log("Crash", "crash report written: ${throwable.javaClass.simpleName}: ${throwable.message}")
    }

    fun hasCrash(context: Context): Boolean = crashFile(context).exists()

    fun readCrash(context: Context): String =
        try { crashFile(context).readText() } catch (e: Exception) { "(could not read crash report: $e)" }

    fun clearCrash(context: Context) {
        try { crashFile(context).delete() } catch (_: Exception) {}
    }
}

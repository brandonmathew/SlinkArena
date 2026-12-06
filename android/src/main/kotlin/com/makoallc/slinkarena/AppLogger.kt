package com.makoallc.slinkarena

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * File-based logger (plan §8, day-1 integration). Writes `slink-arena.log`
 * to the app's external files dir (falling back to internal storage), with
 * size-based rotation: at [MAX_BYTES] the current file becomes
 * `slink-arena.log.1` and a fresh file is started. Every system logs through
 * here from the first commit.
 */
object AppLogger {
    private const val TAG = "SlinkArena"
    private const val FILE_NAME = "slink-arena.log"
    private const val MAX_BYTES = 512 * 1024L

    @Volatile private var logFile: File? = null
    private val timeFmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun init(context: Context) {
        if (logFile != null) return
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        logFile = File(dir, FILE_NAME)
        log("Logger", "initialised, log file: ${logFile?.absolutePath}")
    }

    fun logFilePath(): String = logFile?.absolutePath ?: "(logger not initialised)"

    @Synchronized
    fun log(tag: String, message: String) {
        val line = "${timeFmt.format(Date())} [$tag] $message"
        Log.d(TAG, line)
        val f = logFile ?: return
        try {
            if (f.exists() && f.length() > MAX_BYTES) {
                val backup = File(f.parentFile, "$FILE_NAME.1")
                if (backup.exists()) backup.delete()
                f.renameTo(backup)
            }
            f.appendText(line + "\n")
        } catch (e: Exception) {
            Log.e(TAG, "failed to write log", e)
        }
    }
}

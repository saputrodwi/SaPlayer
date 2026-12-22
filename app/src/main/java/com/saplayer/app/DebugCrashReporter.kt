package com.saplayer.app

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * Debug-only crash logger. Fatal exceptions are written to `filesDir/crash_last.txt` before the
 * original handler terminates the process; the next launch can display and delete that report.
 */
object DebugCrashReporter {

    private const val CRASH_FILE_NAME = "crash_last.txt"

    fun install(application: Application) {
        if (!BuildConfig.DEBUG) return
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                writeCrash(application, thread, throwable)
            } catch (_: Throwable) {
                // Never mask the original crash if logging itself fails.
            }
            if (previousHandler != null) {
                previousHandler.uncaughtException(thread, throwable)
            } else {
                android.os.Process.killProcess(android.os.Process.myPid())
                exitProcess(10)
            }
        }
    }

    fun readReport(context: Context): String? {
        if (!BuildConfig.DEBUG) return null
        return try {
            File(context.filesDir, CRASH_FILE_NAME)
                .takeIf { it.isFile }
                ?.readText()
                ?.takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    fun clearReport(context: Context) {
        if (!BuildConfig.DEBUG) return
        try {
            File(context.filesDir, CRASH_FILE_NAME).delete()
        } catch (_: Throwable) {
            // Best effort cleanup; a stale report is harmless on the next launch.
        }
    }

    fun copyToClipboard(context: Context, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("SaPlayer crash", text))
        } catch (_: Throwable) {
            // Clipboard may be unavailable while the device is in a restricted state.
        }
    }

    private fun writeCrash(application: Application, thread: Thread, throwable: Throwable) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS Z", Locale.US).format(Date())
        val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        val report = buildString {
            appendLine("Time: $timestamp")
            appendLine("Version: $version")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (API ${Build.VERSION.SDK_INT})")
            appendLine("Thread: ${thread.name}")
            appendLine()
            append(throwable.stackTraceToString())
        }
        val target = File(application.filesDir, CRASH_FILE_NAME)
        val temporary = File(application.filesDir, "$CRASH_FILE_NAME.tmp")
        temporary.writeText(report)
        if (!temporary.renameTo(target)) {
            target.writeText(report)
            temporary.delete()
        }
    }
}

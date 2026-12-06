package com.dinesh.raindrop.platform

import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant

/**
 * Remembers the last crash, so the next launch can offer a way out (try again, or sign out)
 * instead of crashing the same way on every start. The report stays in the app's private
 * storage until the user copies or dismisses it; it holds the stack trace and the device's
 * Android version, never the token.
 */
object CrashGuard {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { file(app).writeText(report(app, thread, error)) }
            previous?.uncaughtException(thread, error)
        }
    }

    /** The report of a crash the user hasn't seen yet, or null. */
    fun pending(context: Context): String? =
        runCatching { file(context).takeIf { it.exists() }?.readText() }.getOrNull()

    fun dismiss(context: Context) {
        runCatching { file(context).delete() }
    }

    private fun file(context: Context) = File(context.applicationContext.filesDir, FILE)

    private fun report(context: Context, thread: Thread, error: Throwable): String {
        val version = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return buildString {
            appendLine("Raindrop ${version ?: "?"} on Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.MANUFACTURER} ${Build.MODEL}")
            appendLine("At ${Instant.now()} on thread ${thread.name}")
            appendLine()
            append(trace.take(12_000))
        }
    }
}

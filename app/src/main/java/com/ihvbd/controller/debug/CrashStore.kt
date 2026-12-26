package com.ihvbd.controller.debug

import android.content.Context
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CrashStore {
    private const val FILE_NAME = "last-crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(app, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? {
        val file = File(context.applicationContext.filesDir, FILE_NAME)
        return file.takeIf { it.isFile }?.readText()
    }

    fun write(context: Context, thread: Thread, error: Throwable) {
        val utc = SimpleDateFormat("yyyy-MM-dd HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val stack = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val text = buildString {
            appendLine("timestampUtc=${utc.format(Date())}")
            appendLine("thread=${thread.name}")
            appendLine("exception=${error.javaClass.name}")
            appendLine("message=${error.message ?: "-"}")
            appendLine("--- stack ---")
            append(stack)
        }
        File(context.applicationContext.filesDir, FILE_NAME).writeText(text)
        AppEventLog.add("crash", "${error.javaClass.simpleName}: ${error.message}")
    }
}

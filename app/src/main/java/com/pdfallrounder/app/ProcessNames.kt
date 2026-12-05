package com.pdfallrounder.app

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Process
import java.io.File

/** Works out which process this is, so helper processes such as `:regex` skip app start-up work. */
internal object ProcessNames {
    /** Name of the current process, or null if every method fails. */
    fun current(app: Application, sdkInt: Int = Build.VERSION.SDK_INT): String? = resolve(
        sdkInt,
        apiName = {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) Application.getProcessName() else null
        },
        cmdline = { readCmdline() },
        activityManager = { fromActivityManager(app) },
    )

    /** API 28+ asks the framework; older versions read /proc/self/cmdline, then ActivityManager. */
    fun resolve(
        sdkInt: Int,
        apiName: () -> String?,
        cmdline: () -> String?,
        activityManager: () -> String?,
    ): String? {
        val sources = if (sdkInt >= Build.VERSION_CODES.P) {
            listOf(apiName, cmdline, activityManager)
        } else {
            listOf(cmdline, activityManager)
        }
        for (source in sources) {
            val name = try {
                source()
            } catch (e: Exception) {
                null
            }
            if (!name.isNullOrEmpty()) return name
        }
        return null
    }

    /** Main process unless the name is known and differs from the package. Unknown means main, so the app still starts. */
    fun isMain(processName: String?, packageName: String): Boolean =
        processName == null || processName == packageName

    /** The first NUL-terminated entry of a cmdline file. */
    fun parseCmdline(raw: String): String? = raw.substringBefore('\u0000').trim().ifEmpty { null }

    private fun readCmdline(): String? = parseCmdline(File("/proc/self/cmdline").readText(Charsets.ISO_8859_1))

    private fun fromActivityManager(app: Application): String? {
        val am = app.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return null
        val pid = Process.myPid()
        return am.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
    }
}

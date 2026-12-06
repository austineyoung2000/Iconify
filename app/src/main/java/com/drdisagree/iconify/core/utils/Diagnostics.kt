package com.drdisagree.iconify.core.utils

import android.os.Build
import com.drdisagree.iconify.BuildConfig
import com.topjohnwu.superuser.Shell
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Builds an on-demand report; no information is uploaded by the app. */
object Diagnostics {
    fun collect(settings: String): String = buildString {
        appendLine("ICONIFY DIAGNOSTICS")
        appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss z", Locale.US).format(Date())}")
        appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} / ${Build.DEVICE}")
        appendLine("Firmware: ${Build.DISPLAY}")
        appendLine("Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine()
        appendLine("CONFIGURED XPOSED FEATURES")
        appendLine(settings)
        appendLine()
        appendLine("ROOT AND RUNTIME DIAGNOSTICS")
        try {
            val root = Shell.getShell().isRoot
            appendLine("Root available: $root")
            if (root) {
                val result = Shell.cmd("logcat -d -v brief -t 6000 | grep -F 'Iconify - ' | tail -n 200").exec()
                if (result.out.isEmpty()) {
                    appendLine("No matching Iconify hook messages in the recent log buffer.")
                    appendLine("This does not establish whether hooks are active.")
                } else {
                    appendLine("Recent Iconify hook messages:")
                    result.out.forEach { appendLine(it) }
                }
            } else {
                appendLine("Root log access unavailable; runtime hook messages were not collected.")
            }
        } catch (error: Exception) {
            appendLine("Runtime collection failed: ${error.javaClass.simpleName}")
        }
        appendLine()
        appendLine("Configured settings and log entries do not prove the final on-screen appearance.")
    }
}

package com.drdisagree.reconify.core.utils

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import com.drdisagree.reconify.BuildConfig
import com.topjohnwu.superuser.Shell
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/** Builds an on-demand report; no information is uploaded by the app. */
object Diagnostics {
    suspend fun collect(context: Context, settings: String): String {
        val clockStatus = queryClock(context.applicationContext)
        return buildString {
        appendLine("RECONIFY DIAGNOSTICS")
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
        appendLine(clockStatus)
        try {
            val root = Shell.getShell().isRoot
            appendLine("Root available: $root")
            if (root) {
                val result = Shell.cmd("logcat -d -v brief -t 6000 | grep -F 'Reconify - ' | tail -n 200").exec()
                if (result.out.isEmpty()) {
                    appendLine("No matching Reconify hook messages in the recent log buffer.")
                    appendLine("This does not establish whether hooks are active.")
                } else {
                    appendLine("Recent Reconify hook messages:")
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

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    private suspend fun queryClock(context: Context): String = withTimeoutOrNull(2000) {
        suspendCancellableCoroutine { continuation ->
            val request = "${BuildConfig.APPLICATION_ID}.action.QS_CLOCK_DIAGNOSTICS_REQUEST"
            val response = "${BuildConfig.APPLICATION_ID}.action.QS_CLOCK_DIAGNOSTICS_RESPONSE"
            val nonce = UUID.randomUUID().toString()
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.getStringExtra("nonce") != nonce) return
                    val report = intent.getStringExtra("report") ?: "Clock hook returned an empty report."
                    runCatching { context.unregisterReceiver(this) }
                    if (continuation.isActive) continuation.resume(report)
                }
            }
            try {
                context.registerReceiver(receiver, IntentFilter(response), Context.RECEIVER_EXPORTED)
                continuation.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }
                context.sendBroadcast(Intent(request).setPackage("com.android.systemui").putExtra("nonce", nonce))
            } catch (error: Exception) {
                runCatching { context.unregisterReceiver(receiver) }
                if (continuation.isActive) continuation.resume("Clock hook query failed: ${error.javaClass.simpleName}")
            }
        }
    } ?: "RedMagic clock hook: no response; check module scope and restart SystemUI."
}

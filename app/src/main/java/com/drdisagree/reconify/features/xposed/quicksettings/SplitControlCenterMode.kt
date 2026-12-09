package com.drdisagree.reconify.features.xposed.quicksettings

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** Null means SystemUI has not exposed a panel selection yet. */
@Composable
fun rememberSplitControlCenterMode(): Boolean? {
    val context = LocalContext.current
    val resolver = context.contentResolver
    fun readMode(): Boolean? = try {
        when (Settings.System.getInt(resolver, "use_control_panel", -1)) {
            -1 -> null
            0 -> false
            else -> true
        }
    } catch (_: SecurityException) { null }
    var mode by remember(resolver) { mutableStateOf(readMode()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { mode = readMode() }
        }
        try {
            resolver.registerContentObserver(Settings.System.getUriFor("use_control_panel"), false, observer)
            mode = readMode()
        } catch (_: SecurityException) { mode = null }
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return mode
}

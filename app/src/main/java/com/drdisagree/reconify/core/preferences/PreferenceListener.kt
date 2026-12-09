package com.drdisagree.reconify.core.preferences

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.drdisagree.reconify.core.common.LocalPreferenceController
import com.drdisagree.reconify.data.keys.Key

/**
 * Registers a preference listener scoped to the current composition.
 * Automatically removed when this composable leaves the tree.
 *
 * @param key  Specific key to watch, or null to watch ALL keys.
 *
 * Usage:
 *   PreferenceListener("dark_mode") { event ->
 *       val isDark = (event.newValue as PrefValue.BoolValue).v
 *   }
 */
@Composable
fun PreferenceListener(
    key: String? = null,
    callback: (PreferenceChangeEvent) -> Unit,
) {
    val prefController = LocalPreferenceController.current
    val latestCallback by rememberUpdatedState(callback)

    DisposableEffect(prefController, key) {
        val handle = prefController.addListener(key) { latestCallback(it) }

        onDispose { prefController.removeListener(handle) }
    }
}

@Composable
fun PreferenceListener(
    key: Key,
    callback: (PreferenceChangeEvent) -> Unit,
) {
    val prefController = LocalPreferenceController.current
    val latestCallback by rememberUpdatedState(callback)

    DisposableEffect(prefController, key) {
        val handle = prefController.addListener(key) { latestCallback(it) }

        onDispose { prefController.removeListener(handle) }
    }
}
package com.drdisagree.iconify.features.xposed.quicksettings.tilestyles.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.drdisagree.iconify.R
import com.drdisagree.iconify.core.preferences.PreferenceCategoryScope
import com.drdisagree.iconify.core.preferences.PreferenceScreen
import com.drdisagree.iconify.core.preferences.arrayRes
import com.drdisagree.iconify.core.preferences.preferenceScreen
import com.drdisagree.iconify.core.preferences.stringRes
import com.drdisagree.iconify.data.keys.XposedKey
import kotlin.math.roundToInt

private val styleNames = listOf("Stock", "Outline", "CyberPunk", "Neumorph", "Reflected", "Shaded", "Surround", "Thin", "Layers", "Bottom outline", "Duoline", "Faded", "Stack", "Side stack", "iOS")
private val glowNames = listOf("Off", "Neon", "Dual neon")
private val styleValues = styleNames.indices.map { it.toString() }
private val glowValues = glowNames.indices.map { it.toString() }

private fun PreferenceCategoryScope.tileSection(
    style: XposedKey, active: XposedKey, inactive: XposedKey,
    activeColor: XposedKey, inactiveColor: XposedKey, second: XposedKey,
    intensity: XposedKey, opacity: XposedKey
) {
    listPref(key = style, title = stringRes("Tile style"), entries = arrayRes(styleNames), entryValues = arrayRes(styleValues))
    listPref(key = active, title = stringRes("Active tile effect"), entries = arrayRes(glowNames), entryValues = arrayRes(glowValues))
    listPref(key = inactive, title = stringRes("Inactive tile effect"), entries = arrayRes(glowNames), entryValues = arrayRes(glowValues))
    colorPicker(key = activeColor, title = stringRes("Active glow color"), isVisible = { it.getString(active) != "0" })
    colorPicker(key = inactiveColor, title = stringRes("Inactive glow color"), isVisible = { it.getString(inactive) != "0" })
    colorPicker(key = second, title = stringRes("Second glow color"), isVisible = { it.getString(active) == "2" || it.getString(inactive) == "2" })
    slider(key = intensity, title = stringRes("Glow intensity"), min = 0f, max = 100f,
        valueLabel = { "${it.roundToInt()}%" }, isVisible = { it.getString(active) != "0" || it.getString(inactive) != "0" })
    slider(key = opacity, title = stringRes("Tile fill opacity"), min = 0f, max = 100f,
        valueLabel = { "${it.roundToInt()}%" }, isVisible = { it.getString(active) != "0" || it.getString(inactive) != "0" })
}

val qsTileStylesPreferences = preferenceScreen {
    category(title = stringRes(R.string.nubia_qs_small_tiles)) {
        tileSection(XposedKey.NUBIA_QS_SMALL_STYLE, XposedKey.NUBIA_QS_SMALL_ACTIVE_GLOW, XposedKey.NUBIA_QS_SMALL_INACTIVE_GLOW,
            XposedKey.NUBIA_QS_SMALL_GLOW_PRIMARY, XposedKey.NUBIA_QS_SMALL_GLOW_INACTIVE_COLOR, XposedKey.NUBIA_QS_SMALL_GLOW_SECONDARY,
            XposedKey.NUBIA_QS_SMALL_GLOW_INTENSITY, XposedKey.NUBIA_QS_SMALL_FILL_OPACITY)
    }
    category(title = stringRes(R.string.nubia_qs_large_tiles)) {
        tileSection(XposedKey.NUBIA_QS_LARGE_STYLE, XposedKey.NUBIA_QS_LARGE_ACTIVE_GLOW, XposedKey.NUBIA_QS_LARGE_INACTIVE_GLOW,
            XposedKey.NUBIA_QS_LARGE_GLOW_PRIMARY, XposedKey.NUBIA_QS_LARGE_GLOW_INACTIVE_COLOR, XposedKey.NUBIA_QS_LARGE_GLOW_SECONDARY,
            XposedKey.NUBIA_QS_LARGE_GLOW_INTENSITY, XposedKey.NUBIA_QS_LARGE_FILL_OPACITY)
    }
}

@Composable
fun QsTileStylesScreen() {
    PreferenceScreen(items = qsTileStylesPreferences, title = stringResource(R.string.nubia_qs_tile_styles), showBackIcon = true)
}

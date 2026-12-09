package com.drdisagree.reconify.features.xposed.quicksettings.tilestyles.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.drdisagree.reconify.R
import com.drdisagree.reconify.core.preferences.PreferenceCategoryScope
import com.drdisagree.reconify.core.preferences.PreferenceScreen
import com.drdisagree.reconify.core.preferences.arrayRes
import com.drdisagree.reconify.core.preferences.preferenceScreen
import com.drdisagree.reconify.core.preferences.stringRes
import com.drdisagree.reconify.data.keys.XposedKey
import kotlin.math.roundToInt

private val styleNames = listOf("Stock", "Outline", "CyberPunk", "Neumorph", "Reflected", "Shaded", "Surround", "Thin", "Layers", "Bottom outline", "Duoline", "Faded", "Stack", "Side stack", "iOS", "Neon", "Dual neon")
private val styleValues = styleNames.indices.map { it.toString() }

private fun PreferenceCategoryScope.tileSection(
    style: XposedKey, active: XposedKey, inactive: XposedKey,
    activeColor: XposedKey, inactiveColor: XposedKey, second: XposedKey,
    intensity: XposedKey, opacity: XposedKey
) {
    val names = if (style == XposedKey.NUBIA_QS_SMALL_STYLE) styleNames + "Glass" else styleNames
    listPref(key = style, title = stringRes("Tile style"), entries = arrayRes(names), entryValues = arrayRes(names.indices.map { it.toString() }))
    switch(key = active, title = stringRes("Glow on active tiles"), isVisible = { it.getString(style) == "15" || it.getString(style) == "16" })
    switch(key = inactive, title = stringRes("Glow on inactive tiles"), isVisible = { it.getString(style) == "15" || it.getString(style) == "16" })
    colorPicker(key = activeColor, title = stringRes("Active glow color"), isVisible = { (it.getString(style) == "15" || it.getString(style) == "16") && it.getBoolean(active) })
    colorPicker(key = inactiveColor, title = stringRes("Inactive glow color"), isVisible = { (it.getString(style) == "15" || it.getString(style) == "16") && it.getBoolean(inactive) })
    colorPicker(key = second, title = stringRes("Second glow color"), isVisible = { it.getString(style) == "16" && (it.getBoolean(active) || it.getBoolean(inactive)) })
    slider(key = intensity, title = stringRes("Glow intensity"), min = 0f, max = 100f,
        valueLabel = { "${it.roundToInt()}%" }, isVisible = { (it.getString(style) == "15" || it.getString(style) == "16") && (it.getBoolean(active) || it.getBoolean(inactive)) })
    slider(key = opacity, title = stringRes("Tile fill opacity"), min = 0f, max = 100f,
        valueLabel = { "${it.roundToInt()}%" }, isVisible = { it.getString(style) == "17" || ((it.getString(style) == "15" || it.getString(style) == "16") && (it.getBoolean(active) || it.getBoolean(inactive))) })
}

val qsTileStylesPreferences = preferenceScreen {
    category(title = stringRes(R.string.nubia_qs_small_tiles)) {
        tileSection(XposedKey.NUBIA_QS_SMALL_STYLE, XposedKey.NUBIA_QS_SMALL_NEON_ACTIVE, XposedKey.NUBIA_QS_SMALL_NEON_INACTIVE,
            XposedKey.NUBIA_QS_SMALL_GLOW_PRIMARY, XposedKey.NUBIA_QS_SMALL_GLOW_INACTIVE_COLOR, XposedKey.NUBIA_QS_SMALL_GLOW_SECONDARY,
            XposedKey.NUBIA_QS_SMALL_GLOW_INTENSITY, XposedKey.NUBIA_QS_SMALL_FILL_OPACITY)
    }
    category(title = stringRes(R.string.nubia_qs_large_tiles)) {
        tileSection(XposedKey.NUBIA_QS_LARGE_STYLE, XposedKey.NUBIA_QS_LARGE_NEON_ACTIVE, XposedKey.NUBIA_QS_LARGE_NEON_INACTIVE,
            XposedKey.NUBIA_QS_LARGE_GLOW_PRIMARY, XposedKey.NUBIA_QS_LARGE_GLOW_INACTIVE_COLOR, XposedKey.NUBIA_QS_LARGE_GLOW_SECONDARY,
            XposedKey.NUBIA_QS_LARGE_GLOW_INTENSITY, XposedKey.NUBIA_QS_LARGE_FILL_OPACITY)
    }
}

@Composable
fun QsTileStylesScreen() {
    PreferenceScreen(items = qsTileStylesPreferences, title = stringResource(R.string.nubia_qs_tile_styles), showBackIcon = true)
}

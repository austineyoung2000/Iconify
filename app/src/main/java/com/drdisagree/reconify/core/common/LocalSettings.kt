package com.drdisagree.reconify.core.common

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.compositionLocalOf
import com.drdisagree.reconify.data.models.AppSeedColors
import com.drdisagree.reconify.data.states.SettingsState
import com.materialkolor.Contrast
import com.materialkolor.PaletteStyle

val defaultSettings = SettingsState(
    themeMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
    isDynamicColor = true,
    seedColor = AppSeedColors.Blue.seedColor.primaryColor,
    paletteStyle = PaletteStyle.TonalSpot,
    isExpressive = false,
    isAmoledTheme = false,
    contrastLevel = Contrast.Default.value,
    isHapticEnabled = true,
    floatingBottomBar = true,
    blurEffect = true,
    overlayVersionCode = 0,
    isXposedOnlyMode = false,
    isPlaygroundUnlocked = false,
    isLoaded = false,
)

val LocalSettings = compositionLocalOf { defaultSettings }
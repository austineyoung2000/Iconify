package com.drdisagree.reconify.features.xposed.volumepanel.screens

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.drdisagree.reconify.R
import com.drdisagree.reconify.core.preferences.PreferenceListener
import com.drdisagree.reconify.core.preferences.PreferenceScreen
import com.drdisagree.reconify.core.preferences.arrayRes
import com.drdisagree.reconify.core.preferences.preferenceScreen
import com.drdisagree.reconify.core.preferences.stringRes
import com.drdisagree.reconify.core.ui.components.others.PreviewComposable
import com.drdisagree.reconify.data.keys.XposedKey
import com.drdisagree.reconify.features.common.viewmodels.SystemActionViewModel
import kotlin.math.roundToInt

val volumePanelPreferences = preferenceScreen {
    if (Build.DEVICE.equals("NX809J", true) || Build.MODEL.equals("NX809J", true)) category(title = stringRes("Volume styles")) {
        listPref(key = XposedKey.NUBIA_VOLUME_STYLE, title = stringRes("Volume style"),
            entries = arrayRes(listOf("Stock", "Outline", "Gradient", "Neumorph", "Neumorph Outline", "Double Layer", "Shaded Layer", "Neon", "Dual Neon")),
            entryValues = arrayRes(listOf("0", "1", "2", "3", "4", "5", "6", "7", "8")))
        colorPicker(key = XposedKey.NUBIA_VOLUME_NEON_PRIMARY, title = stringRes("Glow color"),
            isVisible = { it.getString(XposedKey.NUBIA_VOLUME_STYLE) in listOf("7", "8") })
        colorPicker(key = XposedKey.NUBIA_VOLUME_NEON_SECONDARY, title = stringRes("Second glow color"),
            isVisible = { it.getString(XposedKey.NUBIA_VOLUME_STYLE) == "8" })
        slider(key = XposedKey.NUBIA_VOLUME_NEON_INTENSITY, title = stringRes("Glow intensity"), min = 0f, max = 100f,
            valueLabel = { "${it.roundToInt()}%" }, isVisible = { it.getString(XposedKey.NUBIA_VOLUME_STYLE) in listOf("7", "8") })
        slider(key = XposedKey.NUBIA_VOLUME_NEON_TRANSPARENCY, title = stringRes("Panel and slider transparency"), min = 0f, max = 100f,
            valueLabel = { "${it.roundToInt()}%" }, isVisible = { it.getString(XposedKey.NUBIA_VOLUME_STYLE) in listOf("7", "8") })
    }
    category {
        switch(
            key = XposedKey.VOLUME_PANEL_PERCENTAGE,
            title = stringRes(R.string.volume_percentage_title),
            summary = { stringRes(R.string.volume_percentage_desc) },
        )

        switch(
            key = XposedKey.VOLUME_PANEL_SAFETY_WARNING,
            title = stringRes(R.string.safety_warning_title),
            summary = { stringRes(R.string.safety_warning_desc) },
        )
    }
}

@Composable
fun VolumePanelScreen(
    systemActionViewModel: SystemActionViewModel? = hiltViewModel(),
) {
    PreferenceListener { event ->
        when (event.key) {
            XposedKey.VOLUME_PANEL_PERCENTAGE.name -> {
                systemActionViewModel?.shouldRestartSystemUI()
            }
        }
    }

    PreferenceScreen(
        items = volumePanelPreferences,
        title = stringResource(R.string.activity_title_volume_panel),
        showBackIcon = true
    )
}

@Preview(showBackground = true)
@Composable
private fun VolumePanelScreenPreview() {
    PreviewComposable {
        VolumePanelScreen(null)
    }
}

package com.drdisagree.reconify.features.xposed.quicksettings.grid.screens

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.drdisagree.reconify.R
import com.drdisagree.reconify.core.preferences.PreferenceListener
import com.drdisagree.reconify.core.preferences.PreferenceScreen
import com.drdisagree.reconify.core.preferences.preferenceScreen
import com.drdisagree.reconify.core.preferences.stringRes
import com.drdisagree.reconify.core.ui.components.others.PreviewComposable
import com.drdisagree.reconify.data.keys.XposedKey
import com.drdisagree.reconify.features.common.viewmodels.SystemActionViewModel
import com.drdisagree.reconify.features.xposed.quicksettings.rememberSplitControlCenterMode
import kotlin.math.roundToInt

private val isNubiaDevice = sequenceOf(Build.MANUFACTURER, Build.BRAND, Build.DEVICE)
    .any { it.contains("nubia", ignoreCase = true) || it.startsWith("NX", ignoreCase = true) }

val qsGridPreferences = buildQsGridPreferences(null)

private fun buildQsGridPreferences(splitMode: Boolean?) = preferenceScreen {
    category {
        switch(
            key = XposedKey.CUSTOM_QS_GRID,
            isMasterSwitch = true,
            title = stringRes(R.string.activity_title_qs_row_column),
        )
    }

    if (isNubiaDevice) {
        category(title = stringRes(R.string.section_title_portrait)) {
            slider(
                key = XposedKey.NUBIA_QS_PORTRAIT_COLUMNS,
                title = stringRes(R.string.nubia_qs_columns),
                min = 0f, max = 5f, steps = 4,
                valueLabel = { if (it.roundToInt() == 0) "Stock" else "${it.roundToInt() + 1}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
            if (splitMode != true) slider(
                key = XposedKey.NUBIA_QS_PORTRAIT_ROWS,
                title = stringRes(R.string.nubia_qs_rows),
                min = 0f, max = 6f, steps = 5,
                valueLabel = { if (it.roundToInt() == 0) "Stock" else "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
            slider(
                key = XposedKey.NUBIA_QS_PORTRAIT_TILE_SCALE,
                title = stringRes(R.string.nubia_qs_tile_size),
                min = 60f, max = 100f, steps = 7,
                valueLabel = { "${it.roundToInt()}%" },
                isVisible = { pref -> pref.getBoolean(XposedKey.CUSTOM_QS_GRID) &&
                    (pref.getFloat(XposedKey.NUBIA_QS_PORTRAIT_COLUMNS) >= 4f ||
                        (splitMode != true && pref.getFloat(XposedKey.NUBIA_QS_PORTRAIT_ROWS) > 4f)) },
            )
            slider(
                key = XposedKey.NUBIA_QS_COMPACT_LAYOUT,
                title = stringRes(R.string.nubia_qs_compact_layout),
                min = 0f, max = 4f, steps = 3,
                valueLabel = {
                    when (it.roundToInt()) {
                        1 -> "2 tiles (2 × 1)"
                        2 -> "6 tiles (2 × 3)"
                        3 -> "4 tiles (1 × 4)"
                        4 -> "8 tiles (2 × 4, experimental)"
                        else -> "Stock"
                    }
                },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
        }
        if (splitMode == true) category(title = stringRes("Split control center: Small tiles")) {
            slider(key = XposedKey.NUBIA_SPLIT_SMALL_ROW_SPACING, title = stringRes("Vertical spacing"),
                min = 0f, max = 41f, steps = 40,
                valueLabel = { if (it.roundToInt() == 0) "Stock" else "${it.roundToInt() - 1} dp" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) })
        }
        if (splitMode == true) category(title = stringRes("Split control center: Custom large tiles")) {
            switch(key = XposedKey.NUBIA_SPLIT_LARGE_CUSTOM, title = stringRes("Custom large-tile grid"),
                summary = { stringRes("Overrides the large-tile preset in the split control center") },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) })
            slider(key = XposedKey.NUBIA_SPLIT_LARGE_COLUMNS, title = stringRes("Large tile columns"), min = 1f, max = 4f, steps = 2,
                valueLabel = { "${it.roundToInt()}" }, isVisible = { it.getBoolean(XposedKey.NUBIA_SPLIT_LARGE_CUSTOM) },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) })
            slider(key = XposedKey.NUBIA_SPLIT_LARGE_ROWS, title = stringRes("Large tile rows"), min = 1f, max = 4f, steps = 2,
                valueLabel = { "${it.roundToInt()}" }, isVisible = { it.getBoolean(XposedKey.NUBIA_SPLIT_LARGE_CUSTOM) },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) })
            slider(key = XposedKey.NUBIA_SPLIT_LARGE_SIZE, title = stringRes("Large tile size"), min = 60f, max = 100f, steps = 7,
                valueLabel = { "${it.roundToInt()}%" }, isVisible = { it.getBoolean(XposedKey.NUBIA_SPLIT_LARGE_CUSTOM) },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) })
        }
        category(title = stringRes(R.string.section_title_landscape)) {
            slider(
                key = XposedKey.NUBIA_QS_LANDSCAPE_COLUMNS,
                title = stringRes(R.string.nubia_qs_columns),
                min = 0f, max = 5f, steps = 4,
                valueLabel = { if (it.roundToInt() == 0) "Stock" else "${it.roundToInt() + 1}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
            if (splitMode != true) slider(
                key = XposedKey.NUBIA_QS_LANDSCAPE_ROWS,
                title = stringRes(R.string.nubia_qs_rows),
                min = 0f, max = 6f, steps = 5,
                valueLabel = { if (it.roundToInt() == 0) "Stock" else "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
            slider(
                key = XposedKey.NUBIA_QS_LANDSCAPE_TILE_SCALE,
                title = stringRes(R.string.nubia_qs_tile_size),
                min = 60f, max = 100f, steps = 7,
                valueLabel = { "${it.roundToInt()}%" },
                isVisible = { pref -> pref.getBoolean(XposedKey.CUSTOM_QS_GRID) &&
                    (pref.getFloat(XposedKey.NUBIA_QS_LANDSCAPE_COLUMNS) >= 4f ||
                        (splitMode != true && pref.getFloat(XposedKey.NUBIA_QS_LANDSCAPE_ROWS) > 4f)) },
            )
        }
        category {
            info(key = "nubia_qs_grid_info", text = stringRes(R.string.nubia_qs_grid_info))
        }
    } else {
        category(title = stringRes(R.string.section_title_portrait)) {
            slider(
                key = XposedKey.QQS_ROW_PORTRAIT,
                title = stringRes(R.string.quick_qspanel_row_title),
                min = 1f,
                max = 4f,
                steps = 2,
                valueLabel = { "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )

            slider(
                key = XposedKey.QS_ROW_PORTRAIT,
                title = stringRes(R.string.qspanel_row_title),
                min = 1f,
                max = 8f,
                steps = 6,
                valueLabel = { "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) }
            )

            slider(
                key = XposedKey.QS_COLUMN_PORTRAIT,
                title = stringRes(R.string.qspanel_column_title),
                min = 2f,
                max = 8f,
                steps = 5,
                valueLabel = { "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
        }

        category(title = stringRes(R.string.section_title_landscape)) {
            slider(
                key = XposedKey.QQS_ROW_LANDSCAPE,
                title = stringRes(R.string.quick_qspanel_row_title),
                min = 1f,
                max = 4f,
                steps = 2,
                valueLabel = { "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )

            slider(
                key = XposedKey.QS_ROW_LANDSCAPE,
                title = stringRes(R.string.qspanel_row_title),
                min = 1f,
                max = 8f,
                steps = 6,
                valueLabel = { "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) }
            )

            slider(
                key = XposedKey.QS_COLUMN_LANDSCAPE,
                title = stringRes(R.string.qspanel_column_title),
                min = 4f,
                max = 12f,
                steps = 7,
                valueLabel = { "${it.roundToInt()}" },
                isEnabled = { it.getBoolean(XposedKey.CUSTOM_QS_GRID) },
            )
        }

        category {
            info(
                key = "qs_grid_info",
                text = stringRes(R.string.qs_grid_footer_info),
            )
        }
    }
}

@Composable
fun QsGridScreen(
    systemActionViewModel: SystemActionViewModel? = hiltViewModel(),
) {
    PreferenceListener(key = XposedKey.CUSTOM_QS_GRID) {
        systemActionViewModel?.shouldRestartSystemUI()
    }

    val splitMode = rememberSplitControlCenterMode()
    val preferences = remember(splitMode) { buildQsGridPreferences(splitMode) }
    PreferenceScreen(
        items = preferences,
        title = stringResource(R.string.activity_title_qs_row_column),
        showBackIcon = true
    )
}

@Preview(showBackground = true)
@Composable
private fun QsGridScreenPreview() {
    PreviewComposable {
        QsGridScreen(null)
    }
}

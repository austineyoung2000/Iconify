package com.drdisagree.reconify.xposed.modules.quicksettings

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Resources
import android.os.Handler
import android.os.Looper
import com.drdisagree.reconify.data.common.Const.SYSTEMUI_PACKAGE
import com.drdisagree.reconify.data.keys.XposedKey
import com.drdisagree.reconify.xposed.ModPack
import com.drdisagree.reconify.xposed.modules.extras.utils.misc.DisplayUtils.isLandscape
import com.drdisagree.reconify.xposed.modules.extras.utils.misc.FakeIntegerResource
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.ResourceHookManager
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.UnhookHandle
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.XposedHook.Companion.findClass
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.hookConstructor
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.hookMethod
import com.drdisagree.reconify.xposed.utils.XPrefs.Xprefs
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.log
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam

@SuppressLint("DiscouragedApi")
class QSGrid(context: Context) : ModPack(context) {

    private var customQsGrid = false
    private var qqsRowP = 0
    private var qsRowP = 0
    private var qsColP = 0
    private var qqsRowL = 0
    private var qsRowL = 0
    private var qsColL = 0
    private var nubiaEnabled = false
    private var nubiaColumnsP = 0
    private var nubiaRowsP = 0
    private var nubiaColumnsL = 0
    private var nubiaRowsL = 0
    private var splitRowSpacing = 0
    private var nubiaCompact = 0
    private var nubiaScaleP = 100
    private var nubiaScaleL = 100
    private var splitLargeCustom = false
    private var splitLargeColumns = 2
    private var splitLargeRows = 2
    private var splitLargeSize = 100
    private var lastSplitLarge: List<Int>? = null
    private var lastScale: List<Int>? = null
    private var lastGrid: List<Int>? = null
    private var lastCompact: Int? = null
    private val main = Handler(Looper.getMainLooper())
    private val applyNubia = Runnable { applyNubiaSettings() }

    override fun updatePrefs(vararg key: String) {
        Xprefs.apply {
            customQsGrid = getBoolean(XposedKey.CUSTOM_QS_GRID)
            qqsRowP = getInt(XposedKey.QQS_ROW_PORTRAIT)
            qsRowP = getInt(XposedKey.QS_ROW_PORTRAIT)
            qsColP = getInt(XposedKey.QS_COLUMN_PORTRAIT)
            qqsRowL = getInt(XposedKey.QQS_ROW_LANDSCAPE)
            qsRowL = getInt(XposedKey.QS_ROW_LANDSCAPE)
            qsColL = getInt(XposedKey.QS_COLUMN_LANDSCAPE)
            nubiaColumnsP = getInt(XposedKey.NUBIA_QS_PORTRAIT_COLUMNS)
            nubiaRowsP = getInt(XposedKey.NUBIA_QS_PORTRAIT_ROWS)
            nubiaScaleP = getInt(XposedKey.NUBIA_QS_PORTRAIT_TILE_SCALE)
            nubiaColumnsL = getInt(XposedKey.NUBIA_QS_LANDSCAPE_COLUMNS)
            nubiaRowsL = getInt(XposedKey.NUBIA_QS_LANDSCAPE_ROWS)
            nubiaScaleL = getInt(XposedKey.NUBIA_QS_LANDSCAPE_TILE_SCALE)
            splitRowSpacing = getInt(XposedKey.NUBIA_SPLIT_SMALL_ROW_SPACING)
            nubiaCompact = getInt(XposedKey.NUBIA_QS_COMPACT_LAYOUT)
            splitLargeCustom = getBoolean(XposedKey.NUBIA_SPLIT_LARGE_CUSTOM)
            splitLargeColumns = getInt(XposedKey.NUBIA_SPLIT_LARGE_COLUMNS)
            splitLargeRows = getInt(XposedKey.NUBIA_SPLIT_LARGE_ROWS)
            splitLargeSize = getInt(XposedKey.NUBIA_SPLIT_LARGE_SIZE)
        }
        if (nubiaEnabled) {
            main.removeCallbacks(applyNubia)
            main.postDelayed(applyNubia, 120)
        }
    }

    private fun applyNubiaSettings() {
        // Column slider: 0 means stock, 1..5 mean 2..6 native columns.
        fun columns(value: Int) = if (value in 1..5) value + 1 else 0
        val nextGrid = if (customQsGrid) listOf(
            columns(nubiaColumnsP), nubiaRowsP.coerceIn(0, 6),
            columns(nubiaColumnsL), nubiaRowsL.coerceIn(0, 6), splitRowSpacing.coerceIn(0, 41)
        ) else listOf(0, 0, 0, 0, 0)
        val nextCompact = if (customQsGrid) nubiaCompact.coerceIn(0, 4) else 0
        try {
            if (nextGrid != lastGrid) {
                NubiaQsGrid.begin(nextGrid[0], nextGrid[1], nextGrid[2], nextGrid[3])
                NubiaSplitQsGrid.configure(nextGrid[0], nextGrid[2], nextGrid[4])
                lastGrid = nextGrid
                lastScale = null
            }
            val nextScale = if (customQsGrid) listOf(nubiaScaleP.coerceIn(60, 100), nubiaScaleL.coerceIn(60, 100)) else listOf(100, 100)
            if (nextScale != lastScale) {
                NubiaQsGrid.setTileScale(nextScale[0], nextScale[1])
                NubiaSplitQsGrid.setTileScale(nextScale[0], nextScale[1])
                lastScale = nextScale
            }
        } catch (error: Throwable) {
            lastGrid = null
            lastScale = null
            log(this, error)
        }
        try {
            if (nextCompact != lastCompact) {
                NubiaQsLayout.begin(nextCompact, 0, 0, 0, false)
                NubiaSplitQsGrid.setLargeLayout(nextCompact)
                lastCompact = nextCompact
            }
        } catch (error: Throwable) {
            lastCompact = null
            log(this, error)
        }
        val nextSplitLarge = listOf(if (customQsGrid && splitLargeCustom) 1 else 0,
            splitLargeColumns.coerceIn(1, 4), splitLargeRows.coerceIn(1, 4), splitLargeSize.coerceIn(60, 100))
        try {
            if (nextSplitLarge != lastSplitLarge) {
                NubiaSplitQsGrid.setCustomLarge(nextSplitLarge[0] != 0, nextSplitLarge[1], nextSplitLarge[2], nextSplitLarge[3])
                lastSplitLarge = nextSplitLarge
            }
        } catch (error: Throwable) { lastSplitLarge = null; log(this, error) }
    }

    override fun handleLoadPackage(loadPackageParam: LoadPackageParam) {
        if (XposedHelpers.findClassIfExists("com.zte.mifavor.qs.MfvPagedTileLayout", loadPackageParam.classLoader) != null) {
            NubiaQsGrid.install(loadPackageParam.classLoader)
            NubiaSplitQsGrid.install(loadPackageParam.classLoader)
            NubiaQsLayout.install(loadPackageParam.classLoader)
            nubiaEnabled = true
            main.post(applyNubia)
            return
        }
        val paginatedGridLayoutClass =
            findClass("$SYSTEMUI_PACKAGE.qs.panels.ui.compose.PaginatedGridLayout")
        val qsColumnsRepositoryClass =
            findClass("$SYSTEMUI_PACKAGE.qs.panels.data.repository.QSColumnsRepository")
        val quickQuickSettingsRowRepositoryClass =
            findClass("$SYSTEMUI_PACKAGE.qs.panels.data.repository.QuickQuickSettingsRowRepository")

        fun getQqsRow() = if (mContext.isLandscape) qqsRowL else qqsRowP
        fun getQsRow() = if (mContext.isLandscape) qsRowL else qsRowP
        fun getQsColumn() = if (mContext.isLandscape) qsColL else qsColP

        quickQuickSettingsRowRepositoryClass
            .hookConstructor()
            .runBefore { param ->
                val resourcesIndex = param.args.indexOfFirst { it is Resources }

                param.args[resourcesIndex] = object : FakeIntegerResource(mContext) {
                    override fun getInteger(id: Int): Int {
                        if (customQsGrid && mContext.resources
                                .getResourceName(id)
                                .endsWith("quick_qs_paginated_grid_num_rows")
                        ) {
                            return getQqsRow()
                        }

                        return mContext.resources.getInteger(id)
                    }
                }
            }

        paginatedGridLayoutClass
            .hookMethod("TileGrid")
            .run(object : XC_MethodHook() {
                private val hookTracker = ThreadLocal<UnhookHandle>()

                override fun beforeHookedMethod(param: MethodHookParam) {
                    val handle = ResourceHookManager
                        .hookInteger()
                        .whenCondition { customQsGrid }
                        .forPackageName(SYSTEMUI_PACKAGE)
                        .addResource("quick_settings_paginated_grid_num_rows") { getQsRow() }
                        .apply()

                    hookTracker.set(handle)
                }

                override fun afterHookedMethod(param: MethodHookParam) {
                    hookTracker.get()?.let {
                        it.unhook()
                        hookTracker.remove()
                    }
                }
            })

        qsColumnsRepositoryClass
            .hookConstructor()
            .runBefore { param ->
                val resourcesIndex = param.args.indexOfFirst { it is Resources }

                param.args[resourcesIndex] = object : FakeIntegerResource(mContext) {
                    override fun getInteger(id: Int): Int {
                        if (customQsGrid && mContext.resources
                                .getResourceName(id)
                                .endsWith("quick_settings_infinite_grid_num_columns")
                        ) {
                            return getQsColumn()
                        }

                        return mContext.resources.getInteger(id)
                    }
                }
            }
    }
}

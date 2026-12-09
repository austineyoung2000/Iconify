package com.drdisagree.reconify.xposed.modules.quicksettings

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.drdisagree.reconify.data.common.Const.SYSTEMUI_PACKAGE
import com.drdisagree.reconify.data.keys.XposedKey
import com.drdisagree.reconify.data.keys.CustomizationKey
import com.drdisagree.reconify.xposed.ModPack
import com.drdisagree.reconify.xposed.modules.extras.GraphicsColorKt
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.XposedHook.Companion.findClass
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.getAnyField
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.hookMethod
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.log
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.setField
import com.drdisagree.reconify.xposed.modules.extras.utils.toolkit.setFieldSilently
import com.drdisagree.reconify.xposed.utils.XPrefs.Xprefs
import de.robv.android.xposed.callbacks.XC_LoadPackage

class QSTheme(context: Context) : ModPack(context) {

    private var customQsTheme = false

    private var activeBgColor = "#FFFFFF"
    private var activeIconColor = "#FFFFFF"
    private var activeIconBgColor = "#FFFFFF"
    private var activeLabelColor = "#FFFFFF"
    private var activeSecondaryLabelColor = "#FFFFFF"

    private var inactiveBgColor = "#FFFFFF"
    private var inactiveIconColor = "#FFFFFF"
    private var inactiveIconBgColor = "#FFFFFF"
    private var inactiveLabelColor = "#FFFFFF"
    private var inactiveSecondaryLabelColor = "#FFFFFF"

    private var unavailableBgColor = "#FFFFFF"
    private var unavailableIconColor = "#FFFFFF"
    private var unavailableIconBgColor = "#FFFFFF"
    private var unavailableLabelColor = "#FFFFFF"
    private var unavailableSecondaryLabelColor = "#FFFFFF"

    private var nubia = false
    private var nubiaIconPack = 0
    private var nubiaWifiStyle = 0
    private var nubiaNotificationStyle = 0
    private var nubiaToastStyle = 0
    @Volatile private var lastIconPack = -1
    @Volatile private var lastWifiStyle = -1
    @Volatile private var lastNotificationStyle = -1
    @Volatile private var lastNotificationNeon = ""
    private val iconWorker = java.util.concurrent.Executors.newSingleThreadExecutor()

    override fun updatePrefs(vararg key: String) {
        Xprefs.apply {
            customQsTheme = getBoolean(XposedKey.CUSTOM_QS_THEME)
            // This preference is written as an Int by the Home picker. The Key
            // overload reads Float-backed slider values, so use the typed API.
            nubiaIconPack = getInt(XposedKey.NUBIA_HOME_ICON_PACK.name, 0)
            nubiaWifiStyle = getString(CustomizationKey.WIFI_ICON_STYLE).toIntOrNull() ?: 0
            nubiaNotificationStyle = getString(CustomizationKey.NOTIFICATION_STYLE).toIntOrNull() ?: 0
            nubiaToastStyle = getString(CustomizationKey.TOAST_FRAME_STYLE).toIntOrNull() ?: 0

            activeBgColor = getString(XposedKey.ACTIVE_QS_TILE_BACKGROUND_COLOR)
            activeIconColor = getString(XposedKey.ACTIVE_QS_TILE_ICON_COLOR)
            activeIconBgColor = getString(XposedKey.ACTIVE_QS_TILE_ICON_BACKGROUND_COLOR)
            activeLabelColor = getString(XposedKey.ACTIVE_QS_TILE_LABEL_COLOR)
            activeSecondaryLabelColor = getString(XposedKey.ACTIVE_QS_TILE_SECONDARY_LABEL_COLOR)

            inactiveBgColor = getString(XposedKey.INACTIVE_QS_TILE_BACKGROUND_COLOR)
            inactiveIconColor = getString(XposedKey.INACTIVE_QS_TILE_ICON_COLOR)
            inactiveIconBgColor = getString(XposedKey.INACTIVE_QS_TILE_ICON_BACKGROUND_COLOR)
            inactiveLabelColor = getString(XposedKey.INACTIVE_QS_TILE_LABEL_COLOR)
            inactiveSecondaryLabelColor =
                getString(XposedKey.INACTIVE_QS_TILE_SECONDARY_LABEL_COLOR)

            unavailableBgColor = getString(XposedKey.UNAVAILABLE_QS_TILE_BACKGROUND_COLOR)
            unavailableIconColor = getString(XposedKey.UNAVAILABLE_QS_TILE_ICON_COLOR)
            unavailableIconBgColor = getString(XposedKey.UNAVAILABLE_QS_TILE_ICON_BACKGROUND_COLOR)
            unavailableLabelColor = getString(XposedKey.UNAVAILABLE_QS_TILE_LABEL_COLOR)
            unavailableSecondaryLabelColor =
                getString(XposedKey.UNAVAILABLE_QS_TILE_SECONDARY_LABEL_COLOR)
        }
        if (nubia) { updateNubia(); updateNubiaIcons(); updateNubiaNotification(); NubiaToastStyle.update(nubiaToastStyle); updateTileStyles(); updateBrightness(); updateSplitWidgets() }
    }

    private fun updateSplitWidgets() = Xprefs.run {
        NubiaSplitWidgets.update(
            getString(XposedKey.NUBIA_SPLIT_MEDIA_STYLE).toIntOrNull() ?: 0,
            getString(XposedKey.NUBIA_SPLIT_MEDIA_BACKGROUND), getString(XposedKey.NUBIA_SPLIT_MEDIA_CONTENT),
            getString(XposedKey.NUBIA_SPLIT_MEDIA_GLOW), getString(XposedKey.NUBIA_SPLIT_MEDIA_GLOW_SECOND), getFloat(XposedKey.NUBIA_SPLIT_MEDIA_INTENSITY).toInt(),
            getString(XposedKey.NUBIA_SPLIT_VOLUME_STYLE).toIntOrNull() ?: 0,
            getString(XposedKey.NUBIA_SPLIT_VOLUME_TRACK), getString(XposedKey.NUBIA_SPLIT_VOLUME_FILL),
            getString(XposedKey.NUBIA_SPLIT_VOLUME_ICON), getString(XposedKey.NUBIA_SPLIT_VOLUME_GLOW_SECOND), getFloat(XposedKey.NUBIA_SPLIT_VOLUME_INTENSITY).toInt()
        )
    }

    private fun updateBrightness() = Xprefs.run {
        NubiaBrightness.update(getString(XposedKey.NUBIA_BRIGHTNESS_STYLE).toIntOrNull() ?: 0,
            getBoolean(XposedKey.NUBIA_BRIGHTNESS_COLORS), getBoolean(XposedKey.NUBIA_BRIGHTNESS_TWO_TONE),
            getString(XposedKey.NUBIA_BRIGHTNESS_TRACK), getString(XposedKey.NUBIA_BRIGHTNESS_FILL), getString(XposedKey.NUBIA_BRIGHTNESS_SECOND),
            getFloat(XposedKey.NUBIA_BRIGHTNESS_GLOW_INTENSITY).toInt(), getFloat(XposedKey.NUBIA_BRIGHTNESS_TRANSPARENCY).toInt())
    }

    private fun updateTileStyles() = Xprefs.run {
        fun number(key: XposedKey) = getString(key).toIntOrNull() ?: 0
        NubiaQsTileStyles.update(
            intArrayOf(number(XposedKey.NUBIA_QS_SMALL_STYLE), if (getBoolean(XposedKey.NUBIA_QS_SMALL_NEON_ACTIVE)) 1 else 0, if (getBoolean(XposedKey.NUBIA_QS_SMALL_NEON_INACTIVE)) 1 else 0, getFloat(XposedKey.NUBIA_QS_SMALL_GLOW_INTENSITY).toInt(), getFloat(XposedKey.NUBIA_QS_SMALL_FILL_OPACITY).toInt()),
            getString(XposedKey.NUBIA_QS_SMALL_GLOW_PRIMARY), getString(XposedKey.NUBIA_QS_SMALL_GLOW_INACTIVE_COLOR), getString(XposedKey.NUBIA_QS_SMALL_GLOW_SECONDARY),
            intArrayOf(number(XposedKey.NUBIA_QS_LARGE_STYLE), if (getBoolean(XposedKey.NUBIA_QS_LARGE_NEON_ACTIVE)) 1 else 0, if (getBoolean(XposedKey.NUBIA_QS_LARGE_NEON_INACTIVE)) 1 else 0, getFloat(XposedKey.NUBIA_QS_LARGE_GLOW_INTENSITY).toInt(), getFloat(XposedKey.NUBIA_QS_LARGE_FILL_OPACITY).toInt()),
            getString(XposedKey.NUBIA_QS_LARGE_GLOW_PRIMARY), getString(XposedKey.NUBIA_QS_LARGE_GLOW_INACTIVE_COLOR), getString(XposedKey.NUBIA_QS_LARGE_GLOW_SECONDARY)
        )
    }

    private fun updateNubiaNotification() {
        val selected = nubiaNotificationStyle.coerceIn(0, 22)
        val neon = when (selected) {
            21 -> Xprefs.getString(XposedKey.NUBIA_NOTIFICATION_NEON)
            22 -> Xprefs.getString(XposedKey.NUBIA_NOTIFICATION_DUAL_NEON)
            else -> ""
        }
        if (selected == lastNotificationStyle && neon == lastNotificationNeon) return
        lastNotificationStyle = selected
        lastNotificationNeon = neon
        Handler(Looper.getMainLooper()).post { if (lastNotificationStyle == selected && lastNotificationNeon == neon) NubiaNotificationStyle.update(selected, neon) }
    }

    private fun updateNubiaIcons() {
        val selected = nubiaIconPack.coerceIn(0, 14)
        val wifi = nubiaWifiStyle.coerceIn(0, 16)
        if (selected == lastIconPack && wifi == lastWifiStyle) return
        lastIconPack = selected
        lastWifiStyle = wifi
        iconWorker.execute {
            if (lastIconPack != selected || lastWifiStyle != wifi) return@execute
            val available = selected == 0 || NubiaIconArt.preload(selected)
            Handler(Looper.getMainLooper()).post {
                if (lastIconPack != selected || lastWifiStyle != wifi) return@post
                if (!available) {
                    NubiaSystemIcons.reportError("artwork unavailable")
                    return@post
                }
                runCatching { NubiaSystemIcons.begin(selected); NubiaConnectivityIcons.begin(selected, wifi) }
                    .onFailure { NubiaSystemIcons.reportError(it.javaClass.simpleName) }
            }
        }
    }

    private fun updateNubia() {
        NubiaQsTheme.update(customQsTheme, arrayOf(
            unavailableBgColor, unavailableIconColor, unavailableIconBgColor, unavailableLabelColor, unavailableSecondaryLabelColor,
            inactiveBgColor, inactiveIconColor, inactiveIconBgColor, inactiveLabelColor, inactiveSecondaryLabelColor,
            activeBgColor, activeIconColor, activeIconBgColor, activeLabelColor, activeSecondaryLabelColor
        ))
    }

    override fun handleLoadPackage(loadPackageParam: XC_LoadPackage.LoadPackageParam) {
        if (NubiaQsTheme.available(loadPackageParam.classLoader)) {
            nubia = true
            NubiaQsTheme.install(loadPackageParam.classLoader)
            NubiaIconArt.initialize(mContext)
            NubiaSystemIcons.install(loadPackageParam.classLoader)
            NubiaConnectivityIcons.install(loadPackageParam.classLoader)
            NubiaNotificationStyle.install(mContext, loadPackageParam.classLoader)
            NubiaToastStyle.install(mContext, loadPackageParam.classLoader)
            NubiaQsTileStyles.install(loadPackageParam.classLoader)
            NubiaBrightness.install(loadPackageParam.classLoader)
            NubiaSplitWidgets.install(loadPackageParam.classLoader)
            updateNubia()
            updateNubiaIcons()
            updateNubiaNotification()
            updateBrightness()
            updateSplitWidgets()
            NubiaToastStyle.update(nubiaToastStyle)
            updateTileStyles()
            return
        }
        val tileDefaultsClass =
            findClass("$SYSTEMUI_PACKAGE.qs.panels.ui.compose.infinitegrid.TileDefaults")

        //        findClass("androidx.compose.material3.SliderColors")
        //            .hookConstructor()
        //            .runAfter { param ->
        //                Thread.currentThread().stackTrace.firstOrNull { it.className.contains("BrightnessSliderKt") }
        //                    ?.let {
        //                        listOf(
        //                            "activeTickColor",
        //                            "activeTrackColor",
        //                            "disabledActiveTickColor",
        //                            "disabledActiveTrackColor",
        //                            "disabledInactiveTickColor",
        //                            "disabledInactiveTrackColor",
        //                            "disabledThumbColor",
        //                            "inactiveTickColor",
        //                            "inactiveTrackColor",
        //                            "thumbColor",
        //                        ).forEach { name ->
        //                            param.thisObject.setField(
        //                                name,
        //                                GraphicsColorKt.colorOf(Color.RED)
        //                            )
        //                        }
        //                    }
        //            }

        tileDefaultsClass
            .hookMethod("getColorForState")
            .runAfter { param ->
                if (!customQsTheme) return@runAfter

                val tileUiState = param.args[0]
                val iconOnly = param.args[1] as Boolean
                val state = tileUiState.getAnyField("visualState", "state") as? Int
                val handlesSecondaryClick = tileUiState.getAnyField(
                    "handlesSecondaryClick",
                    "handlesToggleClick"
                ) as Boolean
                val isDualTarget = handlesSecondaryClick && !iconOnly

                param.result.apply {
                    when (state) {
                        STATE_ACTIVE -> {
                            setField(
                                "background",
                                GraphicsColorKt.colorOf(if (isDualTarget) activeBgColor else activeIconBgColor)
                            )
                            setField(
                                "icon",
                                GraphicsColorKt.colorOf(activeIconColor)
                            )
                            setField(
                                "iconBackground",
                                GraphicsColorKt.colorOf(activeIconBgColor)
                            )
                            setField(
                                "label",
                                GraphicsColorKt.colorOf(activeLabelColor)
                            )
                            setField(
                                "secondaryLabel",
                                GraphicsColorKt.colorOf(activeSecondaryLabelColor)
                            )
                        }

                        STATE_INACTIVE -> {
                            setField(
                                "background",
                                GraphicsColorKt.colorOf(inactiveBgColor)
                            )
                            setField(
                                "icon",
                                GraphicsColorKt.colorOf(inactiveIconColor)
                            )
                            setField(
                                "iconBackground",
                                GraphicsColorKt.colorOf(inactiveIconBgColor)
                            )
                            setField(
                                "label",
                                GraphicsColorKt.colorOf(inactiveLabelColor)
                            )
                            setField(
                                "secondaryLabel",
                                GraphicsColorKt.colorOf(inactiveSecondaryLabelColor)
                            )
                        }

                        STATE_UNAVAILABLE -> {
                            setField(
                                "background",
                                GraphicsColorKt.colorOf(unavailableBgColor)
                            )
                            setField(
                                "icon",
                                GraphicsColorKt.colorOf(unavailableIconColor)
                            )
                            setField(
                                "iconBackground",
                                GraphicsColorKt.colorOf(unavailableIconBgColor)
                            )
                            setField(
                                "label",
                                GraphicsColorKt.colorOf(unavailableLabelColor)
                            )
                            setField(
                                "secondaryLabel",
                                GraphicsColorKt.colorOf(unavailableSecondaryLabelColor)
                            )
                        }

                        else -> log(this@QSTheme, "Unknown state: $state")
                    }

                    setFieldSilently("iconBackgroundGradient", null)
                }
            }
    }

    companion object {
        private const val STATE_UNAVAILABLE = 0
        private const val STATE_INACTIVE = 1
        private const val STATE_ACTIVE = 2
    }
}

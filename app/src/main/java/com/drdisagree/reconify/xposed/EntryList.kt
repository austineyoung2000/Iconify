package com.drdisagree.reconify.xposed

import com.drdisagree.reconify.data.common.Const.FRAMEWORK_PACKAGE
import com.drdisagree.reconify.data.common.Const.SYSTEMUI_PACKAGE
import com.drdisagree.reconify.xposed.modules.extras.ActivityLauncherUtils
import com.drdisagree.reconify.xposed.modules.extras.ExpandableViews
import com.drdisagree.reconify.xposed.modules.extras.GraphicsColorKt
import com.drdisagree.reconify.xposed.modules.extras.LaunchableViews
import com.drdisagree.reconify.xposed.modules.extras.MyConstraintSet
import com.drdisagree.reconify.xposed.modules.extras.SettingsLibUtils
import com.drdisagree.reconify.xposed.modules.extras.callbacks.ConfigurationCallback
import com.drdisagree.reconify.xposed.modules.extras.callbacks.ControllersProvider
import com.drdisagree.reconify.xposed.modules.extras.callbacks.DozeCallback
import com.drdisagree.reconify.xposed.modules.extras.callbacks.HeadsUpCallback
import com.drdisagree.reconify.xposed.modules.extras.callbacks.KeyguardShowingCallback
import com.drdisagree.reconify.xposed.modules.extras.callbacks.QsShowingCallback
import com.drdisagree.reconify.xposed.modules.extras.callbacks.ThemeChangeCallback
import com.drdisagree.reconify.xposed.modules.lockscreen.AlbumArt
import com.drdisagree.reconify.xposed.modules.lockscreen.DepthWallpaper
import com.drdisagree.reconify.xposed.modules.lockscreen.Lockscreen
import com.drdisagree.reconify.xposed.modules.lockscreen.LockscreenClock
import com.drdisagree.reconify.xposed.modules.lockscreen.LockscreenWeather
import com.drdisagree.reconify.xposed.modules.lockscreen.LockscreenWidgets
import com.drdisagree.reconify.xposed.modules.misc.Miscellaneous
import com.drdisagree.reconify.xposed.modules.quicksettings.AppIconInNotification
import com.drdisagree.reconify.xposed.modules.quicksettings.ColorizeNotificationView
import com.drdisagree.reconify.xposed.modules.quicksettings.HeaderClock
import com.drdisagree.reconify.xposed.modules.quicksettings.HeaderImage
import com.drdisagree.reconify.xposed.modules.quicksettings.HeadsUpBlur
import com.drdisagree.reconify.xposed.modules.quicksettings.QSGrid
import com.drdisagree.reconify.xposed.modules.quicksettings.QSTheme
import com.drdisagree.reconify.xposed.modules.quicksettings.QSTransparency
import com.drdisagree.reconify.xposed.modules.quicksettings.QuickSettings
import com.drdisagree.reconify.xposed.modules.statusbar.AppIconsInStatusbar
import com.drdisagree.reconify.xposed.modules.statusbar.BatteryStyleManager
import com.drdisagree.reconify.xposed.modules.statusbar.ClockChip
import com.drdisagree.reconify.xposed.modules.statusbar.DualStatusbar
import com.drdisagree.reconify.xposed.modules.statusbar.OnGoingActionChip
import com.drdisagree.reconify.xposed.modules.statusbar.StatusbarLogo
import com.drdisagree.reconify.xposed.modules.statusbar.StatusbarMisc
import com.drdisagree.reconify.xposed.modules.statusbar.SwapSignalNetworkType
import com.drdisagree.reconify.xposed.modules.statusbar.SwapWiFiCellular
import com.drdisagree.reconify.xposed.modules.volume.VolumePanel
import com.drdisagree.reconify.xposed.utils.HookCheck

object EntryList {

    private val topPriorityCommonModPacks: List<Class<out ModPack>> = listOf(
        SettingsLibUtils::class.java,
        HookCheck::class.java
    )

    private val systemUIModPacks: List<Class<out ModPack>> = listOf(
        /* Top priority */
        GraphicsColorKt::class.java,
        MyConstraintSet::class.java,
        LaunchableViews::class.java,
        ExpandableViews::class.java,
        ActivityLauncherUtils::class.java,
        ControllersProvider::class.java,
        ThemeChangeCallback::class.java,
        HeadsUpCallback::class.java,
        QsShowingCallback::class.java,
        KeyguardShowingCallback::class.java,
        DozeCallback::class.java,
        ConfigurationCallback::class.java,
        /* Not so top priority :P */
        BatteryStyleManager::class.java,
        QSGrid::class.java,
        ClockChip::class.java,
        HeaderImage::class.java,
        HeaderClock::class.java,
        Lockscreen::class.java,
        LockscreenWidgets::class.java,
        LockscreenWeather::class.java,
        AlbumArt::class.java,
        Miscellaneous::class.java,
        QSTransparency::class.java,
        QuickSettings::class.java,
        AppIconsInStatusbar::class.java,
        SwapWiFiCellular::class.java,
        SwapSignalNetworkType::class.java,
        DualStatusbar::class.java,
        StatusbarMisc::class.java,
        VolumePanel::class.java,
        ColorizeNotificationView::class.java,
        AppIconInNotification::class.java,
        HeadsUpBlur::class.java,
        OnGoingActionChip::class.java,
        StatusbarLogo::class.java,
        DepthWallpaper::class.java,
        LockscreenClock::class.java,
        QSTheme::class.java
    )

    fun getEntries(packageName: String): ArrayList<Class<out ModPack>> {
        val modPacks = ArrayList<Class<out ModPack>>()

        modPacks.addAll(topPriorityCommonModPacks)

        when (packageName) {
            FRAMEWORK_PACKAGE -> {}

            SYSTEMUI_PACKAGE -> {
                if (!HookEntry.isChildProcess) {
                    modPacks.addAll(systemUIModPacks)
                }
            }
        }

        return modPacks
    }
}

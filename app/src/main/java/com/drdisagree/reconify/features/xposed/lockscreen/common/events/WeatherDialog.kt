package com.drdisagree.reconify.features.xposed.lockscreen.common.events

sealed class WeatherDialog {
    object LocationDisabled : WeatherDialog()
    object PermissionRationale : WeatherDialog()
    object OwmKey : WeatherDialog()
    object YandexKey : WeatherDialog()
}
package com.drdisagree.reconify.features.home.wifiicons.viewmodels

import android.util.Log
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.reconify.core.utils.overlay.OverlayUtils
import com.drdisagree.reconify.core.utils.overlay.compilers.OnDemandCompiler
import com.drdisagree.reconify.data.common.Const.SYSTEMUI_PACKAGE
import com.drdisagree.reconify.data.config.RPrefs
import com.drdisagree.reconify.data.events.ToastUiEvent
import com.drdisagree.reconify.data.keys.CustomizationKey
import com.drdisagree.reconify.data.repository.SystemActionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject

@HiltViewModel
class WifiIconViewModel @Inject constructor(
    private val systemActionRepository: SystemActionRepository
) : ViewModel() {

    private val tag = "WifiIconViewModel"

    private val category = "WIFI"
    private val otherCategory = "SGIC"
    private val prefKey = CustomizationKey.WIFI_ICON_STYLE
    private val prefDefaultValue = prefKey.default as String

    private val _wifiIconStyle = MutableStateFlow(prefDefaultValue)
    val wifiIconStyle: StateFlow<String> = _wifiIconStyle.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _uiEvent = MutableSharedFlow<ToastUiEvent>()
    val uiEvent = _uiEvent.asSharedFlow()

    fun refreshState() {
        _wifiIconStyle.value = RPrefs.getString(prefKey)!!
    }

    fun togglePack(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_isLoading.value) return@launch

            _isLoading.value = true

            if (Build.DEVICE.equals("NX809J", true) || Build.MODEL.equals("NX809J", true)) {
                val selected = if (_wifiIconStyle.value == packId) prefDefaultValue else packId
                OverlayUtils.disableOverlay("ReconifyComponent$category.overlay")
                RPrefs.putString(prefKey, selected)
                _wifiIconStyle.value = selected
                _isLoading.value = false
                _uiEvent.emit(if (selected == prefDefaultValue) ToastUiEvent.Disabled else ToastUiEvent.Applied)
                return@launch
            }

            if (_wifiIconStyle.value == packId) {
                OverlayUtils.disableOverlay("ReconifyComponent$category.overlay")

                delay(1000)
                RPrefs.putString(prefKey, prefDefaultValue)
                _wifiIconStyle.value = prefDefaultValue
                _isLoading.value = false
                systemActionRepository.shouldRestartSystemUI()
                _uiEvent.emit(ToastUiEvent.Disabled)
                return@launch
            }

            val iconPackPkgName = OverlayUtils.checkEnabledOverlay("IPSUI")
            val iconPackApplied = iconPackPkgName.isNotEmpty()

            if (iconPackApplied) {
                OverlayUtils.disableOverlay(iconPackPkgName)
            }

            val cellularPack = "ReconifyComponent$otherCategory.overlay"
            val cellularPackApplied = OverlayUtils.isOverlayEnabled(cellularPack)

            if (iconPackApplied) {
                OverlayUtils.enableOverlayExclusiveInCategory(iconPackPkgName, "low")
            }

            val hasError = withContext(Dispatchers.IO) {
                try {
                    OnDemandCompiler.buildOverlay(
                        overlayName = category,
                        style = packId,
                        targetPackage = SYSTEMUI_PACKAGE,
                        force = true
                    )
                } catch (e: IOException) {
                    Log.e(tag, e.toString())
                    true
                }
            }

            if (cellularPackApplied) {
                OverlayUtils.enableOverlay(cellularPack)
            }

            delay(1000)
            _isLoading.value = false
            systemActionRepository.shouldRestartSystemUI()

            if (!hasError) {
                RPrefs.putString(prefKey, packId)
                _wifiIconStyle.value = packId
                _uiEvent.emit(ToastUiEvent.Applied)
            } else {
                _uiEvent.emit(ToastUiEvent.Error)
            }
        }
    }
}

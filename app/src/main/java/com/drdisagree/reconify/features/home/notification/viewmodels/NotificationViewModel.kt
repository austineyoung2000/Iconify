package com.drdisagree.reconify.features.home.notification.viewmodels

import android.util.Log
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.reconify.core.preferences.PreferenceController
import com.drdisagree.reconify.core.utils.overlay.OverlayUtils
import com.drdisagree.reconify.core.utils.overlay.compilers.OnDemandCompiler
import com.drdisagree.reconify.data.common.Const.SYSTEMUI_PACKAGE
import com.drdisagree.reconify.data.config.RPrefs
import com.drdisagree.reconify.data.events.ToastUiEvent
import com.drdisagree.reconify.data.keys.CustomizationKey
import com.drdisagree.reconify.data.keys.XposedKey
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
class NotificationViewModel @Inject constructor(
    private val prefController: PreferenceController,
    private val systemActionRepository: SystemActionRepository
) : ViewModel() {

    private val tag = "NotificationViewModel"

    private val category = "NFN"
    private val prefKey = CustomizationKey.NOTIFICATION_STYLE
    private val prefDefaultValue = prefKey.default as String

    private val _notificationStyle = MutableStateFlow(prefDefaultValue)
    val notificationStyle: StateFlow<String> = _notificationStyle.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _uiEvent = MutableSharedFlow<ToastUiEvent>()
    val uiEvent = _uiEvent.asSharedFlow()

    fun refreshState() {
        _notificationStyle.value = RPrefs.getString(prefKey)!!
    }

    fun neonSettings(id: String): String = RPrefs.getString(
        if (id == "22") XposedKey.NUBIA_NOTIFICATION_DUAL_NEON else XposedKey.NUBIA_NOTIFICATION_NEON
    ) ?: "#FF2196F3|#FF9C27B0|60|20"

    fun applyNeon(id: String, settings: String) {
        if (id != "21" && id != "22") return
        viewModelScope.launch(Dispatchers.IO) {
            if (_isLoading.value) return@launch
            _isLoading.value = true
            OverlayUtils.disableOverlay("ReconifyComponent$category.overlay")
            val key = if (id == "22") XposedKey.NUBIA_NOTIFICATION_DUAL_NEON else XposedKey.NUBIA_NOTIFICATION_NEON
            RPrefs.prefs.edit().putString(key.name, settings).putString(prefKey.name, id).apply()
            _notificationStyle.value = id
            _isLoading.value = false
            _uiEvent.emit(ToastUiEvent.Applied)
        }
    }

    fun togglePack(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (_isLoading.value) return@launch

            _isLoading.value = true

            if (Build.DEVICE.equals("NX809J", true) || Build.MODEL.equals("NX809J", true)) {
                val selected = if (_notificationStyle.value == packId) prefDefaultValue else packId
                OverlayUtils.disableOverlay("ReconifyComponent$category.overlay")
                RPrefs.putString(prefKey, selected)
                _notificationStyle.value = selected
                _isLoading.value = false
                _uiEvent.emit(if (selected == prefDefaultValue) ToastUiEvent.Disabled else ToastUiEvent.Applied)
                return@launch
            }

            if (_notificationStyle.value == packId) {
                prefController.setBoolean(XposedKey.FIX_NOTIFICATION_COLOR, false)
                prefController.setBoolean(XposedKey.FIX_NOTIFICATION_FOOTER_BUTTON_COLOR, false)
                OverlayUtils.disableOverlay("ReconifyComponent$category.overlay")

                delay(1000)
                RPrefs.putString(prefKey, prefDefaultValue)
                _notificationStyle.value = prefDefaultValue
                _isLoading.value = false
                systemActionRepository.shouldRestartSystemUI()
                _uiEvent.emit(ToastUiEvent.Disabled)
                return@launch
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

            if (!hasError) {
                prefController.setBoolean(XposedKey.FIX_NOTIFICATION_COLOR, true)
                prefController.setBoolean(XposedKey.FIX_NOTIFICATION_FOOTER_BUTTON_COLOR, true)
                OverlayUtils.enableRoundnessIfDisabled()
            }

            delay(1000)
            _isLoading.value = false
            systemActionRepository.shouldRestartSystemUI()

            if (!hasError) {
                RPrefs.putString(prefKey, packId)
                _notificationStyle.value = packId
                _uiEvent.emit(ToastUiEvent.Applied)
            } else {
                _uiEvent.emit(ToastUiEvent.Error)
            }
        }
    }
}

package com.drdisagree.reconify.features.home.iconpack.viewmodels

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.reconify.core.utils.overlay.OverlayUtils
import com.drdisagree.reconify.data.models.IconPackPreview
import com.drdisagree.reconify.data.config.RPrefs
import com.drdisagree.reconify.data.keys.XposedKey
import com.drdisagree.reconify.data.repository.SystemActionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class IconPackViewModel @Inject constructor(
    private val systemActionRepository: SystemActionRepository
) : ViewModel() {

    private var hasCheckedStatus = false
    private val nubia = Build.MODEL.equals("NX809J", true) || Build.DEVICE.equals("NX809J", true)

    private val categories = listOf("IPAS", "IPSUI")

    private val _iconPackStates = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val iconPackStates: StateFlow<Map<String, Boolean>> = _iconPackStates.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    fun checkAllStatuses(iconPacks: List<IconPackPreview>) {
        if (!hasCheckedStatus) {
            iconPacks.forEach { pack -> checkStatus(pack.id) }
            hasCheckedStatus = true
        }
    }

    fun checkStatus(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val isEnabled = if (nubia) {
                RPrefs.getInt(XposedKey.NUBIA_HOME_ICON_PACK) == packId.toIntOrNull()
            } else OverlayUtils.isOverlayEnabled("ReconifyComponent${categories[0]}$packId.overlay")
            _iconPackStates.update { it + (packId to isEnabled) }
        }
    }

    fun togglePack(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val currentState = _iconPackStates.value[packId] ?: false
            val currentlyEnabledPack = _iconPackStates.value
                .entries
                .firstOrNull { it.value && it.key != packId }
                ?.key

            _isLoading.value = true
            delay(500)

            if (currentState) {
                OverlayUtils.disableOverlays(
                    *categories.map { category -> "ReconifyComponent$category$packId.overlay" }
                        .toTypedArray()
                )
            } else {
                OverlayUtils.enableOverlaysExclusiveInCategory(
                    *categories.map { category -> "ReconifyComponent$category$packId.overlay" }
                        .toTypedArray()
                )
            }

            if (nubia) RPrefs.putInt(XposedKey.NUBIA_HOME_ICON_PACK, if (currentState) 0 else (packId.toIntOrNull() ?: 0))
            delay(1500)
            _isLoading.value = false
            systemActionRepository.shouldRestartSystemUI()

            val toggledState = if (nubia) RPrefs.getInt(XposedKey.NUBIA_HOME_ICON_PACK) == packId.toIntOrNull()
                else OverlayUtils.isOverlayEnabled("ReconifyComponent${categories[0]}$packId.overlay")
            val previousState = currentlyEnabledPack?.let {
                if (nubia) RPrefs.getInt(XposedKey.NUBIA_HOME_ICON_PACK) == it.toIntOrNull()
                else OverlayUtils.isOverlayEnabled("ReconifyComponent${categories[0]}$it.overlay")
            }

            _iconPackStates.update { map ->
                val previousMap = currentlyEnabledPack?.let {
                    mapOf(it to (previousState ?: false))
                } ?: emptyMap()
                map + (packId to toggledState) + previousMap
            }
        }
    }
}
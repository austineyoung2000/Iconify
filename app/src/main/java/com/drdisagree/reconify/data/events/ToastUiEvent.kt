package com.drdisagree.reconify.data.events

sealed class ToastUiEvent {
    object Applied : ToastUiEvent()
    object Disabled : ToastUiEvent()
    object Error : ToastUiEvent()
}
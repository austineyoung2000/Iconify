package com.drdisagree.reconify.data.models

import android.os.Parcelable
import com.drdisagree.reconify.features.common.models.UiText
import kotlinx.parcelize.Parcelize

@Parcelize
data class SettingsIconsPreview(
    val title: UiText,
    val summary: UiText,
    val icons: List<Int>,
) : Parcelable
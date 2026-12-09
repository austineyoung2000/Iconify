package com.drdisagree.reconify.data.models

import android.os.Parcelable
import androidx.annotation.DrawableRes
import com.drdisagree.reconify.features.common.models.UiText
import kotlinx.parcelize.Parcelize

@Parcelize
data class ToastFramePreview(
    val id: String,
    val title: UiText,
    @param:DrawableRes val toastStyle: Int,
    val isApplied: Boolean = false,
) : Parcelable
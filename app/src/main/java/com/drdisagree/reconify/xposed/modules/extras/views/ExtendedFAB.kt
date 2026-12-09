package com.drdisagree.reconify.xposed.modules.extras.views

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.util.AttributeSet
import android.view.ContextThemeWrapper
import com.drdisagree.reconify.R
import com.drdisagree.reconify.xposed.HookRes.Companion.modRes
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton

class ExtendedFAB @JvmOverloads constructor(
    context: Context?,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : ExtendedFloatingActionButton(
    ContextThemeWrapper(object : ContextWrapper(context) {
        override fun getResources(): Resources {
            return modRes
        }
    }, com.google.android.material.R.style.Theme_MaterialComponents_DayNight),
    attrs,
    defStyleAttr
)
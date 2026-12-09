package com.drdisagree.reconify.core.preferences

class PreferenceListenerHandle internal constructor(
    internal val key: String?,
    internal val callback: (PreferenceChangeEvent) -> Unit,
)
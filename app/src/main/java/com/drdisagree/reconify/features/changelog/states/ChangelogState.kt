package com.drdisagree.reconify.features.changelog.states

import com.drdisagree.reconify.features.changelog.models.ChangelogData

sealed class ChangelogState {
    object Loading : ChangelogState()
    object Error : ChangelogState()
    data class Success(val data: ChangelogData) : ChangelogState()
}
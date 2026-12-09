package com.drdisagree.reconify.core.di

import com.drdisagree.reconify.core.preferences.PreferenceController
import com.drdisagree.reconify.data.storage.DataStoreStorage
import com.drdisagree.reconify.data.storage.SharedPreferencesStorage
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface PreferenceEntryPoint {
    fun dataStoreStorage(): DataStoreStorage
    fun sharedPrefsStorage(): SharedPreferencesStorage
    fun preferenceController(): PreferenceController
}
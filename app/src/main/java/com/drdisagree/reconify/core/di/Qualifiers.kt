package com.drdisagree.reconify.core.di

import javax.inject.Qualifier

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class SharedPrefs

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DataStore
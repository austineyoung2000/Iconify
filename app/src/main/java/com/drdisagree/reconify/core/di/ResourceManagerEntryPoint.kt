package com.drdisagree.reconify.core.di

import com.drdisagree.reconify.data.repository.DynamicResourceRepository
import com.drdisagree.reconify.data.repository.FabricatedResourceRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface ResourceManagerEntryPoint {

    fun dynamicResourceRepository(): DynamicResourceRepository

    fun fabricatedResourceRepository(): FabricatedResourceRepository
}
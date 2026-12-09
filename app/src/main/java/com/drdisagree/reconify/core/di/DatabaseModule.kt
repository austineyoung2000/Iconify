package com.drdisagree.reconify.core.di

import com.drdisagree.reconify.data.dao.DynamicResourceDao
import com.drdisagree.reconify.data.dao.FabricatedResourceDao
import com.drdisagree.reconify.data.database.ResourceDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(): ResourceDatabase {
        return ResourceDatabase.getInstance()
    }

    @Provides
    fun provideDynamicResourceDao(database: ResourceDatabase): DynamicResourceDao {
        return database.dynamicResourceDao()
    }

    @Provides
    fun provideFabricatedResourceDao(database: ResourceDatabase): FabricatedResourceDao {
        return database.fabricatedResourceDao()
    }
}
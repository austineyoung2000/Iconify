package com.drdisagree.reconify.data.database

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.drdisagree.reconify.app.Reconify.Companion.appContext
import com.drdisagree.reconify.data.common.Resources.RESOURCE_DATABASE_NAME
import com.drdisagree.reconify.data.dao.DynamicResourceDao
import com.drdisagree.reconify.data.dao.FabricatedResourceDao
import com.drdisagree.reconify.data.entity.DynamicResourceEntity
import com.drdisagree.reconify.data.entity.FabricatedResourceEntity

@Database(
    entities = [
        DynamicResourceEntity::class,
        FabricatedResourceEntity::class
    ],
    version = 3
)
abstract class ResourceDatabase : RoomDatabase() {

    abstract fun dynamicResourceDao(): DynamicResourceDao

    abstract fun fabricatedResourceDao(): FabricatedResourceDao

    companion object {

        @Volatile
        private var INSTANCE: ResourceDatabase? = null

        fun getInstance(): ResourceDatabase {
            return INSTANCE ?: synchronized(this) {
                Room
                    .databaseBuilder(
                    appContext,
                        ResourceDatabase::class.java,
                        RESOURCE_DATABASE_NAME
                    ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        fun reloadInstance() {
            synchronized(this) {
                INSTANCE = Room.databaseBuilder(
                    appContext,
                    ResourceDatabase::class.java,
                    RESOURCE_DATABASE_NAME
                ).fallbackToDestructiveMigration(true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
package com.disastermesh.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        MessageEntity::class,
        EndorsementEntity::class,
        PeerEntity::class,
        PeerStatsEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(MeshTypeConverters::class)
abstract class DisasterMeshDatabase : RoomDatabase() {
    abstract fun meshDao(): MeshDao

    companion object {
        @Volatile
        private var instance: DisasterMeshDatabase? = null

        fun getInstance(context: Context): DisasterMeshDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    DisasterMeshDatabase::class.java,
                    "disaster_mesh.db",
                ).build().also { instance = it }
            }
        }
    }
}

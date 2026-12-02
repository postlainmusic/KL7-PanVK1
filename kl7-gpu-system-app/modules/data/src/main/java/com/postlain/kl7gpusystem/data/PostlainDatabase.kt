package com.postlain.kl7gpusystem.data
import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.postlain.kl7gpusystem.data.dao.GameDao
import com.postlain.kl7gpusystem.data.dao.MediaDao
import com.postlain.kl7gpusystem.data.entity.*

@Database(entities=[GameEntity::class,MediaItemEntity::class,MediaSourceEntity::class,PlaybackProgressEntity::class],version=1,exportSchema=true)
abstract class PostlainDatabase : RoomDatabase() {
    abstract fun games(): GameDao
    abstract fun media(): MediaDao
    companion object {
        @Volatile private var instance: PostlainDatabase? = null
        @JvmStatic fun get(context: Context): PostlainDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(context.applicationContext,PostlainDatabase::class.java,"postlain-console.db")
                    .build().also { instance=it }
            }
    }
}

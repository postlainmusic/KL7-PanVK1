package com.postlain.kl7gpusystem.data.dao
import androidx.room.*
import com.postlain.kl7gpusystem.data.entity.*

@Dao interface MediaDao {
    @Query("SELECT * FROM media_items ORDER BY lastPlayedAt DESC, title COLLATE NOCASE ASC")
    fun getAllItems():List<MediaItemEntity>
    @Query("SELECT * FROM media_items WHERE mediaType=:type ORDER BY title COLLATE NOCASE ASC")
    fun getByType(type:String):List<MediaItemEntity>
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun upsertItem(item:MediaItemEntity)
    @Query("DELETE FROM media_items WHERE id=:id") fun deleteItem(id:String)
    @Query("SELECT * FROM media_sources ORDER BY displayName COLLATE NOCASE ASC")
    fun getSources():List<MediaSourceEntity>
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun upsertSource(source:MediaSourceEntity)
    @Query("DELETE FROM media_sources WHERE id=:id") fun deleteSource(id:String)
    @Query("SELECT * FROM playback_progress WHERE mediaId=:id LIMIT 1")
    fun getProgress(id:String):PlaybackProgressEntity?
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun saveProgress(progress:PlaybackProgressEntity)
}

package com.postlain.kl7gpusystem.data.dao;
import androidx.room.*;import com.postlain.kl7gpusystem.data.entity.*;import java.util.List;
@Dao public interface MediaDao{
 @Query("SELECT * FROM media_items ORDER BY lastPlayedAt DESC, title COLLATE NOCASE ASC") List<MediaItemEntity> getAllItems();
 @Query("SELECT * FROM media_items WHERE mediaType=:type ORDER BY title COLLATE NOCASE ASC") List<MediaItemEntity> getByType(String type);
 @Insert(onConflict=OnConflictStrategy.REPLACE) void upsertItem(MediaItemEntity item);
 @Query("DELETE FROM media_items WHERE id=:id") void deleteItem(String id);
 @Query("SELECT * FROM media_sources ORDER BY displayName COLLATE NOCASE ASC") List<MediaSourceEntity> getSources();
 @Insert(onConflict=OnConflictStrategy.REPLACE) void upsertSource(MediaSourceEntity source);
 @Query("DELETE FROM media_sources WHERE id=:id") void deleteSource(String id);
 @Query("SELECT * FROM playback_progress WHERE mediaId=:id LIMIT 1") PlaybackProgressEntity getProgress(String id);
 @Insert(onConflict=OnConflictStrategy.REPLACE) void saveProgress(PlaybackProgressEntity progress);
}

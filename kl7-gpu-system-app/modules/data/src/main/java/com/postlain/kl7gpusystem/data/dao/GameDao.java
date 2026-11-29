package com.postlain.kl7gpusystem.data.dao;
import androidx.room.*;import com.postlain.kl7gpusystem.data.entity.GameEntity;import java.util.List;
@Dao public interface GameDao{
 @Query("SELECT * FROM games ORDER BY favorite DESC, sortOrder ASC, title COLLATE NOCASE ASC") List<GameEntity> getAll();
 @Query("SELECT * FROM games WHERE id=:id LIMIT 1") GameEntity getById(String id);
 @Insert(onConflict=OnConflictStrategy.REPLACE) void upsert(GameEntity game);
 @Query("DELETE FROM games WHERE id=:id") void deleteById(String id);
 @Query("UPDATE games SET favorite=:favorite WHERE id=:id") void setFavorite(String id,boolean favorite);
}

package com.postlain.kl7gpusystem.data.dao
import androidx.room.*
import com.postlain.kl7gpusystem.data.entity.GameEntity

@Dao interface GameDao {
    @Query("SELECT * FROM games ORDER BY favorite DESC, sortOrder ASC, title COLLATE NOCASE ASC")
    fun getAll(): List<GameEntity>
    @Query("SELECT * FROM games WHERE id=:id LIMIT 1")
    fun getById(id:String): GameEntity?
    @Insert(onConflict=OnConflictStrategy.REPLACE) fun upsert(game:GameEntity)
    @Query("DELETE FROM games WHERE id=:id") fun deleteById(id:String)
    @Query("UPDATE games SET favorite=:favorite WHERE id=:id") fun setFavorite(id:String,favorite:Boolean)
}

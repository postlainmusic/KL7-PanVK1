package com.postlain.kl7gpusystem.data.entity
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName="playback_progress")
class PlaybackProgressEntity {
    @PrimaryKey @JvmField var mediaId:String=""
    @JvmField var positionMs:Long=0
    @JvmField var durationMs:Long=0
    @JvmField var updatedAt:Long=0
}

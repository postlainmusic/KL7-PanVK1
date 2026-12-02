package com.postlain.kl7gpusystem.data.entity
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName="media_items",indices=[Index(value=["sourceId"]),Index(value=["mediaType"]),Index(value=["seriesId"])])
class MediaItemEntity {
    @PrimaryKey @JvmField var id:String=""
    @JvmField var sourceId:String=""
    @JvmField var uri:String=""
    @JvmField var title:String=""
    @JvmField var mediaType:String="MOVIE"
    @JvmField var mimeType:String=""
    @JvmField var artworkUri:String=""
    @JvmField var seriesId:String=""
    @JvmField var durationMs:Long=0
    @JvmField var addedAt:Long=0
    @JvmField var lastPlayedAt:Long=0
}

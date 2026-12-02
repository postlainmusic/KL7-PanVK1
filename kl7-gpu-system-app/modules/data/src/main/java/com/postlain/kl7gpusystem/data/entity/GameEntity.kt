package com.postlain.kl7gpusystem.data.entity
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName="games")
class GameEntity {
    @PrimaryKey @JvmField var id:String=""
    @JvmField var title:String=""
    @JvmField var sourceType:String="ANDROID_APP"
    @JvmField var packageName:String=""
    @JvmField var launchComponent:String=""
    @JvmField var artworkUri:String=""
    @JvmField var category:String="GAMES"
    @JvmField var favorite:Boolean=false
    @JvmField var addedAt:Long=0
    @JvmField var lastPlayedAt:Long=0
    @JvmField var sortOrder:Int=0
}

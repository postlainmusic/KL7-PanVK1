package com.postlain.kl7gpusystem.data.entity
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName="media_sources")
class MediaSourceEntity {
    @PrimaryKey @JvmField var id:String=""
    @JvmField var treeUri:String=""
    @JvmField var displayName:String=""
    @JvmField var enabled:Boolean=true
    @JvmField var grantedFlags:Int=0
    @JvmField var addedAt:Long=0
}

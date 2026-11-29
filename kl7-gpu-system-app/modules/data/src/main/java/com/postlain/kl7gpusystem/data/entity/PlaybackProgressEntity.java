package com.postlain.kl7gpusystem.data.entity;
import androidx.annotation.NonNull;import androidx.room.Entity;import androidx.room.PrimaryKey;
@Entity(tableName="playback_progress") public class PlaybackProgressEntity{
 @PrimaryKey @NonNull public String mediaId="";public long positionMs;public long durationMs;public long updatedAt;
}

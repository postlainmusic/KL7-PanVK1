package com.postlain.kl7gpusystem.data.entity;
import androidx.annotation.NonNull;import androidx.room.Entity;import androidx.room.PrimaryKey;
@Entity(tableName="media_sources") public class MediaSourceEntity{
 @PrimaryKey @NonNull public String id="";@NonNull public String treeUri="";@NonNull public String displayName="";public boolean enabled=true;public int grantedFlags;public long addedAt;
}

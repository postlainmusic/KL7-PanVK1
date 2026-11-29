package com.postlain.kl7gpusystem.data.entity;
import androidx.annotation.NonNull;import androidx.room.Entity;import androidx.room.PrimaryKey;
@Entity(tableName="games") public class GameEntity{
 @PrimaryKey @NonNull public String id="";@NonNull public String title="";@NonNull public String sourceType="ANDROID_APP";@NonNull public String packageName="";@NonNull public String launchComponent="";@NonNull public String artworkUri="";@NonNull public String category="GAMES";public boolean favorite;public long addedAt;public long lastPlayedAt;public int sortOrder;
}

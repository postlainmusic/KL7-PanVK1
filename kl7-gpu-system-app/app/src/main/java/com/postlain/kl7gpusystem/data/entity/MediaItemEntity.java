package com.postlain.kl7gpusystem.data.entity;
import androidx.annotation.NonNull;import androidx.room.Entity;import androidx.room.Index;import androidx.room.PrimaryKey;
@Entity(tableName="media_items",indices={@Index("sourceId"),@Index("mediaType"),@Index("seriesId")}) public class MediaItemEntity{
 @PrimaryKey @NonNull public String id="";@NonNull public String sourceId="";@NonNull public String uri="";@NonNull public String title="";@NonNull public String mediaType="MOVIE";@NonNull public String mimeType="";@NonNull public String artworkUri="";@NonNull public String seriesId="";public long durationMs;public long addedAt;public long lastPlayedAt;
}

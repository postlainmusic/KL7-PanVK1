package com.postlain.kl7gpusystem.data;
import android.content.Context;import androidx.room.*;import com.postlain.kl7gpusystem.data.dao.*;import com.postlain.kl7gpusystem.data.entity.*;
@Database(entities={GameEntity.class,MediaItemEntity.class,MediaSourceEntity.class,PlaybackProgressEntity.class},version=1,exportSchema=false)
public abstract class PostlainDatabase extends RoomDatabase{
 private static volatile PostlainDatabase INSTANCE;public abstract GameDao games();public abstract MediaDao media();
 public static PostlainDatabase get(Context c){PostlainDatabase db=INSTANCE;if(db==null)synchronized(PostlainDatabase.class){db=INSTANCE;if(db==null){db=Room.databaseBuilder(c.getApplicationContext(),PostlainDatabase.class,"postlain-console.db").build();INSTANCE=db;}}return db;}
}

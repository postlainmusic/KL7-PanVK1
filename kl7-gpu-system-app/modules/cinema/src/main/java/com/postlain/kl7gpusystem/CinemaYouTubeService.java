package com.postlain.kl7gpusystem;

import android.content.Context;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Optional operator-owned YouTube Data API gateway. Never accepts a user API key. */
final class CinemaYouTubeService {
 static final class Video {
  final String id,title,channel,description,thumbnail,duration,views;
  Video(String id,String title,String channel,String description,String thumbnail,String duration,String views){
   this.id=id;this.title=title;this.channel=channel;this.description=description;
   this.thumbnail=thumbnail;this.duration=duration;this.views=views;
  }
 }
 private CinemaYouTubeService(){}
 static String endpoint(Context context){
  int res=context.getResources().getIdentifier("postlain_youtube_service_url","string",context.getPackageName());
  String raw=res==0?"":context.getString(res).trim();
  // Only an owner-hosted, HTTPS service should hold YouTube Data API credentials.
  return raw.startsWith("https://")?raw.replaceAll("/+$",""):"";
 }
 static boolean configured(Context context){return !endpoint(context).isEmpty();}
 static List<Video> search(Context context,String query,String category) throws Exception {
  if(!configured(context))throw new IllegalStateException("POSTLAIN YouTube service not configured");
  Uri url=Uri.parse(endpoint(context)+"/v1/youtube/search").buildUpon()
   .appendQueryParameter("q",query).appendQueryParameter("category",category).appendQueryParameter("limit","24").build();
  HttpURLConnection conn=(HttpURLConnection)new URL(url.toString()).openConnection();
  conn.setConnectTimeout(7000);conn.setReadTimeout(10000);
  conn.setRequestProperty("Accept","application/json");
  try {
   int status=conn.getResponseCode();
   if(status!=200)throw new java.io.IOException("Service HTTP "+status);
   byte[] bytes;
   try(InputStream stream=conn.getInputStream()){
    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
    byte[] buf=new byte[4096];int count;
    while((count=stream.read(buf))!=-1){
     if(out.size()+count>800000)throw new java.io.IOException("Response too large");
     out.write(buf,0,count);
    }
    bytes=out.toByteArray();
   }
   JSONArray list=new JSONObject(new String(bytes,StandardCharsets.UTF_8)).optJSONArray("items");
   ArrayList<Video> result=new ArrayList<>();
   if(list==null)return result;
   for(int i=0;i<list.length();i++){
    JSONObject item=list.optJSONObject(i);if(item==null)continue;
    JSONObject idObj=item.optJSONObject("id");
    String id=item.optString("videoId",idObj==null?item.optString("id"):idObj.optString("videoId"));
    if(!id.matches("[A-Za-z0-9_-]{11}"))continue;
    JSONObject snippet=item.optJSONObject("snippet");
    String title=item.optString("title",snippet==null?"":snippet.optString("title"));
    String channel=item.optString("channel",snippet==null?"":snippet.optString("channelTitle"));
    String description=item.optString("description",snippet==null?"":snippet.optString("description"));
    String poster=item.optString("thumbnail","");
    if(poster.isEmpty()&&snippet!=null){
     JSONObject thumbs=snippet.optJSONObject("thumbnails");
     JSONObject high=thumbs==null?null:thumbs.optJSONObject("high");
     if(high==null&&thumbs!=null)high=thumbs.optJSONObject("medium");
     if(high!=null)poster=high.optString("url","");
    }
    if(!poster.startsWith("https://"))poster="https://i.ytimg.com/vi/"+id+"/hqdefault.jpg";
    result.add(new Video(id,title,channel,description,poster,
     item.optString("duration",""),item.optString("views","")));
   }
   return result;
  }finally{conn.disconnect();}
 }
}

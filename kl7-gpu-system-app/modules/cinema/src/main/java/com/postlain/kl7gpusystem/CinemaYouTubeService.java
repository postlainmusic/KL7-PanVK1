package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * POSTLAIN's native YouTube discovery service. Credentials stay exclusively
 * in Cloudflare Secret storage. No YouTube mobile WebView or stream extractor.
 */
final class CinemaYouTubeService {
 static final String DEFAULT_ENDPOINT="https://postlain-cinema-api.postlain-music.workers.dev";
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
  String configured=res==0?DEFAULT_ENDPOINT:context.getString(res).trim();
  return configured.startsWith("https://")?configured.replaceAll("/+$",""):DEFAULT_ENDPOINT;
 }
 static boolean configured(Context context){return !endpoint(context).isEmpty();}
 static String cacheKey(String query,String category){
  return "yt_v3_"+Integer.toHexString((category+"|"+query).hashCode());
 }
 static List<Video> search(Context context,String query,String category) throws Exception {
  String key=cacheKey(query,category);
  SharedPreferences cache=context.getSharedPreferences("postlain_cinema_data_cache",Context.MODE_PRIVATE);
  Uri url=Uri.parse(endpoint(context)+"/v1/youtube/search").buildUpon()
   .appendQueryParameter("q",query).appendQueryParameter("category",category)
   .appendQueryParameter("region","VN").appendQueryParameter("limit","24").build();
  HttpURLConnection conn=null;
  try {
   conn=(HttpURLConnection)new URL(url.toString()).openConnection();
   conn.setConnectTimeout(7000);conn.setReadTimeout(10000);
   conn.setRequestProperty("Accept","application/json");
   int status=conn.getResponseCode();
   if(status!=200)throw new java.io.IOException("YouTube service HTTP "+status);
   byte[] bytes;
   try(InputStream in=conn.getInputStream()){
    java.io.ByteArrayOutputStream output=new java.io.ByteArrayOutputStream();
    byte[] buffer=new byte[4096];int n;
    while((n=in.read(buffer))!=-1){
     if(output.size()+n>1024*1024)throw new java.io.IOException("Large API response");
     output.write(buffer,0,n);
    }
    bytes=output.toByteArray();
   }
   String raw=new String(bytes,StandardCharsets.UTF_8);
   List<Video> list=parse(raw);
   cache.edit().putString(key,raw).apply();
   return list;
  }catch(Exception error){
   // Offline fallback remains native and does not open any external web UI.
   String raw=cache.getString(key,"");
   if(!raw.isEmpty()){
    try{return parse(raw);}catch(Exception ignored){}
   }
   throw error;
  }finally{if(conn!=null)conn.disconnect();}
 }
 private static List<Video> parse(String json) throws Exception {
  JSONArray list=new JSONObject(json).optJSONArray("items");
  ArrayList<Video> videos=new ArrayList<>();
  if(list==null)return videos;
  for(int i=0;i<list.length();i++){
   JSONObject item=list.optJSONObject(i);if(item==null)continue;
   JSONObject idObject=item.optJSONObject("id");
   String id=item.optString("videoId",idObject==null?item.optString("id"):idObject.optString("videoId"));
   if(!id.matches("[A-Za-z0-9_-]{11}"))continue;
   JSONObject snippet=item.optJSONObject("snippet");
   String title=item.optString("title",snippet==null?"":snippet.optString("title"));
   String channel=item.optString("channel",snippet==null?"":snippet.optString("channelTitle"));
   String description=item.optString("description",snippet==null?"":snippet.optString("description"));
   String poster=item.optString("thumbnail","");
   if(poster.isEmpty()&&snippet!=null){
    JSONObject thumbnails=snippet.optJSONObject("thumbnails");
    JSONObject high=thumbnails==null?null:thumbnails.optJSONObject("high");
    if(high==null&&thumbnails!=null)high=thumbnails.optJSONObject("medium");
    if(high!=null)poster=high.optString("url","");
   }
   if(!poster.startsWith("https://"))poster="https://i.ytimg.com/vi/"+id+"/hqdefault.jpg";
   videos.add(new Video(id,title,channel,description,poster,
     item.optString("duration",""),item.optString("views","")));
  }
  return videos;
 }
}

package com.postlain.kl7gpusystem;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Size;
import java.io.File;
import java.io.FileOutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** SAF-first, offline catalog. All scan/decode work must run off the UI thread. */
final class CinemaCatalog {
 private CinemaCatalog(){}
 static final class Entry {
  final Uri uri;
  final String name,format;
  final long duration;
  final int width,height;
  final Bitmap thumbnail;
  Entry(Uri u,String n,String f,long d,int w,int h,Bitmap b){
   uri=u;name=n;format=f;duration=d;width=w;height=h;thumbnail=b;
  }
  boolean vertical(){return height>0&&height>width;}
  String quality(){int pixels=Math.max(width,height);return pixels>=3800?"4K":pixels>=1900?"1080p":pixels>=1250?"720p":pixels>0?"SD":"VIDEO";}
  String aspect(){
   if(width<=0||height<=0)return "VIDEO";
   int a=width,b=height;
   while(b!=0){int r=a%b;a=b;b=r;}
   String ratio=(width/a)+":"+(height/a);
   if(vertical())return "PORTRAIT "+ratio;
   return width>=height*2?"ULTRAWIDE "+ratio:ratio;
  }
  String displayTitle(){
   return name.replaceFirst("(?i)\\.(mp4|mkv|webm|avi|mov|m4v|ts|m3u8)$","").replace('_',' ').trim();
  }
  String badge(){return "LOCAL MEDIA · "+format+" · "+quality()+" · "+aspect();}
  String length(){return time(duration);}
 }
 static String time(long ms){
  long s=Math.max(0,ms/1000),h=s/3600,m=(s/60)%60;
  return h>0?String.format(Locale.ROOT,"%d:%02d:%02d",h,m,s%60):String.format(Locale.ROOT,"%d:%02d",m,s%60);
 }
 static String title(Context c,Uri u){
  try(Cursor q=c.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){
   if(q!=null&&q.moveToFirst()){String s=q.getString(0);if(s!=null&&!s.isEmpty())return s;}
  }catch(Exception ignored){}
  String s=u.getLastPathSegment();return s==null?"Untitled video":s.substring(s.lastIndexOf('/')+1);
 }
 static String key(Uri uri){
  try{
   MessageDigest md=MessageDigest.getInstance("SHA-256");
   byte[] dig=md.digest(uri.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
   StringBuilder b=new StringBuilder();for(int i=0;i<16;i++)b.append(String.format(Locale.ROOT,"%02x",dig[i]&255));return b.toString();
  }catch(Exception ignored){return Integer.toHexString(uri.toString().hashCode());}
 }
 static long resume(Context context,Uri uri){
  return context.getSharedPreferences("postlain_cinema",Context.MODE_PRIVATE).getLong("position_"+key(uri),0);
 }
 static void save(Context context,Uri uri,long position,long duration){
  if(uri==null)return;
  long safe=(duration>0&&position>=duration-10000)?0:Math.max(0,position);
  context.getSharedPreferences("postlain_cinema",Context.MODE_PRIVATE).edit().putLong("position_"+key(uri),safe).apply();
 }
 static boolean pinned(Context context,Uri uri){
  return context.getSharedPreferences("postlain_cinema",Context.MODE_PRIVATE).getBoolean("pin_"+key(uri),false);
 }
 static void pin(Context context,Uri uri,boolean value){
  context.getSharedPreferences("postlain_cinema",Context.MODE_PRIVATE).edit().putBoolean("pin_"+key(uri),value).apply();
 }
 static List<Entry> read(ConsoleHost host,List<Uri> uris){
  ArrayList<Entry> entries=new ArrayList<>();
  ArrayList<Uri> sorted=new ArrayList<>(uris);
  Collections.sort(sorted,Comparator.comparing(u->title(host,u).toLowerCase(Locale.ROOT)));
  for(Uri uri:sorted){
   if(Thread.currentThread().isInterrupted())break;
   String name=title(host,uri),format="VIDEO";
   int dot=name.lastIndexOf('.');if(dot>=0)format=name.substring(dot+1).toUpperCase(Locale.ROOT);
   long duration=0;int width=0,height=0;
   Bitmap bitmap=readCached(host,uri);
   MediaMetadataRetriever retriever=new MediaMetadataRetriever();
   try{
    retriever.setDataSource(host,uri);
    duration=number(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
    width=(int)number(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
    height=(int)number(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
    int rotation=(int)number(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION));
    if(rotation==90||rotation==270){int w=width;width=height;height=w;}
    if(bitmap==null){
     // Some MKV/HEVC files have no decodable keyframe near the 1s mark.
     // Probe a small, bounded set of timestamps before falling back to the
     // platform thumbnail provider. Never report success for a null frame.
     long[] positions={0L,Math.min(2000000L,Math.max(0,duration*500L)),
       Math.min(5000000L,Math.max(0,duration*1000L))};
     for(long timeUs:positions){
      try{
       Bitmap frame=retriever.getFrameAtTime(timeUs,MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
       if(frame==null)continue;
       bitmap=scale(frame);
       if(frame!=bitmap)frame.recycle();
       break;
      }catch(RuntimeException ignored){}
     }
    }
   }catch(Exception ignored){}finally{try{retriever.release();}catch(Exception ignored){}}
   if(bitmap==null)try{bitmap=host.getContentResolver().loadThumbnail(uri,new Size(720,405),null);}catch(Exception ignored){}
   if(bitmap!=null&&!file(host,uri).isFile())writeCached(host,uri,bitmap);
   // Reduce large galleries to RGB_565 memory; video remains full quality during playback.
   if(bitmap!=null&&bitmap.getConfig()!=Bitmap.Config.RGB_565){Bitmap compact=bitmap.copy(Bitmap.Config.RGB_565,false);if(compact!=null){if(compact!=bitmap)bitmap.recycle();bitmap=compact;}}
   entries.add(new Entry(uri,name,format,duration,width,height,bitmap));
  }
  return entries;
 }
 private static long number(String value){try{return Long.parseLong(value);}catch(Exception ignored){return 0;}}
 private static Bitmap scale(Bitmap bitmap){
  if(bitmap.getWidth()<=512&&bitmap.getHeight()<=288)return bitmap;
  float ratio=Math.min(512f/bitmap.getWidth(),288f/bitmap.getHeight());
  return Bitmap.createScaledBitmap(bitmap,Math.max(1,Math.round(bitmap.getWidth()*ratio)),Math.max(1,Math.round(bitmap.getHeight()*ratio)),true);
 }
 private static File file(Context c,Uri u){
  File dir=new File(c.getCacheDir(),"cinema-thumbnails");if(!dir.exists())dir.mkdirs();
  return new File(dir,key(u)+".jpg");
 }
 private static Bitmap readCached(Context c,Uri u){
  File f=file(c,u);if(!f.isFile())return null;
  BitmapFactory.Options options=new BitmapFactory.Options();options.inPreferredConfig=Bitmap.Config.RGB_565;
  return BitmapFactory.decodeFile(f.getAbsolutePath(),options);
 }
 private static void writeCached(Context c,Uri u,Bitmap bitmap){
  File f=file(c,u),tmp=new File(f.getParentFile(),f.getName()+".tmp");
  try(FileOutputStream out=new FileOutputStream(tmp)){
   bitmap.compress(Bitmap.CompressFormat.JPEG,88,out);
   if(!tmp.renameTo(f))tmp.delete();
  }catch(Exception ignored){tmp.delete();}
 }
}

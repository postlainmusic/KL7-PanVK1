package com.postlain.kl7gpusystem;
import android.graphics.*;
import android.net.Uri;
import android.widget.ImageView;
import java.io.*;
import java.security.MessageDigest;
import java.util.Locale;
/** Bounded cached artwork for persisted user-selected hero images. */
final class HomeArtworkCache{
 private HomeArtworkCache(){}
 private static String digest(String s){
  try{byte[] bytes=MessageDigest.getInstance("SHA-256").digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   StringBuilder b=new StringBuilder();for(int i=0;i<16;i++)b.append(String.format(Locale.ROOT,"%02x",bytes[i]&255));return b.toString();}
  catch(Exception e){return Integer.toHexString(s.hashCode());}
 }
 static Bitmap decode(FeatureHost h,String uri,int width){
  if(uri==null||uri.isEmpty())return null;
  String key=uri+"@"+width;Bitmap cached=h.featureImages().get(key);
  if(cached!=null&&!cached.isRecycled())return cached;
  File dir=new File(h.getCacheDir(),"postlain-artwork");if(!dir.exists())dir.mkdirs();
  File disk=new File(dir,digest(key)+".webp");
  try{
   Bitmap bitmap=disk.isFile()?BitmapFactory.decodeFile(disk.getAbsolutePath()):null;
   if(bitmap==null){
    Uri source=Uri.parse(uri);BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
    try(InputStream in=h.getContentResolver().openInputStream(source)){BitmapFactory.decodeStream(in,null,o);}
    o.inJustDecodeBounds=false;o.inSampleSize=1;
    while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>width&&o.inSampleSize<64)o.inSampleSize*=2;
    try(InputStream in=h.getContentResolver().openInputStream(source)){bitmap=BitmapFactory.decodeStream(in,null,o);}
    if(bitmap!=null){File tmp=new File(dir,disk.getName()+".tmp");try(FileOutputStream out=new FileOutputStream(tmp)){bitmap.compress(Bitmap.CompressFormat.WEBP,95,out);}if(!tmp.renameTo(disk))tmp.delete();trim(dir,disk);}
   }
   if(bitmap!=null){disk.setLastModified(System.currentTimeMillis());h.featureImages().put(key,bitmap);}return bitmap;
  }catch(Exception ex){android.util.Log.w("PostlainArtwork","Artwork unavailable",ex);return null;}
 }
 static void load(FeatureHost h,ImageView view,String source,int width,boolean fade){
  if(source==null||source.isEmpty())return;
  view.setTag(source);
  Bitmap memory=h.featureImages().get(source+"@"+width);
  if(memory!=null){apply(h,view,memory,source,fade);return;}
  h.featureArtworkWorker().execute(()->{
   Bitmap b=decode(h,source,width);
   if(b!=null)h.runOnUiThread(()->apply(h,view,b,source,fade));
  });
 }
 private static void trim(File dir,File keep){
  File[] files=dir.listFiles((d,n)->n.endsWith(".webp"));if(files==null)return;
  java.util.Arrays.sort(files,java.util.Comparator.comparingLong(File::lastModified));long total=0;for(File f:files)total+=f.length();
  for(File f:files){if(total<=64L*1024*1024)break;if(f.equals(keep))continue;long size=f.length();if(f.delete())total-=size;}
 }
 private static void apply(FeatureHost h,ImageView view,Bitmap bitmap,String token,boolean fade){
  if(h.isDestroyed()||!token.equals(view.getTag()))return;
  view.setScaleType(ImageView.ScaleType.CENTER_CROP);view.setImageBitmap(bitmap);
  if(fade){view.setAlpha(0f);view.animate().alpha(1f).setDuration(h.v3MotionEnabled()?520:0).start();}
  else view.setAlpha(1f);
 }
}
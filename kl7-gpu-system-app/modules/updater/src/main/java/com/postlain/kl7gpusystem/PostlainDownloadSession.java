package com.postlain.kl7gpusystem;

import android.os.SystemClock;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resumable POSTLAIN release transfer. Never treats transport completion as verification. */
final class PostlainDownloadSession {
 interface Listener {
  void progress(long bytes,long total,double bytesPerSecond);
  void reconnect(int attempt,long delayMs);
 }
 private static final int MAX_ATTEMPTS=6;
 private static final long MAX_APK=180L*1024*1024;
 private static final Pattern RANGE=Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)");
 private static final String CLOUDFLARE_HOST="postlain-continuum.postlain-music.workers.dev";
 private static final Pattern CLOUDFLARE_PATH=Pattern.compile(
  "^/v2/android/developer/[0-9]{1,20}/[0-9]{1,10}/POSTLAIN-Console[.]apk$");
 private static final Pattern MODULE_PATH=Pattern.compile(
  "^/v3/android/developer/modules/[0-9]{1,20}/[0-9]{1,10}/[a-z][a-z0-9-]{2,63}/[0-9A-Za-z.-]{1,64}[.]pkg$");
 private static boolean trusted(URL url){
  if(!"https".equalsIgnoreCase(url.getProtocol())||url.getUserInfo()!=null||
     (url.getPort()!=-1&&url.getPort()!=443))return false;
  String host=url.getHost().toLowerCase(Locale.ROOT);
  if(host.equals(CLOUDFLARE_HOST))
   return (CLOUDFLARE_PATH.matcher(url.getPath()).matches()||MODULE_PATH.matcher(url.getPath()).matches())&&
      url.getQuery()==null&&url.getRef()==null;
  return host.equals("github.com")||host.equals("release-assets.githubusercontent.com")
    ||host.equals("objects.githubusercontent.com")||host.equals("github-releases.githubusercontent.com");
 }
 private static final class DownloadResponse implements Closeable {
  final HttpURLConnection conn;
  final InputStream stream;
  final boolean partial;
  final long total;
  DownloadResponse(HttpURLConnection c,boolean p,long t)throws IOException {
   conn=c;partial=p;total=t;stream=c.getInputStream();
  }
  @Override public void close()throws IOException{try{stream.close();}finally{conn.disconnect();}}
 }
 private static DownloadResponse open(String link,long offset)throws Exception{
  URL url=new URL(link);
  for(int redirects=0;redirects<8;redirects++){
   if(!trusted(url))throw new SecurityException("Unsafe release host");
   HttpURLConnection c=(HttpURLConnection)url.openConnection();
   c.setConnectTimeout(12000);c.setReadTimeout(25000);
   c.setInstanceFollowRedirects(false);
   c.setRequestProperty("Accept-Encoding","identity");
   c.setRequestProperty("User-Agent","POSTLAIN-Console/OTA");
   if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
   int code=c.getResponseCode();
   if(code>=300&&code<400){
    String next=c.getHeaderField("Location");c.disconnect();
    if(next==null)throw new IOException("Missing redirect");
    url=new URL(url,next);continue;
   }
   if(code!=200&&code!=206){
    c.disconnect();throw new IOException("HTTP "+code);
   }
   boolean partial=code==206;
   long total=-1;
   if(partial){
    String cr=c.getHeaderField("Content-Range");
    Matcher m=RANGE.matcher(cr==null?"":cr);
    if(!m.matches()){c.disconnect();throw new IOException("Invalid Content-Range");}
    long from=Long.parseLong(m.group(1)),to=Long.parseLong(m.group(2));
    total=Long.parseLong(m.group(3));
    if(from!=offset||to<from||total<=to||total>MAX_APK){
     c.disconnect();throw new IOException("Wrong Content-Range");
    }
   }else{
    total=c.getContentLengthLong();
    if(total>MAX_APK){c.disconnect();throw new IOException("APK oversized");}
   }
   return new DownloadResponse(c,partial,total);
  }
  throw new IOException("Too many release redirects");
 }
 private static String checksum(File f)throws Exception{
  MessageDigest md=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new BufferedInputStream(new FileInputStream(f))){
   byte[] b=new byte[65536];int n;
   while((n=in.read(b))!=-1)md.update(b,0,n);
  }
  StringBuilder out=new StringBuilder();
  for(byte b:md.digest())out.append(String.format(Locale.ROOT,"%02x",b&255));
  return out.toString();
 }
 static File download(String url,File apk,String expected,Listener listener)throws Exception{
  if(!expected.matches("[a-f0-9]{64}"))throw new SecurityException("Invalid release digest");
  if(apk.isFile()&&expected.equals(checksum(apk)))return apk;
  if(apk.exists()&&!apk.delete())throw new IOException("Cannot clear obsolete APK");
  File part=new File(apk.getParentFile(),apk.getName()+".part");
  if(part.isFile()&&part.length()>0&&expected.equals(checksum(part))){
   if(!part.renameTo(apk))throw new IOException("Cannot finalize recovered APK");
   return apk;
  }
  if(part.isFile()&&part.length()>MAX_APK&&!part.delete())throw new IOException("Oversized partial APK");
  int checksumRestarts=0;
  Exception last=null;
  for(int attempt=1;attempt<=MAX_ATTEMPTS;attempt++){
   long offset=part.isFile()?part.length():0L;
   if(offset>0&&expected.equals(checksum(part))){
    if(!part.renameTo(apk))throw new IOException("Cannot finalize complete partial APK");
    return apk;
   }
   long began=SystemClock.elapsedRealtime(),lastUi=0L;
   try(DownloadResponse response=open(url,offset)){
    if(offset>0&&!response.partial){
     if(!part.delete())throw new IOException("Cannot restart unresumable transfer");
     offset=0;
    }
    final long base=offset;
    final long total=response.total;
    long current=offset;
    try(FileOutputStream out=new FileOutputStream(part,offset>0)){
     byte[] buffer=new byte[65536];int n;
     while((n=response.stream.read(buffer))!=-1){
      current+=n;
      if(current>MAX_APK||(total>0&&current>total))throw new IOException("Invalid transfer length");
      out.write(buffer,0,n);
      long now=SystemClock.elapsedRealtime();
      if(now-lastUi>=220){
       listener.progress(current,total,(current-base)*1000d/Math.max(1,now-began));
       lastUi=now;
      }
     }
     out.getFD().sync();
    }
    listener.progress(current,total,(current-base)*1000d/Math.max(1,SystemClock.elapsedRealtime()-began));
    if(total>0&&current!=total)throw new IOException("Truncated transfer");
    if(expected.equals(checksum(part))){
     if(!part.renameTo(apk))throw new IOException("Cannot finalize verified APK");
     return apk;
    }
    checksumRestarts++;
    if(!part.delete())throw new IOException("Cannot clear corrupted APK");
    if(checksumRestarts>=2)throw new SecurityException("APK checksum mismatch");
    last=new IOException("Checksum mismatch; restarting clean download");
   }catch(SecurityException e){throw e;
   }catch(Exception e){last=e;}
   if(attempt<MAX_ATTEMPTS){
    long delay=Math.min(16000L,1000L<<(attempt-1));
    listener.reconnect(attempt,delay);
    try{Thread.sleep(delay);}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("Update interrupted",e);}
   }
  }
  throw new IOException("Transfer retries exhausted",last);
 }
}

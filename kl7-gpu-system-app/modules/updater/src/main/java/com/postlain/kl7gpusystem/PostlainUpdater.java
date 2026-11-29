package com.postlain.kl7gpusystem;
import android.app.*;import android.content.*;import android.content.pm.*;import android.net.Uri;import android.os.*;import android.provider.Settings;import android.widget.Toast;
import java.io.*;import java.net.*;import java.security.*;import java.util.Locale;import java.util.concurrent.*;import java.util.regex.*;import org.json.*;
/** Signed GitHub Release updater. Downloaded APK stays in private scoped storage until confirmed installed. */
public final class PostlainUpdater {
 private static final String API="https://api.github.com/repos/postlainmusic/KL7-PanVK1/releases/tags/console-dev";
 private static final String ORIGIN="https://github.com/postlainmusic/KL7-PanVK1/releases/download/";
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static final String PREF="postlain_ota";private static volatile boolean busy;
 private PostlainUpdater(){}
 private static SharedPreferences pref(Context c){return c.getSharedPreferences(PREF,0);}
 public static int code(Context c){try{return (int)c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();}catch(Exception ex){return 0;}}
 public static String version(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ex){return "unknown";}}
 public static boolean enabled(Context c){return pref(c).getBoolean("enabled",true);}
 public static void toggle(Context c){pref(c).edit().putBoolean("enabled",!enabled(c)).apply();}
 public static void cleanup(Context c){int pending=pref(c).getInt("pending",0);String filename=pref(c).getString("file","");
  if(pending>0&&code(c)>=pending){File folder=c.getExternalFilesDir("updates");if(folder!=null&&!filename.isEmpty())new File(folder,filename).delete();
   pref(c).edit().remove("pending").remove("file").apply();}
 }
 public static void init(Activity a){cleanup(a);if(enabled(a))check(a,false);}
 private static void show(Activity a,String text){MAIN.post(()->{if(!a.isDestroyed())Toast.makeText(a,text,Toast.LENGTH_LONG).show();});}
 private static final class ReleaseStream extends FilterInputStream {
  final HttpURLConnection connection;final long size;
  ReleaseStream(HttpURLConnection c)throws IOException{super(c.getInputStream());connection=c;size=c.getContentLengthLong();}
  @Override public void close()throws IOException{try{super.close();}finally{connection.disconnect();}}
 }
 private static InputStream fetch(String link)throws Exception{
  URL u=new URL(link);
  for(int i=0;i<7;i++){if(!"https".equalsIgnoreCase(u.getProtocol()))throw new SecurityException("HTTPS only");
   HttpURLConnection c=(HttpURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);
   c.setConnectTimeout(12000);c.setReadTimeout(60000);c.setRequestProperty("User-Agent","POSTLAIN-Console");
   int status=c.getResponseCode();
   if(status>=300&&status<400){String next=c.getHeaderField("Location");c.disconnect();if(next==null)throw new IOException("No redirect");u=new URL(u,next);continue;}
   if(status!=200){c.disconnect();throw new IOException("HTTP "+status);}
   return new ReleaseStream(c);
  }throw new IOException("Too many redirects");
 }
 private static String text(String link)throws Exception{try(InputStream in=fetch(link);ByteArrayOutputStream out=new ByteArrayOutputStream()){
  byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>512*1024)throw new IOException("Metadata oversized");}return out.toString("UTF-8");}}
 public static void check(Activity a,boolean manual){
  if(busy){if(manual)show(a,"Already checking updates");return;}busy=true;
  IO.execute(()->{try{JSONObject rel=new JSONObject(text(API));
   Matcher m=Pattern.compile("POSTLAIN_VERSION_CODE=(\\d+)").matcher(rel.optString("body",""));
   if(!m.find())throw new IOException("Missing version data");int latest=Integer.parseInt(m.group(1));
   if(latest<=code(a)){if(manual)show(a,"You have the latest POSTLAIN");return;}
   String apk=null,sum=null;JSONArray assets=rel.getJSONArray("assets");
   for(int i=0;i<assets.length();i++){JSONObject x=assets.getJSONObject(i);String n=x.optString("name");
    if(n.equals("POSTLAIN-Console.apk"))apk=x.optString("browser_download_url");
    if(n.equals("POSTLAIN-Console.apk.sha256"))sum=x.optString("browser_download_url");
   }
   if(apk==null||sum==null||!apk.startsWith(ORIGIN)||!sum.startsWith(ORIGIN))throw new SecurityException("Untrusted release");
   String hash=text(sum).trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
   if(!hash.matches("[a-f0-9]{64}"))throw new IOException("Invalid checksum");
   final String link=apk,sha=hash;
   MAIN.post(()->{if(a.isDestroyed()||a.isFinishing())return;
    if(!manual&&enabled(a)){
     // Automatic download is safe; Android still requires user approval to install.
     download(a,latest,link,sha,null);
    }else{
     PostlainUpdateDialog.show(a,code(a),latest,ui->download(a,latest,link,sha,ui));
    }
   });
  }catch(Exception e){if(manual)show(a,"Update check failed: "+e.getMessage());}finally{busy=false;}});
 }
 private static void download(Activity a,int latest,String url,String expected,PostlainUpdateDialog ui){
  IO.execute(()->{File folder=a.getExternalFilesDir("updates");if(folder==null){
   MAIN.post(()->{if(ui!=null)ui.error("Storage unavailable",()->download(a,latest,url,expected,ui));else show(a,"Update storage unavailable");});return;
  }
   if(!folder.exists()&&!folder.mkdirs()){
    MAIN.post(()->{if(ui!=null)ui.error("Cannot create update folder",()->download(a,latest,url,expected,ui));else show(a,"Cannot create update folder");});return;
   }
   File apk=new File(folder,"postlain-"+latest+".apk");
   try{MessageDigest sha=MessageDigest.getInstance("SHA-256");
    try(InputStream in=fetch(url);FileOutputStream out=new FileOutputStream(apk)){
     long expectedBytes=in instanceof ReleaseStream?((ReleaseStream)in).size:-1;
     byte[] b=new byte[32768];int n;long size=0;
     long began=SystemClock.elapsedRealtime(),last=began;
     while((n=in.read(b))!=-1){
      size+=n;if(size>180L*1024*1024)throw new IOException("APK too large");
      sha.update(b,0,n);out.write(b,0,n);
      long now=SystemClock.elapsedRealtime();
      if(now-last>=240){final long downloaded=size,total=expectedBytes;
       final double speed=downloaded*1000d/Math.max(1,now-began);
       if(ui!=null)MAIN.post(()->ui.progress(downloaded,total,speed));last=now;
      }
     }
     out.getFD().sync();
     final long downloaded=size,total=expectedBytes;
     final double speed=downloaded*1000d/Math.max(1,SystemClock.elapsedRealtime()-began);
     if(ui!=null)MAIN.post(()->{ui.progress(downloaded,total,speed);ui.setState("Verifying update",
       "Checking SHA-256 integrity of downloaded APK…",true);});
    }
    StringBuilder got=new StringBuilder();for(byte v:sha.digest())got.append(String.format(Locale.ROOT,"%02x",v&255));
    if(!expected.equals(got.toString()))throw new SecurityException("SHA-256 mismatch");
    pref(a).edit().putInt("pending",latest).putString("file",apk.getName()).apply();
    MAIN.post(()->{
     if(a.isDestroyed()||a.isFinishing())return;
     if(ui!=null){ui.verified();ui.installing();}
     else show(a,"POSTLAIN update downloaded and verified. Confirm Android installation.");
     install(a,apk);
    });
   }catch(Exception e){
    apk.delete();MAIN.post(()->{
     if(ui!=null)ui.error("Download/verification failed: "+e.getMessage(),
       ()->download(a,latest,url,expected,ui));
     else show(a,"Update download failed: "+e.getMessage());
    });
   }
  });
 }
 private static void install(Activity a,File apk){
  if(a.isDestroyed()||!apk.isFile())return;
  if(!a.getPackageManager().canRequestPackageInstalls()){
   show(a,"Enable installation permission, then retry in SYSTEM");
   a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));return;
  }
  IO.execute(()->{try{
   PackageInstaller installer=a.getPackageManager().getPackageInstaller();
   PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
   params.setAppPackageName(a.getPackageName());int sessionId=installer.createSession(params);
   try(PackageInstaller.Session session=installer.openSession(sessionId)){
    try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("POSTLAIN.apk",0,apk.length())){
     byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);session.fsync(out);
    }
    Intent callback=new Intent(a,a.getClass()).setAction("com.postlain.kl7gpusystem.UPDATE_RESULT").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent pending=PendingIntent.getActivity(a,sessionId,callback,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
    session.commit(pending.getIntentSender());
   }
  }catch(Exception ex){show(a,"Installation failed: "+ex.getMessage());}});
 }
 public static void retry(Activity a){
  int pending=pref(a).getInt("pending",0);String file=pref(a).getString("file","");
  File folder=a.getExternalFilesDir("updates"),apk=folder==null?null:new File(folder,file);
  if(pending>code(a)&&!file.isEmpty()&&apk!=null&&apk.isFile())install(a,apk);else check(a,true);
 }
 public static void result(Activity a,Intent i){
  if(i==null||!"com.postlain.kl7gpusystem.UPDATE_RESULT".equals(i.getAction()))return;
  int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
  if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
   Intent consent=i.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class);
   if(consent!=null){consent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);a.startActivity(consent);}
  }else if(status!=PackageInstaller.STATUS_SUCCESS)show(a,"Installation incomplete. APK kept for retry.");
 }
}
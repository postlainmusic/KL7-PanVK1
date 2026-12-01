package com.postlain.kl7gpusystem;
import android.app.*;import android.content.*;import android.content.pm.*;import android.net.Uri;import android.os.*;import android.provider.Settings;import android.widget.Toast;
import java.io.*;import java.net.*;import java.security.*;import java.util.Locale;import java.util.concurrent.*;import java.util.regex.*;import org.json.*;
/** Signed GitHub Release updater. Downloaded APK stays in private scoped storage until confirmed installed. */
public final class PostlainUpdater {
 private static final String API="https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/release";
 private static final String FALLBACK_API="https://github.com/postlainmusic/KL7-PanVK1/releases/download/console-dev/latest.json";
 private static final String CLOUDFLARE_APK="https://postlain-continuum.postlain-music.workers.dev/v2/android/developer/";
 private static final long CHECK_INTERVAL_MS=2L*60*1000;
 private static final long BACKOFF_MS=60L*1000;
 private static final long SAFE_RECHECK_MS=3000;
 private static final String KEY_IGNORED="ignored_version";
 private static volatile PostlainUpdateDialog activeUi;
 private static volatile boolean foreground=false;
 private static volatile boolean installRequested=false;
 private static volatile boolean manualRequested=false;
 private static volatile boolean inPlayback=false;
 private static volatile boolean outsideLauncher=false;
 private static volatile boolean ready=false;
 private static final Runnable LOOP=new Runnable(){public void run(){Activity activity=activeActivity;
  if(activity!=null&&foreground&&enabled(activity)){check(activity,false);PostlainModuleManager.check(activity,false);MAIN.postDelayed(this,CHECK_INTERVAL_MS);}
 }};
 private static Activity activeActivity;
 private static final String KEY_CHECKED_AT="checked_at";
 private static final String ORIGIN="https://github.com/postlainmusic/KL7-PanVK1/releases/download/";
 private static final ExecutorService IO=Executors.newSingleThreadExecutor();private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static final String PREF="postlain_ota";private static volatile boolean busy;
 private PostlainUpdater(){}
 private static SharedPreferences pref(Context c){return c.getSharedPreferences(PREF,0);}
 public static String state(Context c){return pref(c).getString("state","IDLE");}
 public static void observeState(Context c,SharedPreferences.OnSharedPreferenceChangeListener listener){
  pref(c).registerOnSharedPreferenceChangeListener(listener);
 }
 public static void stopObservingState(Context c,SharedPreferences.OnSharedPreferenceChangeListener listener){
  pref(c).unregisterOnSharedPreferenceChangeListener(listener);
 }
 private static void stage(Context c,String stage){
  pref(c).edit().putString("state",stage).putLong("state_at",System.currentTimeMillis()).apply();
  android.util.Log.i("POSTLAIN_OTA","stage="+stage);
 }
 public static int code(Context c){try{return (int)c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();}catch(Exception ex){return 0;}}
 public static String version(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ex){return "unknown";}}
 public static boolean enabled(Context c){return pref(c).getBoolean("enabled",true);}
 public static void toggle(Context c){
  boolean on=!enabled(c);if(!on)manualRequested=false;pref(c).edit().putBoolean("enabled",on).putLong(KEY_CHECKED_AT,0L).apply();
  if(c instanceof Activity){Activity a=(Activity)c;if(on){foreground(a,true);check(a,false);}else{MAIN.removeCallbacks(LOOP);if(activeUi!=null){activeUi.dismiss();activeUi=null;}}}
 }
 public static void cleanup(Context c){int pending=pref(c).getInt("pending",0);String filename=pref(c).getString("file","");
  if(pending>0&&code(c)>=pending){File folder=c.getExternalFilesDir("updates");if(folder!=null&&!filename.isEmpty())new File(folder,filename).delete();
   pref(c).edit().remove("pending").remove("file").apply();}
 }
 public static void init(Activity a){
  cleanup(a);ready=true;activeActivity=a;
  PostlainModuleBackgroundJob.schedule(a);
  if(enabled(a)){check(a,false);PostlainModuleManager.check(a,false);}
 }
 public static void foreground(Activity a,boolean value){
  activeActivity=a;foreground=value;
  if(value){
   PostlainUpdateRecovery.recoveredInForeground(a);
   outsideLauncher=false;
   PostlainUpdateNotice.showPending(a);
   PostlainModuleManager.check(a,false);
   MAIN.removeCallbacks(LOOP);MAIN.postDelayed(LOOP,10000);
   if(ready){resumePrepared(a);check(a,false);}
  }else MAIN.removeCallbacks(LOOP);
 }
 public static void activityState(Activity a,boolean playback,boolean leftLauncher){
  activeActivity=a;inPlayback=playback;outsideLauncher=leftLauncher;
  if(!playback&&!leftLauncher&&ready&&foreground){
    MAIN.postDelayed(()->{if(!a.isDestroyed()&&foreground&&ready){
       PostlainUpdateNotice.showPending(a);resumePrepared(a);check(a,false);
       PostlainModuleManager.check(a,true);
      }},SAFE_RECHECK_MS);
  }
 }
 public static void stop(Activity a){if(activeActivity==a){activeActivity=null;foreground=false;MAIN.removeCallbacks(LOOP);activeUi=null;}}
 public static boolean isSafeForModuleActivation(){
  Activity a=activeActivity;
  return a!=null&&foreground&&ready&&!a.isDestroyed()&&!a.isFinishing()&&!inPlayback&&!outsideLauncher;
 }
 private static boolean safe(Activity a){return (enabled(a)||manualRequested)&&foreground&&ready&&!a.isDestroyed()&&!a.isFinishing()&&!inPlayback&&!outsideLauncher;}
 private static void resumePrepared(Activity a){
  if(!safe(a)||installRequested)return;
  int pending=pref(a).getInt("pending",0);
  if(pending<=code(a))return;
  String name=pref(a).getString("file","");
  if(!name.matches("postlain-[0-9]+[.]apk"))return;
  File folder=a.getExternalFilesDir("updates");
  File apk=folder==null?null:new File(folder,name);
  if(apk==null||!apk.isFile()){
   pref(a).edit().remove("pending").remove("file").putLong(KEY_CHECKED_AT,0L).apply();
   stage(a,"UPDATE_AVAILABLE");check(a,manualRequested);return;
  }
  installRequested=true;
  IO.execute(()->{
   try{
    verifySignedApk(a,apk,pending);
    MAIN.post(()->{
     if(!safe(a)){installRequested=false;return;}
     if(activeUi==null||!activeUi.isShowing()){
       activeUi=PostlainUpdateDialog.showAuto(a,code(a),pending,
         pref(a).getString("pending_version","Update"),"Verified update ready",false);
     }
     if(activeUi!=null){activeUi.verified();activeUi.installing();}
     stage(a,"INSTALL_REQUESTED");
     install(a,apk);
    });
   }catch(Exception fail){
    installRequested=false;
    pref(a).edit().remove("pending").remove("file").apply();
    MAIN.post(()->{if(activeUi!=null)activeUi.error("Cached update verification failed",()->{activeUi.dismiss();activeUi=null;check(a,true);});else check(a,true);});
   }
  });
 }
 private static void applyWhenSafe(Activity a,int latest,String versionName,String changelog,boolean mandatory,String link,String sha){
  if(!safe(a)){pref(a).edit().putLong(KEY_CHECKED_AT,0).apply();return;}
  if(activeUi!=null&&activeUi.isShowing())return;
  PostlainUpdateDialog ui=PostlainUpdateDialog.showAuto(a,code(a),latest,versionName,changelog,mandatory);
  if(ui==null)return;
  activeUi=ui;
  download(a,latest,link,sha,ui);
 }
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
   c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");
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
  long now=System.currentTimeMillis();
  if(!enabled(a)&&!manual)return;
  if(!PostlainModuleManager.networkAllowed(a)){
   stage(a,"WAITING_FOR_NETWORK_POLICY");
   if(manual)show(a,"Network policy: connect to Wi-Fi before updating");
   return;
  }
  if(!manual&&(!foreground||!ready))return;
  if(!manual&&now-pref(a).getLong(KEY_CHECKED_AT,0L)<CHECK_INTERVAL_MS)return;
  if(busy||installRequested||(activeUi!=null&&activeUi.isShowing())){if(manual)show(a,"Update already in progress");return;}busy=true;
  stage(a,"CHECKING");
  IO.execute(()->{try{
   JSONObject manifest;
   try{manifest=new JSONObject(text(API));}catch(Exception gatewayUnavailable){manifest=new JSONObject(text(FALLBACK_API));}
   int latest=manifest.getInt("versionCode");
   String versionName=manifest.getString("versionName");
   String link=manifest.getString("apkUrl");
   String sha=manifest.getString("sha256").toLowerCase(Locale.ROOT);
   String changelog=manifest.optString("changelog","");
   boolean mandatory=manifest.optBoolean("mandatory",false);
   boolean trustedCloudflare=link.startsWith(CLOUDFLARE_APK)&&link.substring(CLOUDFLARE_APK.length()).matches("[0-9]{1,20}/[0-9]{1,10}/POSTLAIN-Console[.]apk");
   if(latest<=0||versionName.isEmpty()||!sha.matches("[a-f0-9]{64}")||
       !(trustedCloudflare||link.equals(ORIGIN+"console-dev/POSTLAIN-Console.apk")))throw new SecurityException("Invalid OTA manifest");
   String immutable=manifest.optString("immutableApkUrl","");
   final String downloadLink=trustedCloudflare?link:immutable.equals(ORIGIN+"console-dev/POSTLAIN-Console-"+latest+"-"+sha.substring(0,16)+".apk")?immutable:link;
   pref(a).edit().putLong(KEY_CHECKED_AT,System.currentTimeMillis()).apply();
   if(latest<=code(a)){stage(a,"UP_TO_DATE");if(manual)show(a,"You have the latest POSTLAIN");return;}
   stage(a,"UPDATE_AVAILABLE");
   pref(a).edit().putString("pending_version",versionName)
    .putString("pending_changelog",changelog).apply();
   if(pref(a).getInt("pending",0)>=latest){
     MAIN.post(()->{if(manual)manualRequested=true;resumePrepared(a);});return;
   }
   MAIN.post(()->{if(a.isDestroyed()||a.isFinishing())return;
    if(manual){
      if(activeUi!=null&&activeUi.isShowing())return;
      activeUi=PostlainUpdateDialog.show(a,code(a),latest,versionName,changelog,mandatory,
       ui->{manualRequested=true;download(a,latest,downloadLink,sha,ui);});
    }else{
      applyWhenSafe(a,latest,versionName,changelog,mandatory,downloadLink,sha);
    }
   });
  }catch(Exception e){
   stage(a,"CHECK_FAILED");
   if(manual)show(a,"Update check failed: "+e.getMessage());
   else pref(a).edit().putLong(KEY_CHECKED_AT,System.currentTimeMillis()-CHECK_INTERVAL_MS+BACKOFF_MS).apply();
  }finally{busy=false;}});
 }

 private static void download(Activity a,int latest,String url,String expected,PostlainUpdateDialog ui){
  stage(a,"DOWNLOADING");
  pref(a).edit().putInt("downloading_version",latest).putString("downloading_sha",expected).apply();
  IO.execute(()->{
   File folder=a.getExternalFilesDir("updates");
   if(folder==null||(!folder.exists()&&!folder.mkdirs())){
    stage(a,"STORAGE_UNAVAILABLE");
    MAIN.post(()->{if(ui!=null)ui.error("Not enough storage for update",()->download(a,latest,url,expected,ui));});
    return;
   }
   File apk=new File(folder,"postlain-"+latest+".apk");
   try{
    File result=PostlainDownloadSession.download(url,apk,expected,new PostlainDownloadSession.Listener(){
     @Override public void progress(long bytes,long total,double speed){
      MAIN.post(()->{if(ui!=null)ui.progress(bytes,total,speed);});
     }
     @Override public void reconnect(int attempt,long delay){
      stage(a,"RECONNECTING");
      MAIN.post(()->{if(ui!=null)ui.reconnecting(attempt,delay);});
     }
    });
    verifySignedApk(a,result,latest);
    stage(a,"VERIFIED");
    pref(a).edit().putInt("pending",latest).putString("file",apk.getName())
     .remove("downloading_version").remove("downloading_sha").apply();
    MAIN.post(()->{
     if(a.isDestroyed()||a.isFinishing())return;
     if(!safe(a)){
      stage(a,"WAITING_FOR_IDLE");
      if(ui!=null){ui.setState("Update ready","Verified. Installation begins when gameplay ends.",true);ui.dismiss();activeUi=null;}
      pref(a).edit().putLong(KEY_CHECKED_AT,0).apply();return;
     }
     installRequested=true;
     stage(a,"INSTALL_REQUESTED");
     if(ui!=null){ui.verified();ui.installing();}
     install(a,apk);
    });
   }catch(SecurityException security){
    stage(a,"VERIFICATION_FAILED");
    android.util.Log.w("POSTLAIN_OTA","Verification failed for build "+latest,security);
    PostlainLogger.error("updater","APK_VERIFICATION_REJECTED",security);
    apk.delete();
    MAIN.post(()->{if(ui!=null)ui.error("Update verification failed: "+security.getMessage()+". No APK installed.",()->{
     if(ui!=null)ui.dismiss();activeUi=null;manualRequested=false;pref(a).edit().putLong(KEY_CHECKED_AT,0L).apply();check(a,true);
    });});
   }catch(Exception failure){
    PostlainLogger.error("updater","DOWNLOAD_RETRY",failure);
    stage(a,"RETRY_SCHEDULED");
    MAIN.post(()->{
     if(ui!=null)ui.reconnecting(0,45000);
     scheduleAutoResume(a,latest,url,expected,ui);
    });
   }
  });
 }
 private static void scheduleAutoResume(Activity a,int latest,String url,String expected,PostlainUpdateDialog ui){
  MAIN.postDelayed(()->{
   if(a.isDestroyed()||a.isFinishing()||(!enabled(a)&&!manualRequested)||code(a)>=latest)return;
   if(!safe(a)){scheduleAutoResume(a,latest,url,expected,ui);return;}
   download(a,latest,url,expected,ui);
  },45000);
 }
 private static void verifySignedApk(Context context,File apk,int expectedCode)throws Exception {
  PackageManager pm=context.getPackageManager();
  PackageInfo installed=pm.getPackageInfo(context.getPackageName(),PackageManager.GET_SIGNING_CERTIFICATES);
  PackageInfo downloaded=pm.getPackageArchiveInfo(apk.getAbsolutePath(),PackageManager.GET_SIGNING_CERTIFICATES);
  if(downloaded==null||!context.getPackageName().equals(downloaded.packageName))
   throw new SecurityException("Update package name mismatch");
  if(downloaded.getLongVersionCode()!=expectedCode||downloaded.getLongVersionCode()<=installed.getLongVersionCode())
   throw new SecurityException("Update version mismatch");
  if(installed.signingInfo==null||downloaded.signingInfo==null)
   throw new SecurityException("APK signing metadata unavailable");
  android.content.pm.Signature[] current=installed.signingInfo.getApkContentsSigners();
  android.content.pm.Signature[] next=downloaded.signingInfo.getApkContentsSigners();
  if(current.length!=1||next.length!=1||
      !MessageDigest.isEqual(current[0].toByteArray(),next[0].toByteArray()))
   throw new SecurityException("APK signing certificate mismatch");
 }
 private static void install(Activity a,File apk){
  if(a.isDestroyed()||!apk.isFile())return;
  if(!a.getPackageManager().canRequestPackageInstalls()){
   installRequested=false;
   stage(a,"ANDROID_PERMISSION_REQUIRED");
   if(activeUi!=null)activeUi.error("Android installation permission is required.",()->retry(a));
   show(a,"Allow POSTLAIN to install its verified updates");
   a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+a.getPackageName())));return;
  }
  IO.execute(()->{try{
   PackageInstaller installer=a.getPackageManager().getPackageInstaller();
   PackageInstaller.SessionParams params=new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
   params.setAppPackageName(a.getPackageName());
   if(Build.VERSION.SDK_INT>=31)params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED);
   // Persist the target before committing: Android kills this process during replacement.
   PostlainUpdateRecovery.prepare(a,code(a),pref(a).getInt("pending",0));
   int sessionId=installer.createSession(params);
   try(PackageInstaller.Session session=installer.openSession(sessionId)){
    try(InputStream in=new FileInputStream(apk);OutputStream out=session.openWrite("POSTLAIN.apk",0,apk.length())){
     byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);session.fsync(out);
    }
    Intent callback=new Intent(a,a.getClass()).setAction("com.postlain.kl7gpusystem.UPDATE_RESULT").addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent pending=PendingIntent.getActivity(a,sessionId,callback,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_MUTABLE);
    session.commit(pending.getIntentSender());
   }
  }catch(Exception ex){
   installRequested=false;
   stage(a,"INSTALL_FAILED");
   MAIN.post(()->{if(activeUi!=null)activeUi.error("Installation failed: "+ex.getClass().getSimpleName(),()->retry(a));});
   show(a,"Installation failed: "+ex.getMessage());
  }});
 }
 public static void retry(Activity a){
  int pending=pref(a).getInt("pending",0);String file=pref(a).getString("file","");
  File folder=a.getExternalFilesDir("updates"),apk=folder==null?null:new File(folder,file);
  if(pending>code(a)&&!file.isEmpty()&&apk!=null&&apk.isFile()){
    IO.execute(()->{try{verifySignedApk(a,apk,pending);MAIN.post(()->{installRequested=true;install(a,apk);});}
     catch(Exception ex){show(a,"Cached update verification failed");check(a,true);}});
  }else check(a,true);
 }
 public static void result(Activity a,Intent i){
  if(i==null||!"com.postlain.kl7gpusystem.UPDATE_RESULT".equals(i.getAction()))return;
  int status=i.getIntExtra(PackageInstaller.EXTRA_STATUS,PackageInstaller.STATUS_FAILURE);
  if(status==PackageInstaller.STATUS_PENDING_USER_ACTION){
   stage(a,"ANDROID_CONSENT_REQUIRED");
   Intent consent=i.getParcelableExtra(Intent.EXTRA_INTENT,Intent.class);
   if(consent!=null){consent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);a.startActivity(consent);}
  }else if(status!=PackageInstaller.STATUS_SUCCESS){
   stage(a,"INSTALL_FAILED");
   installRequested=false;
   if(activeUi!=null)activeUi.error("Android installation did not complete.",()->retry(a));
   show(a,"Installation incomplete. APK kept for retry.");
  }else {
   manualRequested=false;
   stage(a,"INSTALL_CONFIRMED");
   PostlainUpdateRecovery.installerReportedSuccess(a);
  }
 }
}

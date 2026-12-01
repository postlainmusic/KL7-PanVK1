package com.postlain.kl7gpusystem;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

/**
 * Restores the installed application's state after Android replaces the APK.
 * A package replacement receiver is allowed to run, but Android 10+ background
 * activity launch restrictions prevent promising a forced foreground relaunch.
 */
public final class PostlainUpdateRecovery extends BroadcastReceiver {
 private static final String TAG="POSTLAIN_RESTART";
 private static final String PREF="postlain_ota";
 private static final String CHANNEL="postlain-update-complete";
 private static final int NOTIFICATION=7316;
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 private static int installedCode(Context c){
  try{return (int)c.getPackageManager().getPackageInfo(c.getPackageName(),0).getLongVersionCode();}
  catch(Exception e){return -1;}
 }
 public static void prepare(Context context,int current,int target){
  if(target<=current)return;
  prefs(context).edit().putInt("restart_expected_code",target)
   .putInt("restart_from_code",current).putLong("restart_install_started",System.currentTimeMillis())
   .putString("restart_state","INSTALL_SENT").commit();
  Log.i(TAG,"stage=INSTALL_SENT from="+current+" target="+target);
 }
 public static void installerReportedSuccess(Context context){
  prefs(context).edit().putString("restart_state","INSTALLER_SUCCESS").apply();
 }
 @Override public void onReceive(Context context,Intent intent){
  if(intent==null||!Intent.ACTION_MY_PACKAGE_REPLACED.equals(intent.getAction()))return;
  int code=installedCode(context);
  if(code<1)return;
  SharedPreferences store=prefs(context);
  int expected=store.getInt("restart_expected_code",0);
  // Only mark OTA recovery when a known pending update was actually installed.
  boolean matching=expected>0 && code>=expected;
  store.edit().putInt("last_replaced_code",code).putLong("last_replaced_at",System.currentTimeMillis())
   .putString("restart_state",matching?"REPLACED_AWAITING_LAUNCH":"PACKAGE_REPLACED")
   .putString("state",matching?"RESTART_PENDING":"UP_TO_DATE").commit();
  Log.i(TAG,"stage=PACKAGE_REPLACED version="+code+" expected="+expected+" ota="+matching);
  if(matching)notifyReady(context,code);
  // Do NOT call startActivity() from this receiver: it is blocked by modern
  // Android background-activity-launch policy even for system broadcasts.
 }
 private static void notifyReady(Context context,int version){
  try{
   NotificationManager manager=context.getSystemService(NotificationManager.class);
   if(manager==null)return;
   if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=PackageManager.PERMISSION_GRANTED)return;
   if(!manager.areNotificationsEnabled())return;
   if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(
    new NotificationChannel(CHANNEL,"POSTLAIN updates",NotificationManager.IMPORTANCE_DEFAULT));
   Intent open=context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
   if(open==null)return;
   open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
   PendingIntent tap=PendingIntent.getActivity(context,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
   Notification.Builder note=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
   note.setSmallIcon(context.getApplicationInfo().icon).setContentTitle("POSTLAIN updated")
    .setContentText("Build "+version+" installed. Open POSTLAIN Console.")
    .setContentIntent(tap).setAutoCancel(true).setCategory(Notification.CATEGORY_STATUS);
   manager.notify(NOTIFICATION,note.build());
  }catch(RuntimeException e){Log.w(TAG,"update notification unavailable",e);}
 }
 /** Called on the new process's actual foreground entry, including HOME-role resume. */
 public static void recoveredInForeground(Activity activity){
  SharedPreferences store=prefs(activity);
  int installed=installedCode(activity);
  int expected=store.getInt("restart_expected_code",0);
  boolean replacing=expected>0 && installed>=expected;
  int seen=store.getInt("last_seen_installed_code",0);
  if(installed<=0)return;
  // Android may replace an APK outside the POSTLAIN OTA flow. Never lose the post-update notice.
  if(!replacing){
   if(seen>0&&installed>seen){
    PostlainUpdateNotice.recordApk(activity,seen,installed,"","APK updated externally or through Android.");
   }
   store.edit().putInt("last_seen_installed_code",installed).apply();
   PostlainUpdateNotice.showPending(activity);
   return;
  }
  if(store.getBoolean("restart_acknowledged",false) && store.getInt("restart_ack_code",0)==installed){
   store.edit().putInt("last_seen_installed_code",installed).apply();
   PostlainUpdateNotice.showPending(activity);
   return;
  }
  PostlainUpdateNotice.recordApk(activity,store.getInt("restart_from_code",0),installed,
   store.getString("pending_version",""),store.getString("pending_changelog",""));
  store.edit().putInt("restart_ack_code",installed).putBoolean("restart_acknowledged",true)
   .putString("restart_state","RELAUNCHED").putString("state","RESTART_CONFIRMED")
   .putInt("last_seen_installed_code",installed)
   .remove("restart_expected_code").remove("restart_from_code").apply();
  NotificationManager manager=activity.getSystemService(NotificationManager.class);
  if(manager!=null)manager.cancel(NOTIFICATION);
  Log.i(TAG,"stage=RELAUNCHED version="+installed);
  PostlainUpdateNotice.showPending(activity);
 }
}

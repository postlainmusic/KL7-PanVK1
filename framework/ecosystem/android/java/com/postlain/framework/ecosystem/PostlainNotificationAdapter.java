package com.postlain.framework.ecosystem;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/** Caller-triggered, consented public SDK notifications, no hidden push. */
public final class PostlainNotificationAdapter {
  private final Context app;
  private final NotificationManager service;
  private static final String CHANNEL="postlain_events";
  public PostlainNotificationAdapter(Context context) {
    if(context==null)throw new IllegalArgumentException();
    app=context.getApplicationContext();
    service=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
  }
  public boolean canPost(){
    return service!=null &&
      (Build.VERSION.SDK_INT<33 ||
       app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
         ==PackageManager.PERMISSION_GRANTED);
  }
  public boolean deliver(int id,String title,String text) {
    if(!canPost()||id<=0||title==null||text==null)return false;
    if(Build.VERSION.SDK_INT>=26){
      NotificationChannel channel=new NotificationChannel(CHANNEL,
        "POSTLAIN events",NotificationManager.IMPORTANCE_DEFAULT);
      service.createNotificationChannel(channel);
    }
    Notification.Builder builder=Build.VERSION.SDK_INT>=26?
      new Notification.Builder(app,CHANNEL):new Notification.Builder(app);
    builder.setSmallIcon(android.R.drawable.ic_dialog_info)
      .setContentTitle(title).setContentText(text).setAutoCancel(true);
    service.notify(id,builder.build());
    return true;
  }
  public void revoke(int id) { if(service!=null)service.cancel(id); }
}

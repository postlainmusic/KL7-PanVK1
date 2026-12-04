package com.postlain.framework.ecosystem;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.content.pm.PackageManager;

/** OS-managed APK handoff only, never silent install or system privileges. */
public final class PostlainConsentedInstaller {
  private PostlainConsentedInstaller() {}
  public static boolean request(Activity host,Uri contentUri,boolean signedVerified) {
    if(host==null||contentUri==null||!signedVerified)return false;
    if(Build.VERSION.SDK_INT>=26 &&
       !host.getPackageManager().canRequestPackageInstalls())return false;
    Intent intent=new Intent(Intent.ACTION_VIEW);
    intent.setDataAndType(contentUri,"application/vnd.android.package-archive");
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    if(intent.resolveActivity(host.getPackageManager())==null)return false;
    host.startActivity(intent);return true;
  }
  public static Intent requestPermissionSettings(Activity host) {
    if(host==null)throw new IllegalArgumentException();
    return new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
      Uri.parse("package:"+host.getPackageName()));
  }
}

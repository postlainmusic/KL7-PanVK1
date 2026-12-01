package com.postlain.platform;
import java.util.Objects;
/** Host descriptor Java ABI. Portable identifier validation belongs to KMP commonMain. */
public final class PlatformIdentity {
 public enum OS { ANDROID,WINDOWS,MACOS,IOS,LINUX,WEB,MOCK }
 private final OS os;private final String deviceClass;
 public PlatformIdentity(OS os,String deviceClass){
  this.os=Objects.requireNonNull(os,"os");
  if(!com.postlain.foundation.PortableFoundation.validId(deviceClass,1,64))
   throw new IllegalArgumentException("deviceClass");
  this.deviceClass=com.postlain.foundation.PortableIdentity.normalizeDeviceClass(deviceClass);
 }
 public OS os(){return os;}
 public String deviceClass(){return deviceClass;}
 public String platformKey(){return com.postlain.foundation.PortableIdentity.platformKey(os.name());}
}

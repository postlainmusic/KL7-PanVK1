package com.postlain.platform;
import java.util.Locale;
import java.util.Objects;
/** Identity describes a host; it does not grant privileges. */
public final class PlatformIdentity {
  public enum OS { ANDROID, WINDOWS, MACOS, IOS, LINUX, WEB, MOCK }
  private final OS os;
  private final String deviceClass;
  public PlatformIdentity(OS os, String deviceClass) {
    this.os=Objects.requireNonNull(os,"os");
    if(deviceClass==null||!deviceClass.matches("[a-z][a-z0-9._-]{0,63}")) throw new IllegalArgumentException("deviceClass");
    this.deviceClass=deviceClass.toLowerCase(Locale.ROOT);
  }
  public OS os(){return os;}
  public String deviceClass(){return deviceClass;}
  public String platformKey(){return os.name().toLowerCase(Locale.ROOT);}
}

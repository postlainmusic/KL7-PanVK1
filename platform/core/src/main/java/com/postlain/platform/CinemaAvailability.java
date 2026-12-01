package com.postlain.platform;
/** Temporary release gate; copy and localization policy lives in Kotlin commonMain. */
public final class CinemaAvailability {
 private CinemaAvailability(){}
 public static final boolean ENABLED=false;
 public static String message(String locale){
  return com.postlain.foundation.PortableAppearance.developmentMessage(locale);
 }
}

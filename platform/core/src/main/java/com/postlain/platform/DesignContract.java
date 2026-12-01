package com.postlain.platform;
/** Stable Java ABI for console navigation, backed by portable Kotlin data. */
public final class DesignContract {
 private DesignContract(){}
 public static final String REVISION="1.1.0";
 public static String[] sections(){
  return com.postlain.foundation.PortableAppearance.navigationSections().toArray(new String[0]);
 }
}

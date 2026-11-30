package com.postlain.platform;
/** Version of the semantic contracts; independent of Android versionCode and Cloudflare deployments. */
public final class PlatformVersion {
  private PlatformVersion(){}
  public static final int CONTRACT_SCHEMA=1;
  public static final String GENERATION="GEN01";
  public static void requireCompatible(int schema){
    if(schema!=CONTRACT_SCHEMA)throw new IllegalArgumentException("Unsupported platform schema");
  }
}

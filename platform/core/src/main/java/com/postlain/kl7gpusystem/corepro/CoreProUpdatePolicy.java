package com.postlain.kl7gpusystem.corepro;
/** Decision contract only. Existing verified PackageInstaller path is unchanged. */
public final class CoreProUpdatePolicy {
 public enum Decision { PROCEED,DEFER_ACTIVE_MEDIA,DEFER_PRESSURE,DEFER_NETWORK,DEFER_BACKGROUND }
 private CoreProUpdatePolicy(){}
 public static Decision evaluate(boolean foreground,boolean playing,boolean gaming,
             boolean largeAsset,CoreProResourcePolicy.Budget budget,boolean validated){
  return Decision.valueOf(com.postlain.foundation.PortableUpdatePolicy.evaluate(
      foreground,playing,gaming,largeAsset,
      budget.pressure==CoreProResourcePolicy.Pressure.CRITICAL,
      budget.autoAssetDownloadAllowed,validated).name());
 }
}

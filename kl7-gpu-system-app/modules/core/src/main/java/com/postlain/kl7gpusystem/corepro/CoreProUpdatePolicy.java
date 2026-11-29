package com.postlain.kl7gpusystem.corepro;
/** Decision contract only. Existing verified PackageInstaller path is unchanged. */
public final class CoreProUpdatePolicy {
 public enum Decision { PROCEED,DEFER_ACTIVE_MEDIA,DEFER_PRESSURE,DEFER_NETWORK,DEFER_BACKGROUND }
 private CoreProUpdatePolicy(){}
 public static Decision evaluate(boolean foreground,boolean playing,boolean gaming,
             boolean largeAsset,CoreProResourcePolicy.Budget budget,boolean validated){
  if(!foreground)return Decision.DEFER_BACKGROUND;
  if(playing||gaming)return Decision.DEFER_ACTIVE_MEDIA;
  if(budget.pressure==CoreProResourcePolicy.Pressure.CRITICAL)return Decision.DEFER_PRESSURE;
  if(largeAsset&&(!validated||!budget.autoAssetDownloadAllowed))return Decision.DEFER_NETWORK;
  return Decision.PROCEED;
 }
}

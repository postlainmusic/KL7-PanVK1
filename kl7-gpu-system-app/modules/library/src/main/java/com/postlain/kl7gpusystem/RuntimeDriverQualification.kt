package com.postlain.kl7gpusystem
import java.util.EnumSet

/** Fail-closed PanVK qualification: all required gates and signed evidence. */
internal object RuntimeDriverQualification {
 enum class Gate { LOAD, DEVICE, PRESENT, TEXTURES, SHADERS, SCENE, GAMEPLAY, ENDURANCE }
 enum class Driver { STOCK_ANDROID_VULKAN, PANVK_KL7 }
 const val KL7_GPU_ID="0x90930010"

 class Evidence(
  @JvmField val gpuId:String?,@JvmField val gameBuild:String?,
  @JvmField val driverBuild:String?,@JvmField val sha256:String?,
  @JvmField val signatureVerified:Boolean,@JvmField val expiresAtMillis:Long,
  passed:Set<Gate>?
 ) {
  @JvmField val passed:EnumSet<Gate> = if(passed.isNullOrEmpty())EnumSet.noneOf(Gate::class.java) else EnumSet.copyOf(passed)
  fun qualifies(gpu:String?,build:String?,now:Long):Boolean =
   com.postlain.foundation.PortableDriverQualification.qualifies(
    gpu,gpuId,gameBuild,build,driverBuild,sha256,signatureVerified,expiresAtMillis,now,
    passed.mapTo(mutableSetOf()){it.name})
 }
 @JvmStatic fun select(gpuId:String?,gameBuild:String?,panvk:Evidence?,now:Long):Driver =
   if(panvk?.qualifies(gpuId,gameBuild,now)==true)Driver.PANVK_KL7 else Driver.STOCK_ANDROID_VULKAN
 @JvmStatic fun releaseStatus(gpuId:String?,build:String?,evidence:Evidence?,now:Long):String =
   if(evidence==null)"PANVK_UNQUALIFIED_NO_DEVICE_EVIDENCE"
   else if(!evidence.qualifies(gpuId,build,now))"PANVK_UNQUALIFIED_OR_STALE"
   else "PANVK_QUALIFIED_FOR_EXACT_GAME_AND_GPU"
}

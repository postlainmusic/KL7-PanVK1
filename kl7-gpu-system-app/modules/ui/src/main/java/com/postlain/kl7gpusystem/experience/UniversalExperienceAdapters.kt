package com.postlain.kl7gpusystem.experience
import com.postlain.kl7gpusystem.lingua.LinguaRuntime
import com.postlain.kl7gpusystem.prism.PrismRuntime
import com.postlain.platform.PlatformPorts

object UniversalExperienceAdapters {
 @JvmStatic fun localization(runtime:LinguaRuntime):PlatformPorts.Localization =
   object:PlatformPorts.Localization {
     override fun languageTag():PlatformPorts.Result<String> = PlatformPorts.Result.available(runtime.selected())
     override fun revision():PlatformPorts.Result<Long> = PlatformPorts.Result.available(runtime.revision())
   }
 @JvmStatic fun theme(runtime:PrismRuntime):PlatformPorts.Theme =
   object:PlatformPorts.Theme {
     override fun themeId():PlatformPorts.Result<String> = PlatformPorts.Result.available(runtime.snapshot().id)
     override fun revision():PlatformPorts.Result<Long> = PlatformPorts.Result.available(runtime.revision())
   }
}

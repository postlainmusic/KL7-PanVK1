package com.postlain.kl7gpusystem.corepro

import android.content.Context
import com.postlain.platform.Capability
import com.postlain.platform.PlatformHost
import com.postlain.platform.PlatformIdentity
import java.util.Collections
import java.util.Locale

/**
 * Read-only Android adapter. Probes are supplied by AndroidCoreProBridge.
 * No permission prompts, APK installation, root access or background polling.
 */
class AndroidUniversalPlatformHost(
    context:Context,
    private val source:CoreProCapabilities
):PlatformHost {
    private val app=context.applicationContext
    private val identity=PlatformIdentity(PlatformIdentity.OS.ANDROID,"phone")
    override fun identity():PlatformIdentity=identity
    override fun inspectCapabilities():Map<String,Capability> {
        val out=linkedMapOf<String,Capability>()
        for((key,current) in source.snapshot()) {
            val name="android."+key.name.lowercase(Locale.ROOT)
            val status=when(current.status) {
                CoreProCapabilities.Status.AVAILABLE -> Capability.Status.AVAILABLE
                CoreProCapabilities.Status.REQUIRES_CONSENT -> Capability.Status.REQUIRES_CONSENT
                CoreProCapabilities.Status.RESTRICTED -> Capability.Status.RESTRICTED
                else -> Capability.Status.UNKNOWN
            }
            val origin=if(current.status==CoreProCapabilities.Status.RESTRICTED)
                Capability.Source.POLICY else Capability.Source.OS_API
            val reason=current.reason.takeIf{it.isNotBlank()} ?: "Host capability not yet probed"
            out[name]=Capability(name,status,origin,reason)
        }
        return Collections.unmodifiableMap(out)
    }
    override fun projectModuleCapabilities(probes:Map<String,Capability>):Map<String,Capability> {
        val operations=mapOf(
            "Library.homeRole" to "android.home_role",
            "Gaming.vulkan" to "android.vulkan_advertised",
            "System.notifications" to "android.notification_permission",
            "Continuum.install" to "android.package_install_request"
        )
        val mapped=linkedMapOf<String,Capability>()
        for((name,key) in operations)mapped[name]=probes[key] ?: Capability.unknown(key)
        return Collections.unmodifiableMap(mapped)
    }
}

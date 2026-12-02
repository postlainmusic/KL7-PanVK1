package com.postlain.kl7gpusystem

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

internal object RuntimeSettingsIdentity {
    @JvmStatic fun legacyPrefix(kind:String?):String=
        com.postlain.foundation.PortableGameRuntime.legacyIdentityPrefix(kind)
    @JvmStatic fun key(kind:String,folder:String?):String {
        require(!folder.isNullOrBlank()) { "Missing game identity" }
        val bytes=MessageDigest.getInstance("SHA-256").digest(
            (kind+"\u0000"+folder).toByteArray(StandardCharsets.UTF_8))
        val alphabet="0123456789abcdef"
        val result=StringBuilder(24)
        for(i in 0 until 12){
            result.append(alphabet[(bytes[i].toInt() ushr 4) and 15])
            result.append(alphabet[bytes[i].toInt() and 15])
        }
        return legacyPrefix(kind)+"-"+result
    }
}

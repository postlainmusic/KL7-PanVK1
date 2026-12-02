package com.postlain.kl7gpusystem

import java.util.Locale

internal object GameFolderSignature {
    class Result(@JvmField val title:String,@JvmField val type:String,@JvmField val status:String)
    @JvmStatic fun detect(directFiles:Set<String>,directFolders:Set<String>,
        gameFiles:Set<String>,gameFolders:Set<String>,updateFiles:Set<String>):Result? {
        val value=com.postlain.foundation.PortableGameRuntime.detectFolder(
            directFiles,directFolders,gameFiles,gameFolders,updateFiles) ?: return null
        return Result(value.title,value.type,value.status)
    }
    @JvmStatic fun lower(name:String?):String=name?.lowercase(Locale.ROOT) ?: ""
}

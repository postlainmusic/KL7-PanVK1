package com.postlain.foundation

/**
 * Portable game/runtime facts. Android's SAF picker, filesystem, IPC and
 * SHA-256 services remain in adapter layers.
 */
object PortableGameRuntime {
    private val stages = setOf("CREATED","PREFLIGHT","PREPARED","DISPATCHED","RUNNING","SUSPENDED","STOPPED","FAILED")

    @JvmStatic fun canAdvance(from: String?, to: String?): Boolean {
        if(from !in stages || to !in stages || from == to) return false
        if(to == "FAILED") return from != "STOPPED" && from != "FAILED"
        return when(from) {
            "CREATED" -> to == "PREFLIGHT"
            "PREFLIGHT" -> to == "PREPARED"
            "PREPARED" -> to == "DISPATCHED"
            "DISPATCHED" -> to == "RUNNING" || to == "STOPPED"
            "RUNNING" -> to == "SUSPENDED" || to == "STOPPED"
            "SUSPENDED" -> to == "RUNNING" || to == "STOPPED"
            else -> false
        }
    }

    @JvmStatic fun acceptedGameType(kind: String?): Boolean =
        kind == "GTA_V_NATIVE_DATA" || kind == "GTA_V_WINDOWS_DATA"

    @JvmStatic fun legacyIdentityPrefix(kind: String?): String =
        if(kind == "GTA_V_WINDOWS_DATA") "gtav-windows" else "gtav-native"

    @JvmStatic fun gameMime(kind: String?): String? = when(kind) {
        "GTA_V_NATIVE_DATA" -> "application/vnd.postlain.game.gta-v-native-data"
        "GTA_V_WINDOWS_DATA" -> "application/vnd.postlain.game.gta-v-windows-data"
        else -> null
    }

    @JvmStatic fun supportsTypes(declared: String?, kind: String?): Boolean =
        gameMime(kind) != null && declared != null &&
            declared.split(",").any { it.trim().uppercase() == kind }

    @JvmStatic fun shareableScheme(scheme: String?): Boolean =
        scheme.equals("content", ignoreCase=true)

    data class Signature(val title: String, val type: String, val status: String)

    @JvmStatic fun detectFolder(
        directFiles: Set<String>, directFolders: Set<String>,
        gameFiles: Set<String>, gameFolders: Set<String>, updateFiles: Set<String>
    ): Signature? {
        val common= "common.rpf" in directFiles
        val android= "androida.rpf" in directFiles
        val nestedCommon= "common.rpf" in gameFiles
        val nestedAndroid= "androida.rpf" in gameFiles
        if((common && android) || (nestedCommon && nestedAndroid)) {
            return Signature("Grand Theft Auto V","GTA_V_NATIVE_DATA",
                if("update.rpf" in updateFiles) "DATA DETECTED · ENGINE REQUIRED"
                else "DATA DETECTED · UPDATE NOT FOUND")
        }
        val executable="gta5.exe" in directFiles || "playgtav.exe" in directFiles
        val packages="x64a.rpf" in directFiles || "x64" in directFolders
        if(executable && packages) return Signature(
            "Grand Theft Auto V","GTA_V_WINDOWS_DATA","WINDOWS RUNTIME REQUIRED")
        if(common || android || nestedCommon || nestedAndroid) return Signature(
            "Grand Theft Auto V · incomplete","GTA_V_INCOMPLETE","GAME FILES MISSING")
        return null
    }
}

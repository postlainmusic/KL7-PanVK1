package com.postlain.foundation

/**
 * Fail-closed game driver validation. Build artifacts alone do not certify gameplay.
 * Crypto signatures and evidence retrieval remain host responsibilities.
 */
object PortableDriverQualification {
    private const val KL7_ID = "0x90930010"
    private val requiredGates = setOf("LOAD","DEVICE","PRESENT","TEXTURES",
        "SHADERS","SCENE","GAMEPLAY","ENDURANCE")

    @JvmStatic fun qualifies(
        requestedGpu: String?, evidenceGpu: String?, evidenceGame: String?,
        requestedGame: String?, driverBuild: String?, sha256: String?,
        signatureVerified: Boolean, expiresAt: Long, now: Long,
        passedGates: Set<String>
    ): Boolean = signatureVerified && requestedGpu.equals(KL7_ID,ignoreCase=true) &&
        evidenceGpu.equals(KL7_ID,ignoreCase=true) &&
        !evidenceGame.isNullOrBlank() && evidenceGame == requestedGame &&
        !driverBuild.isNullOrBlank() && sha256?.matches(Regex("[a-fA-F0-9]{64}")) == true &&
        expiresAt > now && passedGates.containsAll(requiredGates)
}

object PortableGamePreferences {
    @JvmStatic fun nextChoice(value: Int, allowed: IntArray): Int {
        require(allowed.isNotEmpty()) { "Empty game preference values" }
        val current=allowed.indexOf(value).let { if(it<0) 0 else it }
        return allowed[(current+1) % allowed.size]
    }
    @JvmStatic fun nextResolution(current: Int): Int = (current+1).mod(4)
    @JvmStatic fun nextMode(current: String?): String {
        val modes=listOf("ADAPTIVE","PERFORMANCE","QUALITY","CUSTOM")
        val previous=modes.indexOf(current).let { if(it<0) 0 else it }
        return modes[(previous+1)%modes.size]
    }
}

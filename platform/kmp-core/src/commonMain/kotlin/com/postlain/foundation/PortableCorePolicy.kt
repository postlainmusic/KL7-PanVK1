package com.postlain.foundation

/**
 * Pure portable Core rules. No Android, Java, filesystem, network or dynamic code loading.
 * This compiled code is delivered via the Android APK, NOT OTA data packages.
 */
enum class ActivationDecision {
    HOT_RELOAD,
    DEFER_ACTIVE_SESSION,
    REQUIRE_APK,
    REJECT_UNVERIFIED,
}

object PortableCorePolicy {
    const val CONTRACT_SCHEMA: Int = 1

    @JvmStatic
    fun requireExperienceCompatibility(schema: Int, minimumEngineApi: Int, hostEngineApi: Int) {
        require(schema == CONTRACT_SCHEMA) { "Unsupported Experience schema" }
        require(minimumEngineApi >= 1 && hostEngineApi >= minimumEngineApi) {
            "Incompatible Experience engine"
        }
    }

    @JvmStatic
    fun activationDecision(verified: Boolean, dataOnly: Boolean, busy: Boolean): ActivationDecision {
        if (!verified) return ActivationDecision.REJECT_UNVERIFIED
        if (!dataOnly) return ActivationDecision.REQUIRE_APK
        if (busy) return ActivationDecision.DEFER_ACTIVE_SESSION
        return ActivationDecision.HOT_RELOAD
    }

    @JvmStatic
    fun compatibleContract(
        providerMajor: Int, providerMinor: Int, consumerMajor: Int, consumerMinor: Int
    ): Boolean = providerMajor >= 1 && consumerMajor >= 1 &&
        providerMajor == consumerMajor && providerMinor >= consumerMinor &&
        providerMinor >= 0 && consumerMinor >= 0
}

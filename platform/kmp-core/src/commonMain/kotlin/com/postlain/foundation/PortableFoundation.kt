package com.postlain.foundation

/** Pure commonMain rules shared by the current Android runtime and future hosts. */
object PortableFoundation {
    const val CONTRACT_SCHEMA = 1
    const val CONTRACT_MAJOR = 1
    const val CONTRACT_MINOR = 0
    const val CLOUD_MIN_VERSION = 1
    const val CLOUD_MAX_VERSION = 1
    const val MAX_STATE_BYTES = 512 * 1024

    @JvmStatic fun requirePlatformSchema(schema: Int) {
        require(schema == CONTRACT_SCHEMA) { "Unsupported platform schema" }
    }

    @JvmStatic fun validId(id: String?, minLength: Int = 1, maxLength: Int = 64): Boolean =
        id != null && id.length in minLength..maxLength && id.firstOrNull() in 'a'..'z' &&
            id.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '_' || it == '-' }

    @JvmStatic fun supportsContract(major: Int, minor: Int, features: Set<String>,
                                    requestedMajor: Int, requestedMinor: Int,
                                    requiredFeatures: Set<String>): Boolean =
        major == requestedMajor && major > 0 && minor >= requestedMinor &&
            requiredFeatures.all { it in features }

    @JvmStatic fun validCapability(id: String?, status: String, source: String,
                                   reason: String?): Boolean =
        validId(id, 2, 96) && !reason.isNullOrBlank() && reason.length <= 512 &&
            !(status == "AVAILABLE" && source == "POLICY")

    @JvmStatic fun requireStateBounds(namespace: String?, version: Int, count: Int) {
        require(validId(namespace) && version > 0 && count in 0..MAX_STATE_BYTES) {
            "Invalid state envelope"
        }
    }

    @JvmStatic fun requireDigestHex(expected: String?) {
        require(expected != null && expected.length == 64 &&
            expected.all { it in '0'..'9' || it in 'a'..'f' }) { "Invalid payload digest" }
    }
}

enum class CloudNegotiation { COMPATIBLE, CLIENT_UPGRADE_REQUIRED, SERVER_UPGRADE_REQUIRED, INVALID }

object PortableCloudPolicy {
    @JvmStatic fun negotiate(remoteMin: Int, remoteMax: Int): CloudNegotiation = when {
        remoteMin < 1 || remoteMax < remoteMin -> CloudNegotiation.INVALID
        remoteMin > PortableFoundation.CLOUD_MAX_VERSION -> CloudNegotiation.CLIENT_UPGRADE_REQUIRED
        remoteMax < PortableFoundation.CLOUD_MIN_VERSION -> CloudNegotiation.SERVER_UPGRADE_REQUIRED
        else -> CloudNegotiation.COMPATIBLE
    }

    @JvmStatic fun requireSignedData(dataOnly: Boolean, cryptoVerified: Boolean) {
        if (!dataOnly || !cryptoVerified) throw IllegalStateException("Not verified declarative data")
    }

    @JvmStatic fun requiresInstaller(dataOnly: Boolean): Boolean = !dataOnly

    /** Host parses the URI; portable policy enforces trust invariants. */
    @JvmStatic fun trustedOrigin(scheme: String?, hostname: String?, userInfoPresent: Boolean,
        fragmentPresent: Boolean, allowedHosts: Set<String>): Boolean =
        scheme?.equals("https", ignoreCase = true) == true && hostname != null &&
            !userInfoPresent && !fragmentPresent && hostname.lowercase() in allowedHosts
}

enum class UpdateDisposition { PROCEED, DEFER_ACTIVE_MEDIA, DEFER_PRESSURE, DEFER_NETWORK, DEFER_BACKGROUND }

object PortableUpdatePolicy {
    @JvmStatic fun evaluate(foreground: Boolean, playing: Boolean, gaming: Boolean,
                            largeAsset: Boolean, criticalPressure: Boolean,
                            autoDownloadAllowed: Boolean, validated: Boolean): UpdateDisposition = when {
        !foreground -> UpdateDisposition.DEFER_BACKGROUND
        playing || gaming -> UpdateDisposition.DEFER_ACTIVE_MEDIA
        criticalPressure -> UpdateDisposition.DEFER_PRESSURE
        largeAsset && (!validated || !autoDownloadAllowed) -> UpdateDisposition.DEFER_NETWORK
        else -> UpdateDisposition.PROCEED
    }
}

/** Consent is always explicit and revocation clears published state. */
class PortablePresenceState {
    private var current = "OFF"
    private var consent = false
    fun configure(next: String, explicitConsent: Boolean, signedIn: Boolean): Boolean {
        require(next == "OFF" || next == "FRIENDS" || next == "PUBLIC") { "visibility" }
        if (next != "OFF" && (!explicitConsent || !signedIn)) return false
        current = next
        consent = next != "OFF" && explicitConsent
        return true
    }
    fun visibility(): String = current
    fun publishAllowed(signedIn: Boolean): Boolean =
        signedIn && consent && current != "OFF"
    fun revoke() { current = "OFF"; consent = false }
}

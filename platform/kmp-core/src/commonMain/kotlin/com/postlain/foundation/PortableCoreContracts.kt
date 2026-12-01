package com.postlain.foundation

/** Contract and payload decisions are portable. The Java ABI owns its data models. */
object PortableCoreContracts {
    @JvmStatic fun validFoundation(major: Int, minor: Int, features: Set<String?>?): Boolean =
        major >= 1 && minor >= 0 && features != null && features.size <= 128 &&
            features.all { PortableFoundation.validId(it, 1, 64) }

    @JvmStatic fun validUnavailable(status: String?, reason: String?): Boolean =
        status != null && status != "AVAILABLE" && !reason.isNullOrBlank()

    @JvmStatic fun samePayload(
        leftNamespace: String, leftVersion: Int, left: ByteArray,
        rightNamespace: String, rightVersion: Int, right: ByteArray
    ): Boolean = leftNamespace == rightNamespace && leftVersion == rightVersion &&
        left.contentEquals(right)
}

/** Owner of language selection and revision. Platform adapters notify listeners. */
class PortableLocaleSession(initial: String) {
    private var language = initial
    private var generation = 0L
    fun selected(): String = language
    fun revision(): Long = generation
    fun select(next: String): Boolean {
        if (next == language) return false
        language = next
        generation++
        return true
    }
    fun notifyChanged(): Long {
        generation++
        return generation
    }
}

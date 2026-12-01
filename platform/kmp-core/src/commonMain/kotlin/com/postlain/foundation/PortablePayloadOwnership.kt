package com.postlain.foundation

/** File/network bytes are supplied by host adapters; only policy is portable. */
object PortablePayloadPolicy {
    const val CATALOG_LIMIT = 256 * 1024
    @JvmStatic fun maximumValid(maximum: Long): Boolean = maximum > 0L
    @JvmStatic fun withinBounds(size: Long, maximum: Long): Boolean =
        size > 0L && maximumValid(maximum) && size <= maximum
    @JvmStatic fun catalogChunkAllowed(used: Int, added: Int): Boolean =
        used >= 0 && added >= 0 && used <= CATALOG_LIMIT && added <= CATALOG_LIMIT - used
    @JvmStatic fun validLinguaEnvelope(
        locale: String?, version: Int, catalogBytes: Int,
        checksum: String?, signature: String?, publicKey: String?
    ): Boolean = locale != null && version >= 1 && catalogBytes in 2..CATALOG_LIMIT &&
        checksum != null && checksum.length == 64 &&
        checksum.all { it in '0'..'9' || it in 'a'..'f' } &&
        signature != null && publicKey != null
    @JvmStatic fun linguaSigningMessage(locale: String, version: Int, checksum: String): String =
        "postlain.lingua.v1\n$locale\n$version\n$checksum\n"
    @JvmStatic fun lowerHex(bytes: ByteArray): String {
        val digits = "0123456789abcdef"
        return buildString(bytes.size * 2) {
            bytes.forEach { value ->
                val unsigned = value.toInt() and 255
                append(digits[unsigned ushr 4])
                append(digits[unsigned and 15])
            }
        }
    }
}

object PortableCapabilityPolicy {
    @JvmStatic fun validBinding(key: String?, capabilityId: String?): Boolean =
        key != null && key == capabilityId
}

/** Listener code remains in a host adapter; failure accounting belongs to commonMain. */
class PortableFailureCounter {
    private var count = 0L
    fun record() { count++ }
    fun value(): Long = count
}

package com.postlain.foundation

/** Shared format for persisted UI preferences. BCP47 canonicalization stays at the host port. */
object PortablePreferenceCodec {
    @JvmStatic fun decode(stored: String?, schema: Int): Pair<String, String>? {
        if (stored == null || stored.length > 200) return null
        val fields = stored.split("\n")
        if (fields.size != 3 || fields[0] != schema.toString()) return null
        return fields[1] to fields[2]
    }
    @JvmStatic fun encode(schema: Int, language: String, themeId: String): String =
        "$schema\n$language\n$themeId"
}

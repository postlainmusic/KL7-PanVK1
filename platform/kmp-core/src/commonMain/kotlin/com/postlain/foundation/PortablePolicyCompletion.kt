package com.postlain.foundation

/** Portable preference recovery ordering; JVM/Android adapter validates BCP47 with Locale. */
object PortablePreferenceRecovery {
    @JvmStatic fun candidates(
        decodedLanguage: String?, decodedTheme: String?,
        legacyLanguage: String?, defaultTheme: String, defaultLanguage: String
    ): List<Pair<String?,String?>> {
        val result = mutableListOf<Pair<String?,String?>>()
        if (decodedLanguage != null && decodedTheme != null)
            result.add(decodedLanguage to decodedTheme)
        result.add(legacyLanguage to defaultTheme)
        result.add(defaultLanguage to defaultTheme)
        return result
    }
}

/** Stable semantic input actions; adapters translate OS-specific key codes. */
object PortableInputSemantics {
    private val sources = setOf("CONTROLLER","KEYBOARD","TOUCH","REMOTE")
    private val actions = setOf("CONFIRM","BACK","UP","DOWN","LEFT","RIGHT",
        "NEXT_SECTION","PREVIOUS_SECTION","PLAY_PAUSE","OPEN_CONTROL_CENTER")
    @JvmStatic fun validCommand(source: String?, action: String?): Boolean =
        source in sources && action in actions
}

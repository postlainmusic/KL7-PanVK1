package com.postlain.foundation

/** Strict bounded-object JSON parser for signed local language catalogs. I/O is a host concern. */
object PortableCatalogParser {
    @JvmStatic fun parse(json: String): Map<String, String> = Cursor(json).parse()

    private class Cursor(private val json: String) {
        private var offset = 0
        private fun whitespace() {
            while (offset < json.length && json[offset] in " \t\r\n") offset++
        }
        private fun take(token: Char): Boolean {
            whitespace()
            if (offset >= json.length || json[offset] != token) return false
            offset++
            return true
        }
        private fun requireToken(token: Char) {
            require(take(token)) { "Invalid catalog at character $offset" }
        }
        private fun string(): String {
            whitespace()
            require(offset < json.length && json[offset] == '"') { "Invalid catalog string at character $offset" }
            offset++
            val value = StringBuilder()
            while (offset < json.length) {
                val ch = json[offset++]
                when (ch) {
                    '"' -> return value.toString()
                    '\\' -> {
                        require(offset < json.length) { "Truncated escape" }
                        when (val escaped = json[offset++]) {
                            '"' -> value.append('"')
                            '\\' -> value.append('\\')
                            '/' -> value.append('/')
                            'b' -> value.append('\b')
                            'f' -> value.append('\u000c')
                            'n' -> value.append('\n')
                            'r' -> value.append('\r')
                            't' -> value.append('\t')
                            'u' -> {
                                require(offset + 4 <= json.length) { "Truncated unicode escape" }
                                val hex = json.substring(offset, offset + 4)
                                val code = hex.toIntOrNull(16)
                                require(code != null && hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
                                    "Invalid unicode escape"
                                }
                                value.append(code.toChar())
                                offset += 4
                            }
                            else -> throw IllegalArgumentException("Invalid string escape $escaped")
                        }
                    }
                    else -> {
                        require(ch.code >= 0x20) { "Control character in catalog string" }
                        value.append(ch)
                    }
                }
            }
            throw IllegalArgumentException("Unterminated catalog string")
        }
        fun parse(): Map<String, String> {
            val messages = linkedMapOf<String, String>()
            requireToken('{')
            if (!take('}')) {
                do {
                    val key = string()
                    requireToken(':')
                    val value = string()
                    require(!messages.containsKey(key)) { "Duplicate catalog key" }
                    messages[key] = value
                } while (take(','))
                requireToken('}')
            }
            whitespace()
            require(offset == json.length) { "Unexpected content after catalog" }
            return messages.toMap()
        }
    }
}

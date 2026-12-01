package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PortableCatalogParserTest {
    @Test fun supportsUnicodeAndEscapes() {
        assertEquals(mapOf("nav.home" to "TRANG CHỦ","emoji" to "🎬","line" to "a\nb"),
            PortableCatalogParser.parse("""{"nav.home":"TRANG CHỦ","emoji":"🎬","line":"a\nb"}"""))
        assertEquals(mapOf("letter" to "A"),PortableCatalogParser.parse("""{"letter":"\u0041"}"""))
        assertEquals(emptyMap(),PortableCatalogParser.parse("{}"))
    }
    @Test fun failClosedOnInvalidCatalogs() {
        for (bad in listOf("""{"a":"1","a":"2"}""", """{"a":12}""", """{"a":"\q"}""",
            """{"a":"one",}""", """{"a":"ok"} trailing""", """["array"]""")) {
            assertFailsWith<IllegalArgumentException>(bad) { PortableCatalogParser.parse(bad) }
        }
    }
}

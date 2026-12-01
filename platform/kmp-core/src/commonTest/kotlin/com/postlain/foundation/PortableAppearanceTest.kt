package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableAppearanceTest {
 @Test fun themesAndNavigation() {
  assertTrue(PortableAppearance.themeIdValid("postlain.default"))
  assertFalse(PortableAppearance.themeIdValid("Wrong Name"))
  assertEquals(listOf("HOME","CINEMA","LIBRARY","SYSTEM"),PortableAppearance.navigationSections())
  assertEquals("Tính năng đang phát triển, vui lòng quay lại sau.",PortableAppearance.developmentMessage("vi-VN"))
  assertEquals(0x778899,PortableAppearance.resolveLegacyColor(0xff03060c.toInt(),0x778899,1,2,3))
 }
 @Test fun localeSafety() {
  assertTrue(PortableLanguagePolicy.validLocaleTag("en-US"))
  assertFalse(PortableLanguagePolicy.validLocaleTag("../not-a-language"))
  assertTrue(PortableLanguagePolicy.isRtl("Arab","ar"))
  assertFalse(PortableLanguagePolicy.isRtl("Latn","ar"))
  assertTrue(PortableLanguagePolicy.validCatalogEntry("system.title","Settings"))
  assertFalse(PortableLanguagePolicy.validCatalogEntry("system.title","\u202eRTL override"))
 }
}

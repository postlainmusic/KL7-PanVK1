package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class PortableCoreProTest {
 @Test fun budgets() {
  val low=PortableResourcePolicy.evaluate("GAMING",true,4,true,6,true,false)
  assertEquals("CRITICAL",low.pressure)
  assertFalse(low.optionalAnimationAllowed)
  assertFalse(low.backgroundSyncAllowed)
  val normal=PortableResourcePolicy.evaluate("ESSENTIAL",false,-1,false,90,true,false)
  assertEquals(2,normal.maximumOwnedIoJobs)
  assertTrue(normal.autoAssetDownloadAllowed)
 }
 @Test fun framesAndMedia() {
  val timeline=PortableFrameTimeline()
  timeline.record(1_000_000)
  assertEquals(1,timeline.snapshot().samples)
  assertEquals(1.0,timeline.snapshot().averageMilliseconds)
  val media=PortableMediaState()
  media.begin("CINEMA")
  assertTrue(media.active())
  media.pause()
  assertFalse(media.active())
  media.stop()
  assertEquals("NONE",media.channel())
 }
 @Test fun navigationAndState() {
  assertEquals("LIBRARY",PortableNavigationReducer.reduce("HOME","NEXT_SECTION",true))
  assertEquals("HOME",PortableNavigationReducer.reduce("SYSTEM","BACK",true))
  assertEquals("PHONE" to "CINEMA",PortableSessionPolicy.enter("CINEMA","CINEMA","PHONE"))
  assertEquals("HOME" to "HOME",PortableSessionPolicy.restore(999,"SYSTEM","SYSTEM"))
  assertTrue(PortableHandoffPolicy.mayAccept(1,10L,60L,20L,true,true))
  assertFalse(PortableHandoffPolicy.mayAccept(1,10L,60L,20L,false,true))
 }
 @Test fun realtimeFailClosed() {
  val realtime=PortableRealtimeState()
  assertFalse(realtime.begin(false,true,true))
  assertTrue(realtime.begin(true,true,true))
  realtime.failed(100L)
  assertFalse(realtime.retry(900L,true,true,true))
  assertTrue(realtime.retry(Long.MAX_VALUE,true,true,true))
  realtime.connected()
  assertEquals("ONLINE",realtime.state())
  realtime.disable()
  assertEquals("DISABLED",realtime.state())
 }
}

package com.postlain.foundation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableRuntimeStateTest {
 @Test fun eventsAreBounded() {
  val history=PortableEventHistory(2)
  history.publish("STARTED","")
  history.publish("FOREGROUND","ok")
  history.publish("BACKGROUND","away")
  assertEquals(listOf("FOREGROUND","BACKGROUND"),history.snapshot().map { it.type })
 }
 @Test fun revisionsAndSafety() {
  val state=PortableRevisionedSnapshot("default")
  state.replace("custom")
  assertEquals(1L,state.revision())
  assertEquals("custom",state.snapshot())
  assertTrue(PortableStateRules.rejectRollback(3,2))
  assertFalse(PortableStateRules.rejectRollback(3,4))
  assertFalse(PortableStateRules.validMigrationStep(Int.MAX_VALUE,Int.MIN_VALUE))
 }
 @Test fun lifecycle() {
  val runtime=PortableRuntimeLifecycle()
  assertTrue(runtime.canStart())
  runtime.start()
  assertTrue(runtime.canForeground())
  runtime.foreground()
  assertTrue(runtime.canBackground())
  runtime.background()
  runtime.stop()
  assertTrue(runtime.stopped())
 }
}

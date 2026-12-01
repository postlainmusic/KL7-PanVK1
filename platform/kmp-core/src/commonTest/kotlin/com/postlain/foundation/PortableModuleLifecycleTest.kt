package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PortableModuleLifecycleTest {
 private class Port(private val name: String, private val records: MutableList<String>) : PortableModulePort {
  override fun onStart(){ records += name + ":start" }
  override fun onForeground(){ records += name + ":foreground" }
  override fun onBackground(){ records += name + ":background" }
  override fun onStop(){ records += name + ":stop" }
 }
 @Test fun topologicalStartAndReverseStop() {
  val records=mutableListOf<String>()
  val events=mutableListOf<String>()
  val graph=PortableModuleGraph { id, phase -> events += "$id:$phase" }
  graph.register("parent",Port("parent",records),emptySet())
  graph.register("child",Port("child",records),setOf("parent"))
  graph.start()
  graph.foreground()
  graph.background()
  graph.stop()
  assertEquals(listOf("parent:start","child:start"),records.take(2))
  assertEquals(listOf("child:stop","parent:stop"),records.takeLast(2))
  assertTrue(events.isEmpty())
 }
 @Test fun rejectCycleWithoutPartialStart() {
  val records=mutableListOf<String>()
  val graph=PortableModuleGraph { _,_ -> }
  graph.register("parent",Port("parent",records),setOf("child"))
  graph.register("child",Port("child",records),setOf("parent"))
  assertFailsWith<IllegalArgumentException> { graph.start() }
  assertTrue(records.isEmpty())
 }
 @Test fun supervisorQuarantinesFailedService() {
  val events=mutableListOf<String>()
  val supervisor=PortableServiceSupervisor { events += it }
  supervisor.register("broken", object:PortableServicePort {
   override fun onStart(){throw IllegalStateException("failed")}
   override fun onForeground(){}
   override fun onBackground(){}
   override fun onStop(){}
  })
  supervisor.start()
  assertEquals("FAILED:start",supervisor.health()["broken"])
  assertTrue("SERVICE_FAILED" in events)
  supervisor.stop()
  assertEquals("STOPPED",supervisor.state())
 }
}

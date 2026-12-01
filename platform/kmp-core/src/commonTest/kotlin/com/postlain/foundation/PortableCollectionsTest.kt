package com.postlain.foundation

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PortableCollectionsTest {
 @Test fun lruAndBounds() {
  val cache=PortableContentCache<String>(2)
  cache.put("a","A");cache.put("b","B")
  assertEquals("A",cache.get("a"))
  cache.put("c","C")
  assertEquals(listOf("A","C"),cache.snapshot())
 }
 private class Item(private val key:String, created:Long):PortableDueItem {
  private val retry=PortableRetryState(created)
  override fun id():String=key
  override fun nextAttemptAt():Long=retry.nextAttemptAt()
  override fun failed(now:Long){retry.failed(now)}
 }
 @Test fun outboxNeverDropsQueuedTasks() {
  val outbox=PortableOutbox<Item>(1)
  val a=Item("a",1)
  assertTrue(outbox.offer(a))
  assertTrue(outbox.offer(a))
  assertFalse(outbox.offer(Item("b",1)))
  assertEquals("a",outbox.nextDue(1)?.id())
  outbox.failure("a",1)
  assertEquals(null,outbox.nextDue(100))
  assertTrue(outbox.acknowledge("a"))
 }
 @Test fun ringKeepsLatest() {
  val r=PortableRingBuffer<String>(2)
  r.add("a");r.add("b");r.add("c")
  assertEquals(listOf("b","c"),r.snapshot())
 }
}

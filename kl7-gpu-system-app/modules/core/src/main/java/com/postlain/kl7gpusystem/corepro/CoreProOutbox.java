package com.postlain.kl7gpusystem.corepro;
import java.util.LinkedHashMap;
import java.util.Map;
/**
 * Local volatile, bounded and idempotent control-event queue.
 * No network client, user messages, secrets or durable delivery claims.
 */
public final class CoreProOutbox {
 public enum Kind { SESSION_HINT,DEVICE_HANDOFF_HINT,NOTIFICATION_ACK }
 public static final class Event {
  public final String id;public final Kind kind;public final long createdAt;
  private int retries;private long nextAttemptAt;
  public Event(String id,Kind kind,long createdAt){
   if(id==null||!id.matches("[A-Za-z0-9._:-]{1,96}")||kind==null||createdAt<0)
    throw new IllegalArgumentException("Invalid event");
   this.id=id;this.kind=kind;this.createdAt=createdAt;this.nextAttemptAt=createdAt;
  }
  public int retries(){return retries;}
  public long nextAttemptAt(){return nextAttemptAt;}
 }
 private final int limit;
 private final LinkedHashMap<String,Event> items=new LinkedHashMap<>();
 public CoreProOutbox(int limit){if(limit<1||limit>256)throw new IllegalArgumentException("limit");this.limit=limit;}
 public synchronized boolean offer(Event item){
  if(item==null)throw new IllegalArgumentException("event");
  if(items.containsKey(item.id))return true;
  if(items.size()>=limit)return false; // Never silently discard pending entries.
  items.put(item.id,item);return true;
 }
 public synchronized Event nextDue(long now){
  for(Event e:items.values())if(e.nextAttemptAt<=now)return e;
  return null;
 }
 public synchronized boolean acknowledge(String id){return items.remove(id)!=null;}
 public synchronized void failure(String id,long now){
  Event e=items.get(id);if(e==null)return;
  e.retries++;
  if(e.retries>=8){e.nextAttemptAt=Long.MAX_VALUE;return;}
  long delay=Math.min(120_000L,1000L << Math.min(e.retries,7));
  e.nextAttemptAt=now>Long.MAX_VALUE-delay?Long.MAX_VALUE:now+delay;
 }
 public synchronized int size(){return items.size();}
 public synchronized void clear(){items.clear();}
}

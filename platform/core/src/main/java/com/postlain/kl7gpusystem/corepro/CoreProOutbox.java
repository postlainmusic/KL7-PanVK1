package com.postlain.kl7gpusystem.corepro;
/** Bounded Java API for the Kotlin commonMain idempotent outbox and retry policy. */
public final class CoreProOutbox {
 public enum Kind { SESSION_HINT,DEVICE_HANDOFF_HINT,NOTIFICATION_ACK }
 public static final class Event implements com.postlain.foundation.PortableDueItem {
  public final String id;public final Kind kind;public final long createdAt;
  private final com.postlain.foundation.PortableRetryState retry;
  public Event(String id,Kind kind,long createdAt){
   if(!com.postlain.foundation.PortableDomainValidation.validOutboxEvent(id,kind==null?null:kind.name(),createdAt))
    throw new IllegalArgumentException("Invalid event");
   this.id=id;this.kind=kind;this.createdAt=createdAt;
   this.retry=new com.postlain.foundation.PortableRetryState(createdAt);
  }
  @Override public String id(){return id;}
  public int retries(){return retry.retries();}
  @Override public long nextAttemptAt(){return retry.nextAttemptAt();}
  @Override public void failed(long now){retry.failed(now);}
 }
 private final com.postlain.foundation.PortableOutbox<Event> queue;
 public CoreProOutbox(int limit){queue=new com.postlain.foundation.PortableOutbox<>(limit);}
 public synchronized boolean offer(Event item){
  if(item==null)throw new IllegalArgumentException("event");
  return queue.offer(item);
 }
 public synchronized Event nextDue(long now){return queue.nextDue(now);}
 public synchronized boolean acknowledge(String id){return queue.acknowledge(id);}
 public synchronized void failure(String id,long now){queue.failure(id,now);}
 public synchronized int size(){return queue.size();}
 public synchronized void clear(){queue.clear();}
}

package com.postlain.kl7gpusystem.corepro;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
/** Java listener & clock adapter; bounded ring/sequence use Kotlin commonMain. */
public final class CoreProEventBus {
 public enum Kind { STARTED,FOREGROUND,BACKGROUND,STOPPED,CAPABILITIES_REFRESHED,SERVICE_FAILED }
 public interface Listener {void onEvent(Event event);}
 public interface Subscription extends AutoCloseable {@Override void close();}
 public static final class Event {
  public final Kind kind;public final long sequence,timestampMillis;
  private Event(Kind kind,long sequence){
   this.kind=kind;this.sequence=sequence;this.timestampMillis=System.currentTimeMillis();
  }
 }
 private final com.postlain.foundation.PortableRingBuffer<Event> history=
     new com.postlain.foundation.PortableRingBuffer<>(32);
 private final com.postlain.foundation.PortableSequence sequence=
     new com.postlain.foundation.PortableSequence();
 private final ArrayList<Listener> listeners=new ArrayList<>();
 private final com.postlain.foundation.PortableFailureCounter listenerFailures=
     new com.postlain.foundation.PortableFailureCounter();
 public Subscription subscribe(Listener listener){
  Objects.requireNonNull(listener,"listener");
  synchronized(this){listeners.add(listener);}
  return ()->{synchronized(CoreProEventBus.this){listeners.remove(listener);}};
 }
 public void publish(Kind kind){
  Objects.requireNonNull(kind,"kind");
  final Event event;
  final List<Listener> delivery;
  synchronized(this){
   event=new Event(kind,sequence.advance());
   history.add(event);delivery=new ArrayList<>(listeners);
  }
  for(Listener listener:delivery){
   try{listener.onEvent(event);}
   catch(RuntimeException failed){synchronized(this){listenerFailures.record();}}
  }
 }
 public synchronized List<Event> recentEvents(){
  return Collections.unmodifiableList(new ArrayList<>(history.snapshot()));
 }
 public synchronized long listenerFailureCount(){return listenerFailures.value();}
}

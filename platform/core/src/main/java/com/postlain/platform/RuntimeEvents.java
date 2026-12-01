package com.postlain.platform;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
/** Java subscriber adapter; bounded event timeline lives in Kotlin commonMain. */
public final class RuntimeEvents {
 public enum Type { STARTED,FOREGROUND,BACKGROUND,STOPPED,CAPABILITIES_CHANGED,MODULE_FAILED,SESSION_CHANGED }
 public static final class Event {
  private final Type type;private final String detail;
  Event(Type type,String detail){this.type=type;this.detail=detail;}
  public Type type(){return type;}public String detail(){return detail;}
 }
 private final CopyOnWriteArrayList<Consumer<Event>> listeners=new CopyOnWriteArrayList<>();
 private final com.postlain.foundation.PortableEventHistory history;
 public RuntimeEvents(int limit){history=new com.postlain.foundation.PortableEventHistory(limit);}
 public void subscribe(Consumer<Event> listener){listeners.addIfAbsent(Objects.requireNonNull(listener));}
 public void unsubscribe(Consumer<Event> listener){listeners.remove(listener);}
 public void publish(Type type,String detail){
  Event e=new Event(Objects.requireNonNull(type),detail==null?"":detail);
  synchronized(history){history.publish(e.type.name(),e.detail);}
  for(Consumer<Event> listener:listeners){try{listener.accept(e);}catch(RuntimeException ignored){}}
 }
 public List<Event> snapshot(){
  List<Event> result=new ArrayList<>();
  synchronized(history){
   for(com.postlain.foundation.PortableEvent e:history.snapshot())
    result.add(new Event(Type.valueOf(e.getType()),e.getDetail()));
  }
  return Collections.unmodifiableList(result);
 }
}

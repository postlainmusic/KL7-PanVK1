package com.postlain.platform;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
/** Bounded synchronous event history with observer isolation. */
public final class RuntimeEvents {
  public enum Type { STARTED,FOREGROUND,BACKGROUND,STOPPED,CAPABILITIES_CHANGED,MODULE_FAILED,SESSION_CHANGED }
  public static final class Event {
    private final Type type; private final String detail;
    Event(Type type,String detail){this.type=type;this.detail=detail;}
    public Type type(){return type;} public String detail(){return detail;}
  }
  private final CopyOnWriteArrayList<Consumer<Event>> listeners=new CopyOnWriteArrayList<>();
  private final ArrayDeque<Event> history=new ArrayDeque<>();
  private final int limit;
  public RuntimeEvents(int limit){if(limit<1||limit>256)throw new IllegalArgumentException("limit");this.limit=limit;}
  public void subscribe(Consumer<Event> listener){listeners.addIfAbsent(Objects.requireNonNull(listener));}
  public void unsubscribe(Consumer<Event> listener){listeners.remove(listener);}
  public void publish(Type type,String detail){
    Event e=new Event(Objects.requireNonNull(type),detail==null?"":detail);
    synchronized(history){if(history.size()==limit)history.removeFirst();history.addLast(e);}
    for(Consumer<Event> listener:listeners){try{listener.accept(e);}catch(RuntimeException ignored){}}
  }
  public List<Event> snapshot(){synchronized(history){return Collections.unmodifiableList(new ArrayList<>(history));}}
}

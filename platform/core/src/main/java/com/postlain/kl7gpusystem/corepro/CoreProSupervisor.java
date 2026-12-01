package com.postlain.kl7gpusystem.corepro;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/** Stable JVM service API; Kotlin commonMain owns lifecycle and quarantine decisions. */
public final class CoreProSupervisor {
 public enum State { NEW,STARTED,FOREGROUND,BACKGROUND,STOPPED }
 public interface Service {
  default void onStart(){}
  default void onForeground(){}
  default void onBackground(){}
  default void onStop(){}
 }
 private final com.postlain.foundation.PortableServiceSupervisor supervisor;
 public CoreProSupervisor(CoreProEventBus bus){
  Objects.requireNonNull(bus,"bus");
  supervisor=new com.postlain.foundation.PortableServiceSupervisor(
      kind->bus.publish(CoreProEventBus.Kind.valueOf(kind)));
 }
 public synchronized void register(String id,Service service){
  Objects.requireNonNull(service,"service");
  supervisor.register(id,new com.postlain.foundation.PortableServicePort(){
   @Override public void onStart(){service.onStart();}
   @Override public void onForeground(){service.onForeground();}
   @Override public void onBackground(){service.onBackground();}
   @Override public void onStop(){service.onStop();}
  });
 }
 public synchronized void start(){supervisor.start();}
 public synchronized void foreground(){supervisor.foreground();}
 public synchronized void background(){supervisor.background();}
 public synchronized void stop(){supervisor.stop();}
 public synchronized State state(){return State.valueOf(supervisor.state());}
 public synchronized Map<String,String> serviceHealth(){
  return Collections.unmodifiableMap(new LinkedHashMap<>(supervisor.health()));
 }
}

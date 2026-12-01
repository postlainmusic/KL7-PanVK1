package com.postlain.platform;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Java ABI shim for the platform-neutral Kotlin DAG and service lifecycle. */
public final class ModuleRegistry {
 public interface Module {
  default void onStart(){}
  default void onForeground(){}
  default void onBackground(){}
  default void onStop(){}
 }
 public enum Health { REGISTERED,RUNNING,FAILED,SKIPPED,STOPPED }
 private final com.postlain.foundation.PortableModuleGraph graph;
 public ModuleRegistry(RuntimeEvents events){
  Objects.requireNonNull(events);
  graph=new com.postlain.foundation.PortableModuleGraph(
     (id,phase)->events.publish(RuntimeEvents.Type.MODULE_FAILED,id+":"+phase));
 }
 public synchronized void register(String id,Module module,Set<String> dependencies){
  Objects.requireNonNull(module);Objects.requireNonNull(dependencies);
  graph.register(id,new com.postlain.foundation.PortableModulePort(){
   @Override public void onStart(){module.onStart();}
   @Override public void onForeground(){module.onForeground();}
   @Override public void onBackground(){module.onBackground();}
   @Override public void onStop(){module.onStop();}
  },dependencies);
 }
 public synchronized void start(){graph.start();}
 public synchronized void foreground(){graph.foreground();}
 public synchronized void background(){graph.background();}
 public synchronized void stop(){graph.stop();}
 public synchronized Map<String,Health> health(){
  Map<String,Health> result=new LinkedHashMap<>();
  for(Map.Entry<String,String> entry:graph.health().entrySet())
   result.put(entry.getKey(),Health.valueOf(entry.getValue()));
  return Collections.unmodifiableMap(result);
 }
}

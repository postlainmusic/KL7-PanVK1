package com.postlain.platform;
import java.util.*;
/** Deterministic dependency DAG and isolated lifecycle; no OS privileges or threads. */
public final class ModuleRegistry {
  public interface Module {
    default void onStart(){}
    default void onForeground(){}
    default void onBackground(){}
    default void onStop(){}
  }
  public enum Health { REGISTERED,RUNNING,FAILED,SKIPPED,STOPPED }
  private static final class Slot {
    final String id;final Module module;final Set<String> deps;
    Health health=Health.REGISTERED;
    boolean entered;
    boolean stopped;
    Slot(String id,Module module,Set<String> deps){this.id=id;this.module=module;this.deps=deps;}
  }
  private final Map<String,Slot> modules=new LinkedHashMap<>();
  private final RuntimeEvents events;
  private List<Slot> order=Collections.emptyList();
  private boolean started;
  public ModuleRegistry(RuntimeEvents events){this.events=Objects.requireNonNull(events);}
  public synchronized void register(String id,Module module,Set<String> dependencies){
    if(started)throw new IllegalStateException("Frozen");
    if(id==null||!id.matches("[a-z][a-z0-9._-]{0,63}"))throw new IllegalArgumentException("id");
    Objects.requireNonNull(module);Objects.requireNonNull(dependencies);
    if(modules.containsKey(id))throw new IllegalArgumentException("Duplicate module");
    Set<String> copy=new LinkedHashSet<>();
    for(String dep:dependencies){
      if(dep==null||!dep.matches("[a-z][a-z0-9._-]{0,63}"))throw new IllegalArgumentException("Dependency");
      copy.add(dep);
    }
    if(copy.contains(id))throw new IllegalArgumentException("Self dependency");
    modules.put(id,new Slot(id,module,Collections.unmodifiableSet(copy)));
  }
  private void visit(String id,Set<String> visiting,Set<String> done,List<Slot> result){
    if(done.contains(id))return;
    if(!visiting.add(id))throw new IllegalArgumentException("Cycle at "+id);
    Slot slot=modules.get(id);
    if(slot==null)throw new IllegalArgumentException("Missing dependency "+id);
    for(String dep:slot.deps)visit(dep,visiting,done,result);
    visiting.remove(id);done.add(id);result.add(slot);
  }
  public synchronized void start(){
    if(started)return;
    List<Slot> plan=new ArrayList<>();Set<String> done=new LinkedHashSet<>();
    for(String id:modules.keySet())visit(id,new LinkedHashSet<>(),done,plan);
    order=Collections.unmodifiableList(plan);started=true;
    for(Slot slot:order){
      if(!dependenciesRunning(slot)){slot.health=Health.SKIPPED;continue;}
      slot.entered=true;
      try{slot.module.onStart();slot.health=Health.RUNNING;}
      catch(RuntimeException failed){failure(slot,"start");}
    }
  }
  private boolean dependenciesRunning(Slot slot){
    for(String dep:slot.deps)if(modules.get(dep).health!=Health.RUNNING)return false;
    return true;
  }
  /** If a provider fails, quarantine every dependent before subsequent callbacks. */
  private void quarantineDependents(){
    for(Slot slot:order){
      if(slot.health==Health.RUNNING&&!dependenciesRunning(slot)){
        slot.health=Health.SKIPPED;
        events.publish(RuntimeEvents.Type.MODULE_FAILED,slot.id+":dependency");
      }
    }
  }
  public synchronized void foreground(){
    for(Slot slot:order){
      if(slot.health!=Health.RUNNING)continue;
      if(!dependenciesRunning(slot)){quarantineDependents();continue;}
      try{slot.module.onForeground();}catch(RuntimeException failed){failure(slot,"foreground");quarantineDependents();}
    }
  }
  public synchronized void background(){
    for(int i=order.size()-1;i>=0;i--){
      Slot slot=order.get(i);
      if(slot.health!=Health.RUNNING)continue;
      if(!dependenciesRunning(slot)){quarantineDependents();continue;}
      try{slot.module.onBackground();}catch(RuntimeException failed){failure(slot,"background");quarantineDependents();}
    }
  }
  public synchronized void stop(){
    for(int i=order.size()-1;i>=0;i--){
      Slot slot=order.get(i);
      if(slot.entered&&!slot.stopped){
        slot.stopped=true;
        try{slot.module.onStop();}catch(RuntimeException ignored){}
      }
      slot.health=Health.STOPPED;
    }
  }
  private void failure(Slot slot,String phase){slot.health=Health.FAILED;events.publish(RuntimeEvents.Type.MODULE_FAILED,slot.id+":"+phase);}
  public synchronized Map<String,Health> health(){
    Map<String,Health> copy=new LinkedHashMap<>();
    for(Slot slot:modules.values())copy.put(slot.id,slot.health);
    return Collections.unmodifiableMap(copy);
  }
}

package com.postlain.platform;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
/** JVM migration callbacks; version validation lives in KMP commonMain. */
public final class StateMigrations {
 private final String namespace;
 private final Map<Integer,Function<StateEnvelope,StateEnvelope>> steps=new LinkedHashMap<>();
 public StateMigrations(String namespace){new StateEnvelope(namespace,1,new byte[0]);this.namespace=namespace;}
 public void add(int from,Function<StateEnvelope,StateEnvelope> migration){
  if(from<1||steps.putIfAbsent(from,Objects.requireNonNull(migration))!=null)
   throw new IllegalArgumentException("Duplicate version");
 }
 public StateEnvelope migrate(StateEnvelope state,int target){
  Objects.requireNonNull(state);
  if(!namespace.equals(state.namespace())||
      !com.postlain.foundation.PortableStateRules.validTarget(state.version(),target))
   throw new IllegalArgumentException("Mismatch or downgrade");
  StateEnvelope current=state;
  while(current.version()<target){
   Function<StateEnvelope,StateEnvelope> step=steps.get(current.version());
   if(step==null)throw new IllegalStateException("Missing migration "+current.version());
   StateEnvelope next=Objects.requireNonNull(step.apply(current));
   if(!namespace.equals(next.namespace())||
       !com.postlain.foundation.PortableStateRules.validMigrationStep(current.version(),next.version()))
    throw new IllegalStateException("Invalid migration output");
   current=next;
  }
  return current;
 }
}

package com.postlain.platform;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
/** Forward-only contiguous migration; caller commits only on full success. */
public final class StateMigrations {
  private final String namespace;
  private final Map<Integer,Function<StateEnvelope,StateEnvelope>> steps=new LinkedHashMap<>();
  public StateMigrations(String namespace){new StateEnvelope(namespace,1,new byte[0]);this.namespace=namespace;}
  public void add(int from,Function<StateEnvelope,StateEnvelope> migration){
    if(from<1||steps.putIfAbsent(from,Objects.requireNonNull(migration))!=null)throw new IllegalArgumentException("Duplicate version");
  }
  public StateEnvelope migrate(StateEnvelope state,int target){
    Objects.requireNonNull(state);
    if(!namespace.equals(state.namespace())||target<state.version()||target<1)throw new IllegalArgumentException("Mismatch or downgrade");
    StateEnvelope current=state;
    while(current.version()<target){
      Function<StateEnvelope,StateEnvelope> step=steps.get(current.version());
      if(step==null)throw new IllegalStateException("Missing migration "+current.version());
      StateEnvelope next=Objects.requireNonNull(step.apply(current));
      if(!namespace.equals(next.namespace())||next.version()!=current.version()+1)throw new IllegalStateException("Invalid migration output");
      current=next;
    }
    return current;
  }
}

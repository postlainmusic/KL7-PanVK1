package com.postlain.platform;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
/** Fail-closed immutable snapshots; stale AVAILABLE states never survive an error. */
public final class CapabilityRegistry {
  private volatile Map<String,Capability> snapshot=Collections.emptyMap();
  private volatile long revision;
  public Map<String,Capability> snapshot(){return snapshot;}
  public long revision(){return revision;}
  public Capability get(String id){Objects.requireNonNull(id);Capability c=snapshot.get(id);return c==null?Capability.unknown(id):c;}
  public synchronized void replace(Map<String,Capability> values) {
    Objects.requireNonNull(values);
    if(values.size()>512)throw new IllegalArgumentException("Excessive capabilities");
    Map<String,Capability> copy=new LinkedHashMap<>();
    for(Map.Entry<String,Capability> e:values.entrySet()){
      Capability c=Objects.requireNonNull(e.getValue());
      if(!c.id().equals(e.getKey()))throw new IllegalArgumentException("Mismatched key");
      copy.put(e.getKey(),c);
    }
    snapshot=Collections.unmodifiableMap(copy);revision++;
  }
  public void invalidate(){replace(Collections.emptyMap());}
}

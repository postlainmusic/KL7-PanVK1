package com.postlain.platform;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
/** Fail-closed immutable Java API; snapshot mechanics belong to Kotlin commonMain. */
public final class CapabilityRegistry {
 private final com.postlain.foundation.PortableCapabilityTable<Capability> state=
     new com.postlain.foundation.PortableCapabilityTable<>();
 public Map<String,Capability> snapshot(){return Collections.unmodifiableMap(new LinkedHashMap<>(state.snapshot()));}
 public long revision(){return state.revision();}
 public Capability get(String id){
  Objects.requireNonNull(id);
  Capability c=state.snapshot().get(id);
  return c==null?Capability.unknown(id):c;
 }
 public synchronized void replace(Map<String,Capability> values) {
  Objects.requireNonNull(values);
  if(values.size()>512)throw new IllegalArgumentException("Excessive capabilities");
  Map<String,Capability> copy=new LinkedHashMap<>();
  for(Map.Entry<String,Capability> e:values.entrySet()){
   Capability c=Objects.requireNonNull(e.getValue());
   if(!com.postlain.foundation.PortableCapabilityPolicy.validBinding(e.getKey(),c.id()))
    throw new IllegalArgumentException("Mismatched key");
   copy.put(e.getKey(),c);
  }
  state.replace(copy);
 }
 public synchronized void invalidate(){replace(Collections.emptyMap());}
}

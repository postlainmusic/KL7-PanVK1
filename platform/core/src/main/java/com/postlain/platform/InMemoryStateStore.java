package com.postlain.platform;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
/** Offline test adapter; portable schema rollback rule lives in Kotlin commonMain. */
public final class InMemoryStateStore implements StateStore {
 private final Map<String,StateEnvelope> values=new LinkedHashMap<>();
 @Override public synchronized StateEnvelope load(String namespace){
  Objects.requireNonNull(namespace);return values.get(namespace);
 }
 @Override public synchronized void save(StateEnvelope value){
  Objects.requireNonNull(value);
  StateEnvelope previous=values.get(value.namespace());
  if(com.postlain.foundation.PortableStateRules.rejectRollback(
      previous==null?null:previous.version(),value.version()))
   throw new SecurityException("State schema rollback rejected");
  values.put(value.namespace(),value);
 }
}

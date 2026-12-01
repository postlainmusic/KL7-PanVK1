package com.postlain.platform;
import java.util.Objects;
/** Offline test adapter; portable schema rollback rule lives in Kotlin commonMain. */
public final class InMemoryStateStore implements StateStore {
 private final com.postlain.foundation.PortableAtomicStateStore<StateEnvelope> values =
     new com.postlain.foundation.PortableAtomicStateStore<>();
 @Override public synchronized StateEnvelope load(String namespace){
  return values.load(Objects.requireNonNull(namespace));
 }
 @Override public synchronized void save(StateEnvelope value){
  Objects.requireNonNull(value);
  if(!values.save(value.namespace(),value.version(),value))
    throw new SecurityException("State schema rollback rejected");
 }
}

package com.postlain.platform;
import java.util.Objects;
import java.util.function.Function;

/** Legacy Java API; schema migration plan and execution live in commonMain. */
public final class StateMigrations {
 private final com.postlain.foundation.PortableMigrations<StateEnvelope> portable;
 public StateMigrations(String namespace) {
  new StateEnvelope(namespace,1,new byte[0]);
  portable=new com.postlain.foundation.PortableMigrations<>(namespace,StateEnvelope::namespace,StateEnvelope::version);
 }
 public void add(int from,Function<StateEnvelope,StateEnvelope> migration) {
  Objects.requireNonNull(migration);
  portable.add(from,migration::apply);
 }
 public StateEnvelope migrate(StateEnvelope state,int target) {
  return portable.migrate(Objects.requireNonNull(state),target);
 }
}

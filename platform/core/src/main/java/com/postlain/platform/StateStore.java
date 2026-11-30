package com.postlain.platform;
/** Atomic persistence contract; implementations must preserve prior state on failed writes. */
public interface StateStore {
  StateEnvelope load(String namespace);
  void save(StateEnvelope value);
}

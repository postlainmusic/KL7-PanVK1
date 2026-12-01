package com.postlain.kl7gpusystem.corepro;
/** Host-owned state adapter; portable backoff and retry FSM is Kotlin commonMain. */
public final class CoreProRealtimeState {
 public enum State { DISABLED,CONNECTING,ONLINE,BACKOFF }
 private final com.postlain.foundation.PortableRealtimeState state=new com.postlain.foundation.PortableRealtimeState();
 public synchronized boolean begin(boolean explicitConsent,boolean authenticated,CoreProResourcePolicy.Budget budget){
  return state.begin(explicitConsent,authenticated,budget!=null&&budget.backgroundSyncAllowed);
 }
 public synchronized boolean retry(long now,boolean consent,boolean authenticated,CoreProResourcePolicy.Budget budget){
  return state.retry(now,consent,authenticated,budget!=null&&budget.backgroundSyncAllowed);
 }
 public synchronized void connected(){state.connected();}
 public synchronized void failed(long now){state.failed(now);}
 public synchronized boolean retryDue(long now){return state.retryDue(now);}
 public synchronized void disable(){state.disable();}
 public synchronized State state(){return State.valueOf(state.state());}
}

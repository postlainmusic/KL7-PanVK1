package com.postlain.kl7gpusystem.corepro;
/** Opt-in connection state machine. It does not create a socket or poll. */
public final class CoreProRealtimeState {
 public enum State { DISABLED,CONNECTING,ONLINE,BACKOFF }
 private State state=State.DISABLED;private int failures;
 private long nextRetryAt=Long.MAX_VALUE;
 public synchronized boolean begin(boolean explicitConsent,boolean authenticated,
                                   CoreProResourcePolicy.Budget budget){
  if(!explicitConsent||!authenticated||budget==null||!budget.backgroundSyncAllowed)return false;
  if(state==State.CONNECTING||state==State.ONLINE||state==State.BACKOFF)return false;
  state=State.CONNECTING;return true;
 }
 public synchronized boolean retry(long now,boolean consent,boolean authenticated,
                                   CoreProResourcePolicy.Budget budget){
  if(!retryDue(now))return false;
  if(!consent||!authenticated||budget==null||!budget.backgroundSyncAllowed)return false;
  state=State.CONNECTING;return true;
 }
 public synchronized void connected(){
  if(state!=State.CONNECTING)throw new IllegalStateException("no connection attempted");
  state=State.ONLINE;failures=0;nextRetryAt=Long.MAX_VALUE;
 }
 public synchronized void failed(long now){
  if(state==State.DISABLED)return;
  failures=Math.min(10,failures+1);
  long delay=Math.min(120_000L,1000L << Math.min(failures,7));
  nextRetryAt=now>Long.MAX_VALUE-delay?Long.MAX_VALUE:now+delay;
  state=State.BACKOFF;
 }
 public synchronized boolean retryDue(long now){return state==State.BACKOFF&&now>=nextRetryAt;}
 public synchronized void disable(){state=State.DISABLED;failures=0;nextRetryAt=Long.MAX_VALUE;}
 public synchronized State state(){return state;}
}

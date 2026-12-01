package com.postlain.kl7gpusystem.corepro;
/** Privacy-first presence; default OFF, no autonomous broadcasting. */
public final class CoreProPresencePolicy {
 public enum Visibility { OFF,FRIENDS,PUBLIC }
 private final com.postlain.foundation.PortablePresenceState state=new com.postlain.foundation.PortablePresenceState();
 public synchronized boolean configure(Visibility next,boolean explicitConsent,boolean signedIn){
  if(next==null)throw new IllegalArgumentException("visibility");
  return state.configure(next.name(),explicitConsent,signedIn);
 }
 public synchronized Visibility visibility(){return Visibility.valueOf(state.visibility());}
 public synchronized boolean publishAllowed(boolean signedIn){
  return state.publishAllowed(signedIn);
 }
 public synchronized void revoke(){state.revoke();}
}

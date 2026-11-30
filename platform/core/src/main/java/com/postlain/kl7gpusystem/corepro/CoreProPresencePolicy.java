package com.postlain.kl7gpusystem.corepro;
/** Privacy-first presence; default OFF, no autonomous broadcasting. */
public final class CoreProPresencePolicy {
 public enum Visibility { OFF,FRIENDS,PUBLIC }
 private Visibility visibility=Visibility.OFF;
 private boolean consent;
 public synchronized boolean configure(Visibility next,boolean explicitConsent,boolean signedIn){
  if(next==null)throw new IllegalArgumentException("visibility");
  if(next!=Visibility.OFF&&(!explicitConsent||!signedIn))return false;
  visibility=next;consent=next!=Visibility.OFF&&explicitConsent;return true;
 }
 public synchronized Visibility visibility(){return visibility;}
 public synchronized boolean publishAllowed(boolean signedIn){
  return signedIn&&consent&&visibility!=Visibility.OFF;
 }
 public synchronized void revoke(){visibility=Visibility.OFF;consent=false;}
}

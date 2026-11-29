package com.postlain.kl7gpusystem.corepro;
/** Minimal common schema handshake; independent of Cloudflare and Android clients. */
public final class CoreProCloudProtocol {
 public static final int MIN_VERSION=1,MAX_VERSION=1;
 public enum Negotiation { COMPATIBLE,CLIENT_UPGRADE_REQUIRED,SERVER_UPGRADE_REQUIRED,INVALID }
 private CoreProCloudProtocol(){}
 public static Negotiation negotiate(int remoteMin,int remoteMax){
  if(remoteMin<1||remoteMax<remoteMin)return Negotiation.INVALID;
  if(remoteMin>MAX_VERSION)return Negotiation.CLIENT_UPGRADE_REQUIRED;
  if(remoteMax<MIN_VERSION)return Negotiation.SERVER_UPGRADE_REQUIRED;
  return Negotiation.COMPATIBLE;
 }
}

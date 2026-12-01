package com.postlain.kl7gpusystem.corepro;
/** Minimal common schema handshake; independent of Cloudflare and Android clients. */
public final class CoreProCloudProtocol {
 public static final int MIN_VERSION=1,MAX_VERSION=1;
 public enum Negotiation { COMPATIBLE,CLIENT_UPGRADE_REQUIRED,SERVER_UPGRADE_REQUIRED,INVALID }
 private CoreProCloudProtocol(){}
 public static Negotiation negotiate(int remoteMin,int remoteMax){
  return Negotiation.valueOf(com.postlain.foundation.PortableCloudPolicy.negotiate(remoteMin,remoteMax).name());
 }
}

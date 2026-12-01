package com.postlain.kl7gpusystem.corepro;
/** Authenticated proof stays in the host; acceptance policy is Kotlin commonMain. */
public final class CoreProDeviceHandoff {
 public static final int SCHEMA=1;
 public static final long MAX_LIFETIME_MS=600_000L;
 public static final class Offer {
  public final int schema;public final long issuedAt,expiresAt;
  public Offer(int schema,long issuedAt,long expiresAt){
   this.schema=schema;this.issuedAt=issuedAt;this.expiresAt=expiresAt;
  }
 }
 private CoreProDeviceHandoff(){}
 public static boolean mayAccept(Offer offer,long now,boolean userConsented,boolean authenticatedDeviceProof){
  return offer!=null&&com.postlain.foundation.PortableHandoffPolicy.mayAccept(
      offer.schema,offer.issuedAt,offer.expiresAt,now,userConsented,authenticatedDeviceProof);
 }
}

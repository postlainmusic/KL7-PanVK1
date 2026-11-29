package com.postlain.kl7gpusystem.corepro;
/**
 * Opt-in handoff schema contract. Authenticated device proof is external.
 * This class does NOT perform pairing, key exchange or encryption.
 */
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
 public static boolean mayAccept(Offer offer,long now,boolean userConsented,
                                 boolean authenticatedDeviceProof){
  return offer!=null&&offer.schema==SCHEMA&&now>=offer.issuedAt
    &&offer.expiresAt>=now&&offer.expiresAt>=offer.issuedAt
    &&offer.expiresAt-offer.issuedAt<=MAX_LIFETIME_MS
    &&userConsented&&authenticatedDeviceProof;
 }
}

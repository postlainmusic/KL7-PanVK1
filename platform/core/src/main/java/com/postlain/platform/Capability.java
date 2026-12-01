package com.postlain.platform;
import java.util.Objects;
/** Scoped immutable observation, never permission by implication. */
public final class Capability {
  public enum Status { AVAILABLE, REQUIRES_CONSENT, RESTRICTED, UNKNOWN }
  public enum Source { OS_API, USER_GRANT, RUNTIME_PROBE, POLICY, MOCK }
  private final String id;
  private final Status status;
  private final Source source;
  private final String reason;
  public Capability(String id, Status status, Source source, String reason) {
    if(!com.postlain.foundation.PortableFoundation.validId(id,2,96))throw new IllegalArgumentException("id");
    this.id=id;this.status=Objects.requireNonNull(status);this.source=Objects.requireNonNull(source);
    if(!com.postlain.foundation.PortableFoundation.validCapability(id,status.name(),source.name(),reason))throw new IllegalArgumentException("evidence");
    this.reason=reason;
    // PortableFoundation enforces the AVAILABLE/POLICY safety invariant.
  }
  public static Capability unknown(String id){return new Capability(id,Status.UNKNOWN,Source.POLICY,"Not probed by this host");}
  public String id(){return id;}
  public Status status(){return status;}
  public Source source(){return source;}
  public String reason(){return reason;}
  public boolean available(){return status==Status.AVAILABLE;}
}

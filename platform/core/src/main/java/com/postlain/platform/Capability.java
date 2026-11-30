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
    if(id==null||!id.matches("[a-z][a-z0-9._-]{1,95}"))throw new IllegalArgumentException("id");
    this.id=id;this.status=Objects.requireNonNull(status);this.source=Objects.requireNonNull(source);
    if(reason==null||reason.trim().isEmpty()||reason.length()>512)throw new IllegalArgumentException("evidence");
    this.reason=reason;
    if(status==Status.AVAILABLE&&source==Source.POLICY)throw new IllegalArgumentException("Policy is not runtime evidence");
  }
  public static Capability unknown(String id){return new Capability(id,Status.UNKNOWN,Source.POLICY,"Not probed by this host");}
  public String id(){return id;}
  public Status status(){return status;}
  public Source source(){return source;}
  public String reason(){return reason;}
  public boolean available(){return status==Status.AVAILABLE;}
}

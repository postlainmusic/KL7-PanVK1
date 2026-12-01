package com.postlain.platform;
import java.util.Objects;
/** Semantic APIs; hosts must not return "available" when they cannot perform work. */
public final class PlatformPorts {
  private PlatformPorts(){}
  public static final int SCHEMA=1;
  public static final class Result<T> {
    private final Capability.Status status;private final T value;private final String reason;
    private Result(Capability.Status status,T value,String reason){this.status=Objects.requireNonNull(status);this.value=value;this.reason=Objects.requireNonNull(reason);}
    public static <T> Result<T> available(T value){return new Result<>(Capability.Status.AVAILABLE,Objects.requireNonNull(value),"Host-verified");}
    public static <T> Result<T> unavailable(Capability.Status status,String reason){
      if(!com.postlain.foundation.PortableCoreContracts.validUnavailable(status==null?null:status.name(),reason))
        throw new IllegalArgumentException("Explain unavailable capability");
      return new Result<>(status,null,reason);
    }
    public Capability.Status status(){return status;}
    public T value(){return value;}
    public String reason(){return reason;}
  }
  public interface Permissions { Result<Boolean> granted(String permissionId); }
  public interface Input { Result<String> devices(); }
  public interface Display { Result<String> characteristics(); }
  public interface Graphics { Result<String> backend(); }
  public interface Audio { Result<String> output(); }
  public interface Media { Result<String> backend(); }
  public interface Storage { Result<StateEnvelope> load(String namespace); }
  public interface Applications { Result<String> discover(); }
  public interface Network { Result<Boolean> connected(); }
  public interface Updates { Result<String> installer(); }
  public interface Security { Result<Boolean> verify(String payloadId); }
  public interface Diagnostics { Result<String> redactedSummary(); }
  public interface Localization {
    Result<String> languageTag();
    default Result<Long> revision() { return Result.unavailable(Capability.Status.UNKNOWN, "Language revision not exposed by host"); }
  }
  public interface Theme {
    Result<String> themeId();
    default Result<Long> revision() { return Result.unavailable(Capability.Status.UNKNOWN, "Theme revision not exposed by host"); }
  }
}

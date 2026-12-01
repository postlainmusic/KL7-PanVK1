package com.postlain.platform;

import java.util.Objects;

/** Typed values shared across hosts; probing is not evidence of execution. */
public final class FoundationOperations {
  private FoundationOperations() {}

  public enum ErrorCode {
    UNSUPPORTED, REQUIRES_CONSENT, RESTRICTED, NOT_READY,
    INVALID_INPUT, INCOMPATIBLE, IO_FAILURE, INTERNAL_FAILURE
  }

  public static final class Outcome<T> {
    private final T value;
    private final ErrorCode error;
    private final String detail;
    private Outcome(T value, ErrorCode error, String detail) {
      this.value = value; this.error = error; this.detail = detail;
    }
    public static <T> Outcome<T> success(T value) {
      return new Outcome<>(Objects.requireNonNull(value), null, "");
    }
    public static <T> Outcome<T> failure(ErrorCode code, String detail) {
      Objects.requireNonNull(code);
      if (!com.postlain.foundation.PortableDomainValidation.validFailureDetail(detail,256))
        throw new IllegalArgumentException("Bounded failure detail required");
      return new Outcome<>(null, code, detail);
    }
    public boolean successful() { return error == null; }
    public T value() {
      if (!successful()) throw new IllegalStateException("Operation failed: " + error);
      return value;
    }
    public ErrorCode error() { return error; }
    public String detail() { return detail; }
  }

  public static final class GraphicsDevice {
    private final String backend, device, driver;
    private final boolean verified;
    public GraphicsDevice(String backend, String device, String driver, boolean verified) {
      this.backend = identifier(backend);
      this.device = identifier(device);
      this.driver = identifier(driver);
      this.verified = verified;
    }
    private static String identifier(String input) {
      if (!com.postlain.foundation.PortableDomainValidation.validGraphicsIdentifier(input))
        throw new IllegalArgumentException("Invalid graphics identity");
      return input;
    }
    public String backend() { return backend; }
    public String device() { return device; }
    public String driver() { return driver; }
    public boolean verified() { return verified; }
  }

  public interface GraphicsPort {
    Outcome<GraphicsDevice> inspect();
  }
}

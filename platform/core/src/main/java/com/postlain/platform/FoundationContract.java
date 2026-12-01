package com.postlain.platform;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/** Immutable, platform-neutral API negotiation. No host privileges are implied. */
public final class FoundationContract {
  public static final int MAJOR = 1;
  public static final int MINOR = 0;
  private static final String ID = "[a-z][a-z0-9._-]{0,63}";
  private final int major, minor;
  private final Set<String> features;

  public FoundationContract(int major, int minor, Set<String> features) {
    if (major < 1 || minor < 0 || features == null || features.size() > 128) {
      throw new IllegalArgumentException("Invalid API version or feature count");
    }
    LinkedHashSet<String> validated = new LinkedHashSet<>();
    for (String feature : features) {
      if (feature == null || !feature.matches(ID)) {
        throw new IllegalArgumentException("Invalid feature");
      }
      validated.add(feature);
    }
    this.major = major;
    this.minor = minor;
    this.features = Collections.unmodifiableSet(validated);
  }

  public static FoundationContract current() {
    return new FoundationContract(MAJOR, MINOR, Collections.emptySet());
  }

  public int major() { return major; }
  public int minor() { return minor; }
  public Set<String> features() { return features; }

  /** A consumer can only use features actually advertised by the provider. */
  public boolean supports(FoundationContract required) {
    Objects.requireNonNull(required);
    return com.postlain.foundation.PortableFoundation.supportsContract(
        major,minor,features,required.major,required.minor,required.features);
  }

  public void require(FoundationContract required) {
    if (!supports(required)) throw new IllegalStateException("Incompatible foundation API");
  }
}

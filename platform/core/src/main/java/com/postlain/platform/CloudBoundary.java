package com.postlain.platform;
import java.net.URI;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
/** Contract-only cloud boundary; no network traffic or remote executable loader. */
public final class CloudBoundary {
  public enum Payload { SIGNED_DATA, APPLICATION_INSTALLER, PLATFORM_RUNTIME }
  public static final int API_SCHEMA=1;
  private CloudBoundary(){}
  public static URI requireTrustedHttps(String endpoint,Set<String> hosts){
    Objects.requireNonNull(hosts);
    URI uri=URI.create(Objects.requireNonNull(endpoint));
    String hostname=uri.getHost();
    if(!"https".equalsIgnoreCase(uri.getScheme())||hostname==null||uri.getUserInfo()!=null||uri.getFragment()!=null||
        !hosts.contains(hostname.toLowerCase(Locale.ROOT)))throw new SecurityException("Untrusted origin");
    return uri;
  }
  public static boolean requiresPlatformInstaller(Payload payload){return com.postlain.foundation.PortableCloudPolicy.requiresInstaller(Objects.requireNonNull(payload)==Payload.SIGNED_DATA);}
  public static void requireSignedData(Payload payload,boolean cryptoVerified){
    com.postlain.foundation.PortableCloudPolicy.requireSignedData(payload==Payload.SIGNED_DATA,cryptoVerified);
  }
}

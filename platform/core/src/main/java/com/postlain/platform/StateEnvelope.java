package com.postlain.platform;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Objects;
/** Immutable bounded state value with explicit version. */
public final class StateEnvelope {
  public static final int MAX_BYTES=512*1024;
  private final String namespace;
  private final int version;
  private final byte[] bytes;
  public StateEnvelope(String namespace,int version,byte[] bytes){
    if(namespace==null||!namespace.matches("[a-z][a-z0-9._-]{0,63}"))throw new IllegalArgumentException("Namespace");
    if(version<1)throw new IllegalArgumentException("Version");
    Objects.requireNonNull(bytes);
    if(bytes.length>MAX_BYTES)throw new IllegalArgumentException("Size");
    this.namespace=namespace;this.version=version;this.bytes=bytes.clone();
  }
  public String namespace(){return namespace;}
  public int version(){return version;}
  public byte[] bytes(){return bytes.clone();}
  public boolean samePayload(StateEnvelope other){
    return other!=null&&namespace.equals(other.namespace)&&version==other.version&&Arrays.equals(bytes,other.bytes);
  }
  public String sha256(){
    try {
      byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
      StringBuilder hex=new StringBuilder(64);
      for(byte b:digest){int x=b&0xff;hex.append(Character.forDigit(x>>>4,16));hex.append(Character.forDigit(x&15,16));}
      return hex.toString();
    }catch(NoSuchAlgorithmException bad){throw new IllegalStateException("SHA-256 unavailable",bad);}
  }
}

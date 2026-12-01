package com.postlain.kl7gpusystem.lingua;

import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Stable cross-platform Ed25519 package protocol. Fail closed on unsupported providers. */
public final class LinguaPackVerifier {
    public static final int MAX_BYTES=256*1024;
    private static final String DOMAIN="postlain.lingua.v1\n";
    private LinguaPackVerifier() {}

    public static String sha256(byte[] bytes) throws java.security.GeneralSecurityException {
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder hex=new StringBuilder(digest.length*2);
        for(byte value:digest)hex.append(Character.forDigit((value>>>4)&15,16))
                                   .append(Character.forDigit(value&15,16));
        return hex.toString();
    }
    public static byte[] signingMessage(String locale,int version,String checksum){
        return (DOMAIN+LinguaRuntime.canonical(locale)+"\n"+version+"\n"+checksum+"\n")
            .getBytes(StandardCharsets.UTF_8);
    }
    public static boolean verify(String tag,int version,byte[] catalog,String checksum,
                                 String signature64,String publicSpki64){
        if(tag==null || version<1 || catalog==null || catalog.length<2 ||
           catalog.length>MAX_BYTES || checksum==null || !checksum.matches("[0-9a-f]{64}") ||
           signature64==null || publicSpki64==null)return false;
        try {
            String canonical=LinguaRuntime.canonical(tag);
            if(!canonical.equals(tag))return false;
            byte[] wanted=checksum.getBytes(StandardCharsets.US_ASCII);
            byte[] actual=sha256(catalog).getBytes(StandardCharsets.US_ASCII);
            if(!MessageDigest.isEqual(wanted,actual))return false;
            byte[] signature=Base64.getDecoder().decode(signature64);
            if(signature.length!=64)return false;
            PublicKey key=KeyFactory.getInstance("Ed25519").generatePublic(
                new X509EncodedKeySpec(Base64.getDecoder().decode(publicSpki64)));
            Signature verifier=Signature.getInstance("Ed25519");
            verifier.initVerify(key);
            verifier.update(signingMessage(tag,version,checksum));
            return verifier.verify(signature);
        }catch(java.security.GeneralSecurityException|IllegalArgumentException unavailable){
            return false;
        }
    }
}

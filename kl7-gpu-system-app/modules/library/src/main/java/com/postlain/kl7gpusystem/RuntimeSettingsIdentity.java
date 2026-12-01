package com.postlain.kl7gpusystem;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Stable, non-reversible per-game preferences key; never records raw SAF paths. */
final class RuntimeSettingsIdentity {
    private RuntimeSettingsIdentity() {}
    static String legacyPrefix(String kind) {
        return "GTA_V_WINDOWS_DATA".equals(kind)?"gtav-windows":"gtav-native";
    }
    static String key(String kind,String folder) {
        if(folder==null||folder.isBlank())throw new IllegalArgumentException("Missing game identity");
        try {
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(
                (kind+"\u0000"+folder).getBytes(StandardCharsets.UTF_8));
            StringBuilder digest=new StringBuilder(24);
            final char[] alphabet="0123456789abcdef".toCharArray();
            for(int i=0;i<12;i++){
                digest.append(alphabet[(bytes[i]>>4)&15]);
                digest.append(alphabet[bytes[i]&15]);
            }
            return legacyPrefix(kind)+"-"+digest;
        }catch(NoSuchAlgorithmException impossible){
            throw new IllegalStateException("SHA-256 unavailable",impossible);
        }
    }
}

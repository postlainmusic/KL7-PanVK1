package com.postlain.kl7gpusystem;
public final class RuntimeSettingsIdentityTest {
    private static void check(boolean value,String label) {
        if(!value)throw new AssertionError(label);
    }
    public static void main(String[] args) {
        String a=RuntimeSettingsIdentity.key("GTA_V_NATIVE_DATA","content://example/tree/first");
        String a2=RuntimeSettingsIdentity.key("GTA_V_NATIVE_DATA","content://example/tree/first");
        String b=RuntimeSettingsIdentity.key("GTA_V_NATIVE_DATA","content://example/tree/second");
        String w=RuntimeSettingsIdentity.key("GTA_V_WINDOWS_DATA","content://example/tree/first");
        check(a.equals(a2),"stable key");
        check(!a.equals(b),"distinct folders");
        check(!a.equals(w),"distinct runtimes");
        check(!a.contains("content:")&&!a.contains("/tree/"),"no raw path in preference key");
        check(a.startsWith("gtav-native-")&&a.length()==36,"expected SHA fingerprint length");
        try {
            RuntimeSettingsIdentity.key("GTA_V_NATIVE_DATA","");
            throw new AssertionError("Empty URI allowed");
        }catch(IllegalArgumentException expected) {}
        System.out.println("POSTLAIN per-game runtime settings identity: PASS");
    }
}

package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;

/** Persist GTA V launch hints per game type; the runtime must confirm applied settings. */
final class RuntimeSettingsStore {
    private static final String NAME = "postlain_runtime_hints_v1";
    private static final GtaRuntimeProfile.Mode[] MODES = GtaRuntimeProfile.Mode.values();
    private static final int[] FPS = { 30, 45, 60 };
    private static final int[] SCALES = { 50, 60, 70, 75, 80, 90, 100 };

    private RuntimeSettingsStore() {}
    private static String key(String gameType) {
        return "GTA_V_WINDOWS_DATA".equals(gameType) ? "gtav-windows" : "gtav-native";
    }
    private static SharedPreferences data(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }
    private static String entry(String gameType, String option) {
        return key(gameType) + "_" + option;
    }
    static GtaRuntimeProfile.Mode mode(Context c, String type) {
        String raw = data(c).getString(entry(type,"mode"), "ADAPTIVE");
        try { return GtaRuntimeProfile.Mode.valueOf(raw); }
        catch (IllegalArgumentException | NullPointerException invalid) {
            return GtaRuntimeProfile.Mode.ADAPTIVE;
        }
    }
    static GtaRuntimeProfile current(Context c, String type) {
        GtaRuntimeProfile requested = GtaRuntimeProfile.forDevice(
            Build.MANUFACTURER, Build.MODEL, mode(c,type));
        if (mode(c,type) != GtaRuntimeProfile.Mode.CUSTOM) return requested;
        SharedPreferences p=data(c);
        int res=p.getInt(entry(type,"resolution"),2);
        int scale=p.getInt(entry(type,"scale"),75);
        int fps=p.getInt(entry(type,"fps"),30);
        try { return GtaRuntimeProfile.customized(requested,res,scale,fps); }
        catch(IllegalArgumentException invalid) {
            return GtaRuntimeProfile.customized(requested,2,75,30);
        }
    }
    static void nextMode(Context c, String type) {
        GtaRuntimeProfile.Mode current=mode(c,type);
        GtaRuntimeProfile.Mode next=MODES[(current.ordinal()+1)%MODES.length];
        data(c).edit().putString(entry(type,"mode"),next.name()).apply();
        PostlainLogger.info("runtime","PROFILE_MODE",key(type)+" "+next);
    }
    static void nextResolution(Context c,String type) {
        if(mode(c,type)!=GtaRuntimeProfile.Mode.CUSTOM)return;
        String key=entry(type,"resolution");
        data(c).edit().putInt(key,(data(c).getInt(key,2)+1)%4).apply();
    }
    static void nextScale(Context c,String type) {
        if(mode(c,type)!=GtaRuntimeProfile.Mode.CUSTOM)return;
        String key=entry(type,"scale"); int n=0;
        for(int i=0;i<SCALES.length;i++)if(SCALES[i]==data(c).getInt(key,75)){n=i;break;}
        data(c).edit().putInt(key,SCALES[(n+1)%SCALES.length]).apply();
    }
    static void nextFps(Context c,String type) {
        if(mode(c,type)!=GtaRuntimeProfile.Mode.CUSTOM)return;
        String key=entry(type,"fps");int n=0;
        for(int i=0;i<FPS.length;i++)if(FPS[i]==data(c).getInt(key,30)){n=i;break;}
        data(c).edit().putInt(key,FPS[(n+1)%FPS.length]).apply();
    }
}

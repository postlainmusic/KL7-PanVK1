package com.postlain.kl7gpusystem;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

/** Persist actual per-folder GTA V launch preferences, with legacy migration. */
final class RuntimeSettingsStore {
    private static final String NAME="postlain_runtime_hints_v1";
    private static final GtaRuntimeProfile.Mode[] MODES=GtaRuntimeProfile.Mode.values();
    private static final int[] FPS={30,45,60};
    private static final int[] SCALES={50,60,70,75,80,90,100};

    private RuntimeSettingsStore(){}

    static GtaRuntimeProfile forAndroid(GtaRuntimeProfile.Mode mode){
        return GtaRuntimeProfile.forDeviceIdentifiers(
            Build.MANUFACTURER,Build.MODEL,Build.DEVICE,Build.PRODUCT,mode);
    }

    private static SharedPreferences data(Context context) {
        return context.getSharedPreferences(NAME,Context.MODE_PRIVATE);
    }
    private static String group(String type,Uri folder) {
        return RuntimeSettingsIdentity.key(type,folder.toString());
    }
    private static String entry(String group,String name) {
        return group+"_"+name;
    }

    private static void migrate(Context context,String type,Uri folder) {
        SharedPreferences p=data(context);
        String root=group(type,folder);
        if(p.getBoolean(entry(root,"migrated"),false))return;
        String legacy=RuntimeSettingsIdentity.legacyPrefix(type);
        SharedPreferences.Editor edit=p.edit();
        if(p.contains(entry(legacy,"mode")))
            edit.putString(entry(root,"mode"),p.getString(entry(legacy,"mode"),"ADAPTIVE"));
        for(String option:new String[]{"resolution","scale","fps"}){
            if(p.contains(entry(legacy,option)))
                edit.putInt(entry(root,option),p.getInt(entry(legacy,option),0));
        }
        edit.putBoolean(entry(root,"migrated"),true).apply();
    }

    static GtaRuntimeProfile.Mode mode(Context context,String type,Uri folder) {
        migrate(context,type,folder);
        String raw=data(context).getString(entry(group(type,folder),"mode"),"ADAPTIVE");
        try{return GtaRuntimeProfile.Mode.valueOf(raw);}
        catch(IllegalArgumentException|NullPointerException ignored){
            return GtaRuntimeProfile.Mode.ADAPTIVE;
        }
    }

    static GtaRuntimeProfile current(Context context,String type,Uri folder) {
        GtaRuntimeProfile.Mode requestedMode=mode(context,type,folder);
        GtaRuntimeProfile requested=forAndroid(requestedMode);
        if(requestedMode!=GtaRuntimeProfile.Mode.CUSTOM)return requested;
        SharedPreferences p=data(context);
        String root=group(type,folder);
        int resolution=p.getInt(entry(root,"resolution"),2);
        int scale=p.getInt(entry(root,"scale"),75);
        int fps=p.getInt(entry(root,"fps"),30);
        try{return GtaRuntimeProfile.customized(requested,resolution,scale,fps);}
        catch(IllegalArgumentException invalid){
            return GtaRuntimeProfile.customized(requested,2,75,30);
        }
    }

    static void nextMode(Context context,String type,Uri folder) {
        GtaRuntimeProfile.Mode previous=mode(context,type,folder);
        GtaRuntimeProfile.Mode next=MODES[(previous.ordinal()+1)%MODES.length];
        data(context).edit().putString(entry(group(type,folder),"mode"),next.name()).apply();
        PostlainLogger.info("runtime","PROFILE_MODE",group(type,folder)+" "+next);
    }

    static void nextResolution(Context context,String type,Uri folder) {
        if(mode(context,type,folder)!=GtaRuntimeProfile.Mode.CUSTOM)return;
        String name=entry(group(type,folder),"resolution");
        SharedPreferences p=data(context);
        p.edit().putInt(name,(p.getInt(name,2)+1)%4).apply();
    }
    static void nextScale(Context context,String type,Uri folder) {
        if(mode(context,type,folder)!=GtaRuntimeProfile.Mode.CUSTOM)return;
        String name=entry(group(type,folder),"scale");
        SharedPreferences p=data(context);int index=0;
        for(int i=0;i<SCALES.length;i++)if(SCALES[i]==p.getInt(name,75)){index=i;break;}
        p.edit().putInt(name,SCALES[(index+1)%SCALES.length]).apply();
    }
    static void nextFps(Context context,String type,Uri folder) {
        if(mode(context,type,folder)!=GtaRuntimeProfile.Mode.CUSTOM)return;
        String name=entry(group(type,folder),"fps");
        SharedPreferences p=data(context);int index=0;
        for(int i=0;i<FPS.length;i++)if(FPS[i]==p.getInt(name,30)){index=i;break;}
        p.edit().putInt(name,FPS[(index+1)%FPS.length]).apply();
    }
}

package com.postlain.kl7gpusystem.lingua;

import android.content.Context;
import org.json.JSONObject;

/** Dependency-inverted access to optional signed data modules. */
public final class CoreModuleCatalog {
    public interface Provider {
        String moduleVersion(Context context,String id);
        JSONObject dataModule(Context context,String id);
    }
    private static volatile Provider provider;
    private CoreModuleCatalog() {}
    public static void install(Provider next) {
        if(next==null)throw new IllegalArgumentException("Catalog provider required");
        provider=next;
    }
    public static String moduleVersion(Context context,String id) {
        Provider active=provider;
        return active==null?"bundled":active.moduleVersion(context,id);
    }
    public static JSONObject dataModule(Context context,String id) {
        Provider active=provider;
        return active==null?null:active.dataModule(context,id);
    }
}

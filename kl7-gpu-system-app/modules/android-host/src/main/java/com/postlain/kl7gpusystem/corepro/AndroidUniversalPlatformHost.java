package com.postlain.kl7gpusystem.corepro;

import android.content.Context;
import com.postlain.platform.Capability;
import com.postlain.platform.PlatformHost;
import com.postlain.platform.PlatformIdentity;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Read-only Android adapter over the existing CORE PRO+ capability probe.
 * Does not ask for permissions, install APKs, query roots or create threads.
 * Existing AndroidCoreProBridge refresh is the single source of actual probes.
 */
public final class AndroidUniversalPlatformHost implements PlatformHost {
    private final Context context;
    private final CoreProCapabilities original;
    private final PlatformIdentity identity = new PlatformIdentity(PlatformIdentity.OS.ANDROID, "phone");

    public AndroidUniversalPlatformHost(Context context, CoreProCapabilities original) {
        this.context = Objects.requireNonNull(context, "context").getApplicationContext();
        this.original = Objects.requireNonNull(original, "original");
    }

    @Override public PlatformIdentity identity() { return identity; }

    @Override public Map<String, Capability> inspectCapabilities() {
        if (context == null) throw new IllegalStateException("Missing Android application context");
        Map<String, Capability> converted = new LinkedHashMap<>();
        for (Map.Entry<CoreProCapabilities.Key, CoreProCapabilities.Entry> value : original.snapshot().entrySet()) {
            CoreProCapabilities.Entry current = value.getValue();
            String key = "android." + value.getKey().name().toLowerCase(Locale.ROOT);
            Capability.Status status;
            switch (current.status) {
                case AVAILABLE: status = Capability.Status.AVAILABLE; break;
                case REQUIRES_CONSENT: status = Capability.Status.REQUIRES_CONSENT; break;
                case RESTRICTED: status = Capability.Status.RESTRICTED; break;
                default: status = Capability.Status.UNKNOWN; break;
            }
            Capability.Source source = current.status == CoreProCapabilities.Status.RESTRICTED
                    ? Capability.Source.POLICY : Capability.Source.OS_API;
            String reason = current.reason == null || current.reason.trim().isEmpty()
                    ? "Host capability not yet probed" : current.reason;
            converted.put(key, new Capability(key, status, source, reason));
        }
        return Collections.unmodifiableMap(converted);
    }

    /** Android-only package/permission capability projection. */
    @Override public Map<String,Capability> projectModuleCapabilities(Map<String,Capability> probes) {
        Objects.requireNonNull(probes,"probes");
        String[][] operations={
            {"Library.homeRole","android.home_role"},
            {"Cinema.chooseFolder","android.document_tree_picker"},
            {"Gaming.vulkan","android.vulkan_advertised"},
            {"System.notifications","android.notification_permission"},
            {"Continuum.install","android.package_install_request"}
        };
        Map<String,Capability> modules=new LinkedHashMap<>();
        for(String[] operation:operations){
            Capability current=probes.get(operation[1]);
            modules.put(operation[0],current==null?Capability.unknown(operation[1]):current);
        }
        return Collections.unmodifiableMap(modules);
    }
}

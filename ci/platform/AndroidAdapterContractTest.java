package com.postlain.kl7gpusystem.corepro;

import android.content.Context;
import com.postlain.platform.Capability;
import com.postlain.platform.PlatformIdentity;
import java.util.EnumMap;
import java.util.Map;

public final class AndroidAdapterContractTest {
    public static void main(String[] ignored) {
        CoreProCapabilities existing = new CoreProCapabilities();
        AndroidUniversalPlatformHost host = new AndroidUniversalPlatformHost(new Context(), existing);
        if(host.identity().os()!=PlatformIdentity.OS.ANDROID) throw new AssertionError("OS identity");
        if(host.inspectCapabilities().get("android.home_role").status()!=Capability.Status.UNKNOWN)
            throw new AssertionError("Default UNKNOWN");

        Map<CoreProCapabilities.Key,CoreProCapabilities.Entry> values =
            new EnumMap<>(CoreProCapabilities.Key.class);
        values.put(CoreProCapabilities.Key.HOME_ROLE, new CoreProCapabilities.Entry(
            CoreProCapabilities.Key.HOME_ROLE, CoreProCapabilities.Status.AVAILABLE, "User selected Android HOME"));
        values.put(CoreProCapabilities.Key.PACKAGE_INSTALL_REQUEST,new CoreProCapabilities.Entry(
            CoreProCapabilities.Key.PACKAGE_INSTALL_REQUEST, CoreProCapabilities.Status.REQUIRES_CONSENT,
            "Android PackageInstaller needs explicit consent"));
        values.put(CoreProCapabilities.Key.PRIVILEGED_GPU_CONTROL,new CoreProCapabilities.Entry(
            CoreProCapabilities.Key.PRIVILEGED_GPU_CONTROL, CoreProCapabilities.Status.RESTRICTED,
            "No root or vendor privilege"));
        existing.replace(values);
        Map<String,Capability> result=host.inspectCapabilities();
        if(result.get("android.home_role").status()!=Capability.Status.AVAILABLE)throw new AssertionError("HOME");
        if(result.get("android.package_install_request").status()!=Capability.Status.REQUIRES_CONSENT)
            throw new AssertionError("Install consent");
        if(result.get("android.privileged_gpu_control").status()!=Capability.Status.RESTRICTED)
            throw new AssertionError("GPU privilege");
        if(result.get("android.privileged_gpu_control").source()!=Capability.Source.POLICY)
            throw new AssertionError("Restriction source");
        boolean immutable=false;
        try{result.clear();}catch(UnsupportedOperationException expected){immutable=true;}
        if(!immutable)throw new AssertionError("Host result must be immutable");
        System.out.println("ANDROID UNIVERSAL ADAPTER MAPPING (JDK STUB): PASS");
    }
}

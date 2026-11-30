package com.postlain.kl7gpusystem.experience;

import com.postlain.kl7gpusystem.lingua.LinguaRuntime;
import com.postlain.kl7gpusystem.prism.PrismRuntime;
import com.postlain.platform.PlatformPorts;
import java.util.Objects;

/** Live adapters over the existing language/theme engines; no Android imports. */
public final class UniversalExperienceAdapters {
    private UniversalExperienceAdapters() {}

    public static PlatformPorts.Localization localization(LinguaRuntime runtime) {
        Objects.requireNonNull(runtime, "lingua");
        return () -> PlatformPorts.Result.available(runtime.selected());
    }

    public static PlatformPorts.Theme theme(PrismRuntime runtime) {
        Objects.requireNonNull(runtime, "prism");
        return () -> PlatformPorts.Result.available(runtime.snapshot().id);
    }
}

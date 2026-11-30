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
        return new PlatformPorts.Localization() {
            @Override public PlatformPorts.Result<String> languageTag() {
                return PlatformPorts.Result.available(runtime.selected());
            }
            @Override public PlatformPorts.Result<Long> revision() {
                return PlatformPorts.Result.available(runtime.revision());
            }
        };
    }

    public static PlatformPorts.Theme theme(PrismRuntime runtime) {
        Objects.requireNonNull(runtime, "prism");
        return new PlatformPorts.Theme() {
            @Override public PlatformPorts.Result<String> themeId() {
                return PlatformPorts.Result.available(runtime.snapshot().id);
            }
            @Override public PlatformPorts.Result<Long> revision() {
                return PlatformPorts.Result.available(runtime.revision());
            }
        };
    }
}

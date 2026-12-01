package com.postlain.kl7gpusystem;
import java.util.EnumSet;
public final class BigUpdateRuntimeTest {
    static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
    public static void main(String[] args) {
        GtaRuntimeProfile kl7 = GtaRuntimeProfile.forDevice("TECNO", "KL7", GtaRuntimeProfile.Mode.ADAPTIVE);
        check(kl7.mode == GtaRuntimeProfile.Mode.PERFORMANCE, "KL7 prioritizes frame rate");
        check(kl7.width == 960 && kl7.height == 540 && kl7.renderScalePercent == 75, "KL7 baseline");
        check(GtaRuntimeProfile.forDevice("OTHER", "KL7", null).deviceKey.equals("GENERIC_ARM64"), "No GPU misidentification");
        check(GtaRuntimeProfile.forDevice("TECNO", "KL7", GtaRuntimeProfile.Mode.CUSTOM).quality.equals("USER"), "Custom mode");
        GtaRuntimeProfile custom = GtaRuntimeProfile.customized(
            GtaRuntimeProfile.forDevice("TECNO", "KL7", GtaRuntimeProfile.Mode.CUSTOM), 0, 50, 45);
        check(custom.width == 640 && custom.height == 360 && custom.targetFps == 45, "Custom hints validated");
        check(GtaRuntimeProfile.forDeviceIdentifiers("TECNO","TECNO KL7","kl7","TECNO-KL7",
            GtaRuntimeProfile.Mode.ADAPTIVE).deviceKey.equals("TECNO_KL7"),
            "TECNO KL7 aliases");
        check(GtaRuntimeProfile.forDeviceIdentifiers("TECNO MOBILE","Spark 30 Pro","KL7","KL7",
            GtaRuntimeProfile.Mode.ADAPTIVE).deviceKey.equals("TECNO_KL7"),
            "KL7 board identifier");
        check(GtaRuntimeProfile.forDeviceIdentifiers("OTHER","KL7","KL7","KL7",
            GtaRuntimeProfile.Mode.ADAPTIVE).deviceKey.equals("GENERIC_ARM64"),
            "Avoid matching unrelated device");
        final long now = 1_800_000_000_000L;
        RuntimeDriverQualification.Evidence complete = new RuntimeDriverQualification.Evidence(
            "0x90930010", "GTAV_LEGACY_TEST", "PANVK_TEST", "a".repeat(64),
            true, now + 3600000, EnumSet.allOf(RuntimeDriverQualification.Gate.class));
        check(RuntimeDriverQualification.select("0x90930010", "GTAV_LEGACY_TEST", null, now)
            == RuntimeDriverQualification.Driver.STOCK_ANDROID_VULKAN, "No invented qualification");
        check(RuntimeDriverQualification.select("0x90930010", "GTAV_LEGACY_TEST", complete, now)
            == RuntimeDriverQualification.Driver.PANVK_KL7, "Evidence can qualify exact device");
        check(RuntimeDriverQualification.select("0x90930010", "GTAV_DIFFERENT", complete, now)
            == RuntimeDriverQualification.Driver.STOCK_ANDROID_VULKAN, "Game build mismatch");
        check(RuntimeDriverQualification.select("0x90930010", "GTAV_LEGACY_TEST", complete, now + 7200000)
            == RuntimeDriverQualification.Driver.STOCK_ANDROID_VULKAN, "Expired evidence");
        check(RuntimeDriverQualification.select("0x90930011", "GTAV_LEGACY_TEST", complete, now)
            == RuntimeDriverQualification.Driver.STOCK_ANDROID_VULKAN, "Different GPU rejected");
        RuntimeDriverQualification.Evidence partial = new RuntimeDriverQualification.Evidence(
            "0x90930010", "GTAV_LEGACY_TEST", "PANVK_TEST", "a".repeat(64),
            true, now + 3600000, EnumSet.of(RuntimeDriverQualification.Gate.LOAD));
        check(RuntimeDriverQualification.select("0x90930010", "GTAV_LEGACY_TEST", partial, now)
            == RuntimeDriverQualification.Driver.STOCK_ANDROID_VULKAN, "Load PASS is not gameplay PASS");
        System.out.println("POSTLAIN BIG UPDATE: KL7 profiles and fail-closed GPU qualification PASS");
    }
}

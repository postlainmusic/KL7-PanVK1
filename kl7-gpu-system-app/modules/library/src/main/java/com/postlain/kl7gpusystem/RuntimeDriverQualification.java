package com.postlain.kl7gpusystem;

import java.util.EnumSet;
import java.util.Set;

/** Fail-closed driver gate. Build artifacts alone never qualify a GTA V driver. */
final class RuntimeDriverQualification {
    enum Gate { LOAD, DEVICE, PRESENT, TEXTURES, SHADERS, SCENE, GAMEPLAY, ENDURANCE }
    enum Driver { STOCK_ANDROID_VULKAN, PANVK_KL7 }
    static final String KL7_GPU_ID = "0x90930010";

    static final class Evidence {
        final String gpuId, gameBuild, driverBuild, sha256;
        final boolean signatureVerified;
        final long expiresAtMillis;
        final EnumSet<Gate> passed;
        Evidence(String gpuId, String gameBuild, String driverBuild, String sha256,
                 boolean signatureVerified, long expiresAtMillis, Set<Gate> passed) {
            this.gpuId = gpuId;
            this.gameBuild = gameBuild;
            this.driverBuild = driverBuild;
            this.sha256 = sha256;
            this.signatureVerified = signatureVerified;
            this.expiresAtMillis = expiresAtMillis;
            this.passed = passed == null || passed.isEmpty()
                ? EnumSet.noneOf(Gate.class) : EnumSet.copyOf(passed);
        }
        boolean qualifies(String gpu, String build, long now) {
            return signatureVerified && KL7_GPU_ID.equalsIgnoreCase(gpu) &&
                KL7_GPU_ID.equalsIgnoreCase(gpuId) && nonempty(gameBuild) &&
                gameBuild.equals(build) && nonempty(driverBuild) && validSha(sha256) &&
                expiresAtMillis > now && passed.containsAll(EnumSet.allOf(Gate.class));
        }
    }

    private static boolean nonempty(String s) { return s != null && !s.trim().isEmpty(); }
    private static boolean validSha(String s) {
        return s != null && s.matches("[a-fA-F0-9]{64}");
    }
    static Driver select(String gpuId, String gameBuild, Evidence panvk, long now) {
        if (panvk != null && panvk.qualifies(gpuId, gameBuild, now)) return Driver.PANVK_KL7;
        return Driver.STOCK_ANDROID_VULKAN;
    }
    static String releaseStatus(String gpuId, String build, Evidence evidence, long now) {
        if (evidence == null) return "PANVK_UNQUALIFIED_NO_DEVICE_EVIDENCE";
        if (!evidence.qualifies(gpuId, build, now)) return "PANVK_UNQUALIFIED_OR_STALE";
        return "PANVK_QUALIFIED_FOR_EXACT_GAME_AND_GPU";
    }
}

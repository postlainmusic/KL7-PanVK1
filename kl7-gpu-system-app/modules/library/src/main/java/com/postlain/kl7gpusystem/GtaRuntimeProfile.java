package com.postlain.kl7gpusystem;

import java.util.Locale;

/** Immutable, device-aware GTA V launch hints. These are not proof that a game runs. */
final class GtaRuntimeProfile {
    enum Mode { ADAPTIVE, PERFORMANCE, QUALITY, CUSTOM }
    static final int REVISION = 1;
    final Mode mode;
    final int width, height, renderScalePercent, targetFps;
    final String quality, deviceKey;

    private GtaRuntimeProfile(Mode mode, int width, int height,
                              int scale, int fps, String quality, String key) {
        if (width < 320 || height < 240 || scale < 50 || scale > 100 || fps < 15 || fps > 120)
            throw new IllegalArgumentException("Invalid GTA runtime hints");
        this.mode = mode;
        this.width = width;
        this.height = height;
        this.renderScalePercent = scale;
        this.targetFps = fps;
        this.quality = quality;
        this.deviceKey = key;
    }

    static GtaRuntimeProfile forAndroid(Mode requested) {
        return forDeviceIdentifiers(
            android.os.Build.MANUFACTURER,android.os.Build.MODEL,
            android.os.Build.DEVICE,android.os.Build.PRODUCT,requested);
    }

    static GtaRuntimeProfile forDeviceIdentifiers(String manufacturer,String model,
                                                  String device,String product,Mode requested) {
        String maker=manufacturer==null?"":manufacturer.trim().toUpperCase(Locale.ROOT);
        String m=model==null?"":model.trim().toUpperCase(Locale.ROOT);
        String d=device==null?"":device.trim().toUpperCase(Locale.ROOT);
        String p=product==null?"":product.trim().toUpperCase(Locale.ROOT);
        boolean tecno=maker.contains("TECNO")||m.startsWith("TECNO ")||p.startsWith("TECNO");
        boolean kl7=m.equals("KL7")||m.equals("TECNO KL7")||m.startsWith("KL7 ")||
            d.equals("KL7")||p.equals("KL7")||p.startsWith("KL7_");
        if(tecno&&kl7)return forDevice("TECNO","KL7",requested);
        return forDevice(manufacturer,model,requested);
    }

    static GtaRuntimeProfile forDevice(String manufacturer, String model, Mode requested) {
        Mode mode = requested == null ? Mode.ADAPTIVE : requested;
        String maker = manufacturer == null ? "" : manufacturer.trim().toUpperCase(Locale.ROOT);
        String device = model == null ? "" : model.trim().toUpperCase(Locale.ROOT);
        boolean kl7 = maker.contains("TECNO") && (device.equals("KL7") || device.startsWith("KL7 "));
        if (kl7) {
            if (mode == Mode.QUALITY) return new GtaRuntimeProfile(mode, 1280, 720, 75, 30, "LOW", "TECNO_KL7");
            if (mode == Mode.CUSTOM) return new GtaRuntimeProfile(mode, 960, 540, 100, 30, "USER", "TECNO_KL7");
            return new GtaRuntimeProfile(Mode.PERFORMANCE, 960, 540, 75, 30, "LOW", "TECNO_KL7");
        }
        if (mode == Mode.QUALITY) return new GtaRuntimeProfile(mode, 1280, 720, 100, 30, "MEDIUM", "GENERIC_ARM64");
        if (mode == Mode.PERFORMANCE) return new GtaRuntimeProfile(mode, 960, 540, 75, 30, "LOW", "GENERIC_ARM64");
        if (mode == Mode.CUSTOM) return new GtaRuntimeProfile(mode, 960, 540, 100, 30, "USER", "GENERIC_ARM64");
        return new GtaRuntimeProfile(mode, 960, 540, 100, 30, "AUTO", "GENERIC_ARM64");
    }

    static GtaRuntimeProfile customized(GtaRuntimeProfile base, int resolutionPreset,
                                        int renderScale, int fps) {
        if (base == null || base.mode != Mode.CUSTOM)
            throw new IllegalArgumentException("Custom profile required");
        final int[] widths = { 640, 854, 960, 1280 };
        final int[] heights = { 360, 480, 540, 720 };
        if (resolutionPreset < 0 || resolutionPreset >= widths.length)
            throw new IllegalArgumentException("Unknown resolution preset");
        return new GtaRuntimeProfile(Mode.CUSTOM, widths[resolutionPreset],
            heights[resolutionPreset], renderScale, fps, "USER", base.deviceKey);
    }

    String summary() {
        return deviceKey + " / " + mode + " / " + width + "x" + height + " @ " +
            renderScalePercent + "% / target " + targetFps + " fps / " + quality +
            " (runtime must report applied values)";
    }
}

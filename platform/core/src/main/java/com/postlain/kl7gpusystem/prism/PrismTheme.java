package com.postlain.kl7gpusystem.prism;

/** Immutable, platform-neutral appearance contract. No Android or executable assets. */
public final class PrismTheme {
    public static final int SCHEMA = 1;
    public static final String DEFAULT_ID = "postlain.default";
    public final String id, fontFamily, lightFontFamily, mediumFontFamily;
    public final int background, text, muted, accent;
    public final boolean motion, sounds;
    public PrismTheme(String id, int background, int text, int muted, int accent,
                      String fontFamily, String lightFontFamily, String mediumFontFamily,
                      boolean motion, boolean sounds) {
        if(!com.postlain.foundation.PortableAppearance.themeIdValid(id)) throw new IllegalArgumentException("theme id");
        if(fontFamily==null || lightFontFamily==null || mediumFontFamily==null)
            throw new IllegalArgumentException("font");
        this.id=id; this.background=background; this.text=text; this.muted=muted; this.accent=accent;
        this.fontFamily=fontFamily; this.lightFontFamily=lightFontFamily; this.mediumFontFamily=mediumFontFamily;
        this.motion=motion; this.sounds=sounds;
    }
    public static PrismTheme defaults() {
        com.postlain.foundation.PortableThemeDefaults.Value base =
            com.postlain.foundation.PortableThemeDefaults.value();
        return new PrismTheme(base.getId(),base.getBackground(),base.getText(),
            base.getMuted(),base.getAccent(),base.getFont(),base.getLightFont(),
            base.getMediumFont(),base.getMotion(),base.getSounds());
    }
    /** Compatibility adapter for legacy shared semantic colors, not arbitrary artwork colors. */
    public int resolveLegacyColor(int color) {
        return com.postlain.foundation.PortableAppearance.resolveLegacyColor(
            color,background,text,muted,accent);
    }
}

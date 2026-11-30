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
        if(id==null || !id.matches("[a-z0-9._-]{1,64}")) throw new IllegalArgumentException("theme id");
        if(fontFamily==null || lightFontFamily==null || mediumFontFamily==null)
            throw new IllegalArgumentException("font");
        this.id=id; this.background=background; this.text=text; this.muted=muted; this.accent=accent;
        this.fontFamily=fontFamily; this.lightFontFamily=lightFontFamily; this.mediumFontFamily=mediumFontFamily;
        this.motion=motion; this.sounds=sounds;
    }
    public static PrismTheme defaults() {
        return new PrismTheme(DEFAULT_ID,0xff03060c,0xfff2f6fc,0xff97a4b7,0xff7ebeff,
            "sans-serif","sans-serif-light","sans-serif-medium",true,true);
    }
    /** Compatibility adapter for legacy shared semantic colors, not arbitrary artwork colors. */
    public int resolveLegacyColor(int color) {
        switch(color) {
            case 0xff03060c: return background;
            case 0xfff2f6fc: return text;
            case 0xff97a4b7: return muted;
            case 0xff7ebeff: return accent;
            default: return color;
        }
    }
}

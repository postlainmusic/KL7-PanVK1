package com.postlain.experience;

/** Shared cinematic composition; platform renderers own drawing and decoding. */
public final class ExperienceScene {
    private ExperienceScene() {}
    public static int[] horizontalShade() { return com.postlain.foundation.PortableSceneDefaults.horizontalShade(); }
    public static int[] bottomShade() { return com.postlain.foundation.PortableSceneDefaults.bottomShade(); }
    public static final int HERO_LEFT = 125, HERO_TOP = 245, HERO_TITLE_SIZE = 76;
    public static final int RAIL_BOTTOM = 116, RAIL_HEIGHT = 405;
}

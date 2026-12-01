package com.postlain.experience;

/** Shared cinematic composition; platform renderers own drawing and decoding. */
public final class ExperienceScene {
    private ExperienceScene() {}
    public static int[] horizontalShade() { return new int[]{0xe3060d1b,0xa50a1630,0x1006101e}; }
    public static int[] bottomShade() { return new int[]{0xe6070a19,0x50122036,0x000a1020}; }
    public static final int HERO_LEFT = 125, HERO_TOP = 245, HERO_TITLE_SIZE = 76;
    public static final int RAIL_BOTTOM = 116, RAIL_HEIGHT = 405;
}

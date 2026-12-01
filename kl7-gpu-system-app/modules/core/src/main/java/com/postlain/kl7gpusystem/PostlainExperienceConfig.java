package com.postlain.kl7gpusystem;

import com.postlain.experience.ExperienceScene;
import com.postlain.experience.ExperienceTokens;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONObject;

/** Bounded data-only geometry consumed by the native Android console renderer. */
final class PostlainExperienceConfig {
    static final PostlainExperienceConfig DEFAULT = new PostlainExperienceConfig(
        ExperienceTokens.NAV_PADDING, ExperienceTokens.NAV_TEXT_SIZE,
        ExperienceTokens.NAV_UNDERLINE, ExperienceTokens.NAV_UNDERLINE_HEIGHT,
        ExperienceScene.HERO_LEFT, ExperienceScene.HERO_TOP, ExperienceScene.HERO_TITLE_SIZE,
        ExperienceScene.RAIL_BOTTOM, ExperienceScene.RAIL_HEIGHT);

    final int navPadding, navTextSize, navUnderlineWidth, navUnderlineHeight;
    final int homeHeroLeft, homeHeroTop, homeHeroTitleSize, homeRailBottom, homeRailHeight;

    private PostlainExperienceConfig(int padding, int text, int underline, int underlineHeight,
                                     int left, int top, int title, int railBottom, int railHeight) {
        navPadding = padding;
        navTextSize = text;
        navUnderlineWidth = underline;
        navUnderlineHeight = underlineHeight;
        homeHeroLeft = left;
        homeHeroTop = top;
        homeHeroTitleSize = title;
        homeRailBottom = railBottom;
        homeRailHeight = railHeight;
    }

    private static void only(JSONObject object, String... names) {
        if (object == null || object.length() != names.length)
            throw new IllegalArgumentException("Experience fields mismatch");
        Set<String> allowed = new HashSet<>();
        java.util.Collections.addAll(allowed, names);
        java.util.Iterator<String> keys = object.keys();
        while (keys.hasNext())
            if (!allowed.contains(keys.next())) throw new IllegalArgumentException("Unknown Experience field");
    }

    private static int dimension(JSONObject object, String key, int min, int max) throws Exception {
        Object raw = object.get(key);
        if (!(raw instanceof Integer) && !(raw instanceof Long))
            throw new IllegalArgumentException("Invalid Experience dimension type: " + key);
        long value = ((Number) raw).longValue();
        if (value < min || value > max)
            throw new IllegalArgumentException("Invalid Experience dimension range: " + key);
        return (int) value;
    }

    static PostlainExperienceConfig from(JSONObject source) throws Exception {
        only(source, "schema", "id", "minEngineApi", "navigation", "home");
        if (dimension(source, "schema", 1, 1) != 1
                || !"postlain.experience.default".equals(source.getString("id"))
                || dimension(source, "minEngineApi", 1, 1) != 1)
            throw new IllegalArgumentException("Experience engine mismatch");
        JSONObject nav = source.getJSONObject("navigation");
        JSONObject home = source.getJSONObject("home");
        only(nav, "padding", "textSize", "underlineWidth", "underlineHeight");
        only(home, "heroLeft", "heroTop", "heroTitleSize", "railBottom", "railHeight");
        return new PostlainExperienceConfig(
            dimension(nav, "padding", 12, 72),
            dimension(nav, "textSize", 16, 40),
            dimension(nav, "underlineWidth", 8, 120),
            dimension(nav, "underlineHeight", 1, 10),
            dimension(home, "heroLeft", 0, 600),
            dimension(home, "heroTop", 0, 600),
            dimension(home, "heroTitleSize", 24, 128),
            dimension(home, "railBottom", 0, 400),
            dimension(home, "railHeight", 180, 720));
    }
}

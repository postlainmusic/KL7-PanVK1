package com.postlain.kl7gpusystem

import com.postlain.experience.ExperienceScene
import com.postlain.experience.ExperienceTokens
import com.postlain.foundation.PortableCorePolicy
import org.json.JSONObject

/** Immutable, validated experience dimensions; no Cinema runtime behavior. */
class PostlainExperienceConfig private constructor(
    @JvmField val navPadding: Int,
    @JvmField val navTextSize: Int,
    @JvmField val navUnderlineWidth: Int,
    @JvmField val navUnderlineHeight: Int,
    @JvmField val homeHeroLeft: Int,
    @JvmField val homeHeroTop: Int,
    @JvmField val homeHeroTitleSize: Int,
    @JvmField val homeRailBottom: Int,
    @JvmField val homeRailHeight: Int,
    @JvmField val homeRailStart: Int,
    @JvmField val homeRailTail: Int,
    @JvmField val homeRailTopPadding: Int,
    @JvmField val homeRailBottomPadding: Int,
    @JvmField val homeRailStep: Int,
    @JvmField val libraryPaddingLeft: Int,
    @JvmField val libraryPaddingTop: Int,
    @JvmField val libraryPaddingRight: Int,
    @JvmField val libraryPaddingBottom: Int,
    @JvmField val libraryHeaderHeight: Int,
    @JvmField val libraryFilterHeight: Int,
    @JvmField val libraryFilterBottomMargin: Int,
    @JvmField val systemPaddingLeft: Int,
    @JvmField val systemPaddingTop: Int,
    @JvmField val systemPaddingRight: Int,
    @JvmField val systemPaddingBottom: Int,
    @JvmField val systemLeftWeight: Int,
    @JvmField val systemRightWeight: Int,
    @JvmField val systemDividerLeft: Int,
    @JvmField val systemDividerRight: Int,
    @JvmField val cinemaPaddingLeft: Int,
    @JvmField val cinemaPaddingTop: Int,
    @JvmField val cinemaPaddingRight: Int,
    @JvmField val cinemaPaddingBottom: Int,
    @JvmField val cinemaSidebarCollapsed: Int,
    @JvmField val cinemaSidebarExpanded: Int,
    @JvmField val cinemaContentPaddingLeft: Int,
    @JvmField val cinemaContentPaddingRight: Int
) {
    companion object {
        @JvmField val DEFAULT = PostlainExperienceConfig(ExperienceTokens.NAV_PADDING, ExperienceTokens.NAV_TEXT_SIZE, ExperienceTokens.NAV_UNDERLINE, ExperienceTokens.NAV_UNDERLINE_HEIGHT, ExperienceScene.HERO_LEFT, ExperienceScene.HERO_TOP, ExperienceScene.HERO_TITLE_SIZE, ExperienceScene.RAIL_BOTTOM, ExperienceScene.RAIL_HEIGHT, 104, 120, 62, 58, 490, 92, 118, 92, 94, 103, 105, 21, 92, 148, 110, 112, 88, 172, 24, 40, 27, 109, 40, 82, 88, 255, 17, 3)

        private fun only(obj: JSONObject, vararg names: String) {
            require(obj.length() == names.size && obj.keys().asSequence().toSet() == names.toSet()) {
                "Experience fields mismatch"
            }
        }
        private fun dimension(obj: JSONObject, key: String, min: Int, max: Int): Int {
            val raw = obj.get(key)
            require(raw is Int || raw is Long) { "Invalid Experience dimension type: $key" }
            val value = (raw as Number).toLong()
            require(value in min.toLong()..max.toLong()) { "Invalid Experience dimension range: $key" }
            return value.toInt()
        }
        @JvmStatic fun from(source: JSONObject): PostlainExperienceConfig {
            only(source, "schema", "id", "minEngineApi", "navigation", "home", "library", "system", "cinema")
            require(source.getString("id") == "postlain.experience.default") { "Experience identity mismatch" }
            PortableCorePolicy.requireExperienceCompatibility(
                dimension(source, "schema", 1, 1), dimension(source, "minEngineApi", 1, 1), 1
            )
            val nav = source.getJSONObject("navigation")
            only(nav, "padding", "textSize", "underlineWidth", "underlineHeight")
            val home = source.getJSONObject("home")
            only(home, "heroLeft", "heroTop", "heroTitleSize", "railBottom", "railHeight", "railStart", "railTail", "railTopPadding", "railBottomPadding", "railStep")
            val library = source.getJSONObject("library")
            only(library, "paddingLeft", "paddingTop", "paddingRight", "paddingBottom", "headerHeight", "filterHeight", "filterBottomMargin")
            val system = source.getJSONObject("system")
            only(system, "paddingLeft", "paddingTop", "paddingRight", "paddingBottom", "leftWeight", "rightWeight", "dividerLeft", "dividerRight")
            val cinema = source.getJSONObject("cinema")
            only(cinema, "paddingLeft", "paddingTop", "paddingRight", "paddingBottom", "sidebarCollapsed", "sidebarExpanded", "contentPaddingLeft", "contentPaddingRight")
            return PostlainExperienceConfig(
                dimension(nav, "padding", 12, 72),
                dimension(nav, "textSize", 16, 40),
                dimension(nav, "underlineWidth", 8, 120),
                dimension(nav, "underlineHeight", 1, 10),
                dimension(home, "heroLeft", 0, 600),
                dimension(home, "heroTop", 0, 600),
                dimension(home, "heroTitleSize", 24, 128),
                dimension(home, "railBottom", 0, 400),
                dimension(home, "railHeight", 180, 720),
                dimension(home, "railStart", 20, 220),
                dimension(home, "railTail", 20, 250),
                dimension(home, "railTopPadding", 0, 140),
                dimension(home, "railBottomPadding", 0, 140),
                dimension(home, "railStep", 300, 650),
                dimension(library, "paddingLeft", 24, 200),
                dimension(library, "paddingTop", 48, 230),
                dimension(library, "paddingRight", 24, 200),
                dimension(library, "paddingBottom", 24, 180),
                dimension(library, "headerHeight", 60, 165),
                dimension(library, "filterHeight", 60, 165),
                dimension(library, "filterBottomMargin", 0, 65),
                dimension(system, "paddingLeft", 24, 200),
                dimension(system, "paddingTop", 80, 250),
                dimension(system, "paddingRight", 24, 220),
                dimension(system, "paddingBottom", 24, 180),
                dimension(system, "leftWeight", 40, 150),
                dimension(system, "rightWeight", 100, 300),
                dimension(system, "dividerLeft", 0, 75),
                dimension(system, "dividerRight", 0, 85),
                dimension(cinema, "paddingLeft", 0, 120),
                dimension(cinema, "paddingTop", 70, 220),
                dimension(cinema, "paddingRight", 0, 120),
                dimension(cinema, "paddingBottom", 30, 160),
                dimension(cinema, "sidebarCollapsed", 60, 130),
                dimension(cinema, "sidebarExpanded", 170, 350),
                dimension(cinema, "contentPaddingLeft", 0, 70),
                dimension(cinema, "contentPaddingRight", 0, 60)
            )
        }
    }
}

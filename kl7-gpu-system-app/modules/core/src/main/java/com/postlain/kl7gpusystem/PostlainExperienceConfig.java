package com.postlain.kl7gpusystem;

import com.postlain.experience.ExperienceScene;
import com.postlain.experience.ExperienceTokens;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONObject;

final class PostlainExperienceConfig {
    static final PostlainExperienceConfig DEFAULT = new PostlainExperienceConfig(
        ExperienceTokens.NAV_PADDING, ExperienceTokens.NAV_TEXT_SIZE,
        ExperienceTokens.NAV_UNDERLINE, ExperienceTokens.NAV_UNDERLINE_HEIGHT,
        ExperienceScene.HERO_LEFT, ExperienceScene.HERO_TOP, ExperienceScene.HERO_TITLE_SIZE,
        ExperienceScene.RAIL_BOTTOM, ExperienceScene.RAIL_HEIGHT,
        104,120,62,58,490,
        92,118,92,94,103,105,21,
        92,148,110,112,88,172,24,40,
        27,109,40,82,88,255,17,3);

    final int navPadding,navTextSize,navUnderlineWidth,navUnderlineHeight;
    final int homeHeroLeft,homeHeroTop,homeHeroTitleSize,homeRailBottom,homeRailHeight;
    final int homeRailStart,homeRailTail,homeRailTopPadding,homeRailBottomPadding,homeRailStep;
    final int libraryPaddingLeft,libraryPaddingTop,libraryPaddingRight,libraryPaddingBottom;
    final int libraryHeaderHeight,libraryFilterHeight,libraryFilterBottomMargin;
    final int systemPaddingLeft,systemPaddingTop,systemPaddingRight,systemPaddingBottom;
    final int systemLeftWeight,systemRightWeight,systemDividerLeft,systemDividerRight;
    final int cinemaPaddingLeft,cinemaPaddingTop,cinemaPaddingRight,cinemaPaddingBottom;
    final int cinemaSidebarCollapsed,cinemaSidebarExpanded,cinemaContentPaddingLeft,cinemaContentPaddingRight;

    private PostlainExperienceConfig(
        int navPadding,int navTextSize,int navUnderlineWidth,int navUnderlineHeight,
        int homeHeroLeft,int homeHeroTop,int homeHeroTitleSize,int homeRailBottom,int homeRailHeight,
        int homeRailStart,int homeRailTail,int homeRailTopPadding,int homeRailBottomPadding,int homeRailStep,
        int libraryPaddingLeft,int libraryPaddingTop,int libraryPaddingRight,int libraryPaddingBottom,
        int libraryHeaderHeight,int libraryFilterHeight,int libraryFilterBottomMargin,
        int systemPaddingLeft,int systemPaddingTop,int systemPaddingRight,int systemPaddingBottom,
        int systemLeftWeight,int systemRightWeight,int systemDividerLeft,int systemDividerRight,
        int cinemaPaddingLeft,int cinemaPaddingTop,int cinemaPaddingRight,int cinemaPaddingBottom,
        int cinemaSidebarCollapsed,int cinemaSidebarExpanded,int cinemaContentPaddingLeft,int cinemaContentPaddingRight){
        this.navPadding=navPadding;this.navTextSize=navTextSize;
        this.navUnderlineWidth=navUnderlineWidth;this.navUnderlineHeight=navUnderlineHeight;
        this.homeHeroLeft=homeHeroLeft;this.homeHeroTop=homeHeroTop;
        this.homeHeroTitleSize=homeHeroTitleSize;this.homeRailBottom=homeRailBottom;
        this.homeRailHeight=homeRailHeight;this.homeRailStart=homeRailStart;
        this.homeRailTail=homeRailTail;this.homeRailTopPadding=homeRailTopPadding;
        this.homeRailBottomPadding=homeRailBottomPadding;this.homeRailStep=homeRailStep;
        this.libraryPaddingLeft=libraryPaddingLeft;this.libraryPaddingTop=libraryPaddingTop;
        this.libraryPaddingRight=libraryPaddingRight;this.libraryPaddingBottom=libraryPaddingBottom;
        this.libraryHeaderHeight=libraryHeaderHeight;this.libraryFilterHeight=libraryFilterHeight;
        this.libraryFilterBottomMargin=libraryFilterBottomMargin;
        this.systemPaddingLeft=systemPaddingLeft;this.systemPaddingTop=systemPaddingTop;
        this.systemPaddingRight=systemPaddingRight;this.systemPaddingBottom=systemPaddingBottom;
        this.systemLeftWeight=systemLeftWeight;this.systemRightWeight=systemRightWeight;
        this.systemDividerLeft=systemDividerLeft;this.systemDividerRight=systemDividerRight;
        this.cinemaPaddingLeft=cinemaPaddingLeft;this.cinemaPaddingTop=cinemaPaddingTop;
        this.cinemaPaddingRight=cinemaPaddingRight;this.cinemaPaddingBottom=cinemaPaddingBottom;
        this.cinemaSidebarCollapsed=cinemaSidebarCollapsed;
        this.cinemaSidebarExpanded=cinemaSidebarExpanded;
        this.cinemaContentPaddingLeft=cinemaContentPaddingLeft;
        this.cinemaContentPaddingRight=cinemaContentPaddingRight;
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
        only(source,"schema","id","minEngineApi","navigation","home","library","system","cinema");
        if(!"postlain.experience.default".equals(source.getString("id")))
            throw new IllegalArgumentException("Experience identity mismatch");
        com.postlain.foundation.PortableCorePolicy.requireExperienceCompatibility(
            dimension(source,"schema",1,1), dimension(source,"minEngineApi",1,1), 1);
        JSONObject nav=source.getJSONObject("navigation");
        JSONObject home=source.getJSONObject("home");
        JSONObject library=source.getJSONObject("library");
        JSONObject system=source.getJSONObject("system");
        JSONObject cinema=source.getJSONObject("cinema");
        only(nav,"padding","textSize","underlineWidth","underlineHeight");
        only(home,"heroLeft","heroTop","heroTitleSize","railBottom","railHeight",
             "railStart","railTail","railTopPadding","railBottomPadding","railStep");
        only(library,"paddingLeft","paddingTop","paddingRight","paddingBottom",
             "headerHeight","filterHeight","filterBottomMargin");
        only(system,"paddingLeft","paddingTop","paddingRight","paddingBottom",
             "leftWeight","rightWeight","dividerLeft","dividerRight");
        only(cinema,"paddingLeft","paddingTop","paddingRight","paddingBottom",
             "sidebarCollapsed","sidebarExpanded","contentPaddingLeft","contentPaddingRight");
        return new PostlainExperienceConfig(
            dimension(nav,"padding",12,72),dimension(nav,"textSize",16,40),
            dimension(nav,"underlineWidth",8,120),dimension(nav,"underlineHeight",1,10),
            dimension(home,"heroLeft",0,600),dimension(home,"heroTop",0,600),
            dimension(home,"heroTitleSize",24,128),dimension(home,"railBottom",0,400),
            dimension(home,"railHeight",180,720),dimension(home,"railStart",20,220),
            dimension(home,"railTail",20,250),dimension(home,"railTopPadding",0,140),
            dimension(home,"railBottomPadding",0,140),dimension(home,"railStep",300,650),
            dimension(library,"paddingLeft",24,200),dimension(library,"paddingTop",48,230),
            dimension(library,"paddingRight",24,200),dimension(library,"paddingBottom",24,180),
            dimension(library,"headerHeight",60,165),dimension(library,"filterHeight",60,165),
            dimension(library,"filterBottomMargin",0,65),
            dimension(system,"paddingLeft",24,200),dimension(system,"paddingTop",80,250),
            dimension(system,"paddingRight",24,220),dimension(system,"paddingBottom",24,180),
            dimension(system,"leftWeight",40,150),dimension(system,"rightWeight",100,300),
            dimension(system,"dividerLeft",0,75),dimension(system,"dividerRight",0,85),
            dimension(cinema,"paddingLeft",0,120),dimension(cinema,"paddingTop",70,220),
            dimension(cinema,"paddingRight",0,120),dimension(cinema,"paddingBottom",30,160),
            dimension(cinema,"sidebarCollapsed",60,130),dimension(cinema,"sidebarExpanded",170,350),
            dimension(cinema,"contentPaddingLeft",0,70),dimension(cinema,"contentPaddingRight",0,60));
    }
}

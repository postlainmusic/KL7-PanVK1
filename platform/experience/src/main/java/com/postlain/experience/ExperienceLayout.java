package com.postlain.experience;

/** Java geometry ABI: all layout math is owned by portable Kotlin commonMain. */
public final class ExperienceLayout {
    private ExperienceLayout() {}
    public static int px(double reference,double scale) {
        return com.postlain.foundation.PortableExperience.px(reference,scale);
    }
    public static int navPadding(double scale){return px(ExperienceTokens.NAV_PADDING,scale);}
    public static int navGap(double scale){return px(ExperienceTokens.NAV_GAP,scale);}
    public static int navUnderline(double scale){return px(ExperienceTokens.NAV_UNDERLINE,scale);}
    public static int navUnderlineHeight(double scale){return px(ExperienceTokens.NAV_UNDERLINE_HEIGHT,scale);}
    public static int navTextSize(double scale){return px(ExperienceTokens.NAV_TEXT_SIZE,scale);}
    public static final class Gallery {
        public final int columns,cellWidth,artworkHeight,gap;
        Gallery(int columns,int cellWidth,int artworkHeight,int gap){
            this.columns=columns;this.cellWidth=cellWidth;this.artworkHeight=artworkHeight;this.gap=gap;
        }
    }
    public static Gallery gallery(int viewportWidth,double scale) {
        com.postlain.foundation.PortableGallery result=com.postlain.foundation.PortableExperience.gallery(
            viewportWidth,scale,ExperienceTokens.GALLERY_MIN_WIDTH,ExperienceTokens.GALLERY_GAP,
            ExperienceTokens.GALLERY_MAX_COLUMNS,ExperienceTokens.GALLERY_ASPECT);
        return new Gallery(result.getColumns(),result.getCellWidth(),result.getArtworkHeight(),result.getGap());
    }
}

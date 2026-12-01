package com.postlain.experience;

/** Platform-neutral geometry. Native renderers supply their own logical viewport scale. */
public final class ExperienceLayout {
    private ExperienceLayout() {}
    public static int px(double reference, double scale) {
        if (!Double.isFinite(scale) || scale <= 0) throw new IllegalArgumentException("Invalid scale");
        return Math.max(1, (int) Math.round(reference * scale));
    }
    public static int navPadding(double scale) { return px(ExperienceTokens.NAV_PADDING, scale); }
    public static int navGap(double scale) { return px(ExperienceTokens.NAV_GAP, scale); }
    public static int navUnderline(double scale) { return px(ExperienceTokens.NAV_UNDERLINE, scale); }
    public static int navUnderlineHeight(double scale) { return px(ExperienceTokens.NAV_UNDERLINE_HEIGHT, scale); }
    public static int navTextSize(double scale) { return px(ExperienceTokens.NAV_TEXT_SIZE, scale); }
    public static final class Gallery {
        public final int columns, cellWidth, artworkHeight, gap;
        Gallery(int columns, int cellWidth, int artworkHeight, int gap) {
            this.columns = columns; this.cellWidth = cellWidth;
            this.artworkHeight = artworkHeight; this.gap = gap;
        }
    }
    public static Gallery gallery(int viewportWidth, double scale) {
        if (viewportWidth <= 0) throw new IllegalArgumentException("Invalid viewport");
        int gap = Math.min(px(ExperienceTokens.GALLERY_GAP, scale), Math.max(0, viewportWidth - 1));
        int minimum = px(ExperienceTokens.GALLERY_MIN_WIDTH, scale);
        int columns = Math.max(1, Math.min(ExperienceTokens.GALLERY_MAX_COLUMNS, viewportWidth / (minimum + gap)));
        int width = Math.max(1, viewportWidth / columns - gap);
        return new Gallery(columns, width, Math.max(1, (int) Math.round(width * ExperienceTokens.GALLERY_ASPECT)), gap);
    }
}

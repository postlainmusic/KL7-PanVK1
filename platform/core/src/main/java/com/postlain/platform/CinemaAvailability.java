package com.postlain.platform;

/** Temporary product gate shared by both launchers. */
public final class CinemaAvailability {
    private CinemaAvailability() {}
    public static final boolean ENABLED = false;
    public static String message(String locale) {
        return locale != null && locale.toLowerCase(java.util.Locale.ROOT).startsWith("vi")
            ? "Tính năng đang phát triển, vui lòng quay lại sau."
            : "This feature is in development. Please check back later.";
    }
}

package com.postlain.experience;

/** Shared, deterministic directional navigation and edge-push rail behavior. */
public final class ExperienceFocus {
    private ExperienceFocus() {}
    public enum Direction { LEFT, RIGHT, UP, DOWN }
    public static int visibleCount(int viewport, int step) {
        return Math.max(1, Math.max(0, viewport) / Math.max(1, step));
    }
    public static int edgeFirst(int count, int visible, int first, int selected) {
        if (count <= 0) return 0;
        visible = Math.max(1, visible);
        selected = Math.max(0, Math.min(count - 1, selected));
        first = Math.max(0, Math.min(Math.max(0, count - visible), first));
        if (selected >= first + visible) first = selected - visible + 1;
        else if (selected < first) first = selected;
        return Math.max(0, Math.min(Math.max(0, count - visible), first));
    }
    public static int move(int count, int columns, int selected, Direction direction) {
        if (count <= 0) return -1;
        if (selected < 0) return 0;
        selected = Math.min(count - 1, selected);
        columns = Math.max(1, columns);
        switch (direction) {
            case LEFT: return selected % columns == 0 ? selected : selected - 1;
            case RIGHT: return selected % columns == columns - 1 ? selected : Math.min(count - 1, selected + 1);
            case UP: return selected < columns ? selected : selected - columns;
            case DOWN: return selected / columns >= (count - 1) / columns ? selected : Math.min(count - 1, selected + columns);
            default: return selected;
        }
    }
}

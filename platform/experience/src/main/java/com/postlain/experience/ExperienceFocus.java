package com.postlain.experience;

/** Stable Java API; shared navigation and edge-push live in Kotlin commonMain. */
public final class ExperienceFocus {
    private ExperienceFocus() {}
    public enum Direction { LEFT, RIGHT, UP, DOWN }
    public static int visibleCount(int viewport,int step) {
        return com.postlain.foundation.PortableExperience.visibleCount(viewport,step);
    }
    public static int edgeFirst(int count,int visible,int first,int selected) {
        return com.postlain.foundation.PortableExperience.edgeFirst(count,visible,first,selected);
    }
    public static int move(int count,int columns,int selected,Direction direction) {
        if(direction==null)throw new NullPointerException("direction");
        return com.postlain.foundation.PortableExperience.move(count,columns,selected,direction.name());
    }
}

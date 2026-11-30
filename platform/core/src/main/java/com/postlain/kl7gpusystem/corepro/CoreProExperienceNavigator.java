package com.postlain.kl7gpusystem.corepro;

/** Shared section navigation reducer for keyboard, touch and controller hosts. */
public final class CoreProExperienceNavigator {
    private static final CoreProSessionState.View[] SECTIONS = {
            CoreProSessionState.View.HOME,
            CoreProSessionState.View.CINEMA,
            CoreProSessionState.View.LIBRARY,
            CoreProSessionState.View.SYSTEM
    };

    private CoreProExperienceNavigator() {}

    public static CoreProSessionState.View reduce(
            CoreProSessionState.View active, CoreProInputContract.Command command) {
        if (active == null || command == null || !command.pressed) return active;
        int index = sectionIndex(active);
        if (index < 0) return CoreProSessionState.View.HOME;
        switch (command.action) {
            case NEXT_SECTION:
                return SECTIONS[(index + 1) % SECTIONS.length];
            case PREVIOUS_SECTION:
                return SECTIONS[(index + SECTIONS.length - 1) % SECTIONS.length];
            case BACK:
                return index == 0 ? active : CoreProSessionState.View.HOME;
            default:
                return active;
        }
    }

    private static int sectionIndex(CoreProSessionState.View view) {
        for (int i = 0; i < SECTIONS.length; i++) {
            if (SECTIONS[i] == view) return i;
        }
        return -1;
    }
}

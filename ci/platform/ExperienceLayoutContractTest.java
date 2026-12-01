import com.postlain.experience.ExperienceLayout;
public final class ExperienceLayoutContractTest {
    public static void main(String[] args) {
        for (int width : new int[]{1, 320, 640, 860, 1280, 1920, 3840}) {
            for (double scale : new double[]{.4, .55, 1, 1.5}) {
                var grid = ExperienceLayout.gallery(width, scale);
                if (grid.columns < 1 || grid.columns > 6 || grid.cellWidth < 1 ||
                    grid.artworkHeight < 1 || grid.columns * (grid.cellWidth + grid.gap) > width)
                    throw new AssertionError("Gallery overflows " + width);
            }
        }
        if (ExperienceLayout.gallery(1736, 1).columns != 4) throw new AssertionError("Reference layout");
        if (ExperienceLayout.gallery(700, 1).columns >= ExperienceLayout.gallery(1800, 1).columns)
            throw new AssertionError("Not adaptive");
        if (ExperienceLayout.navUnderline(.75) >= ExperienceLayout.navPadding(1) * 2)
            throw new AssertionError("Underline must remain compact");
        if (com.postlain.experience.ExperienceFocus.edgeFirst(12, 4, 0, 3) != 0 ||
            com.postlain.experience.ExperienceFocus.edgeFirst(12, 4, 0, 4) != 1 ||
            com.postlain.experience.ExperienceFocus.edgeFirst(12, 4, 4, 2) != 2 ||
            com.postlain.experience.ExperienceFocus.edgeFirst(2, 4, 5, 1) != 0)
            throw new AssertionError("Edge-push focus policy");
        var direction = com.postlain.experience.ExperienceFocus.Direction.DOWN;
        if (com.postlain.experience.ExperienceFocus.move(10, 4, 3, direction) != 7 ||
            com.postlain.experience.ExperienceFocus.move(10, 4, 7, direction) != 9 ||
            com.postlain.experience.ExperienceFocus.move(10, 4, 9, direction) != 9)
            throw new AssertionError("Shared grid focus policy");
        System.out.println("EXPERIENCE_LAYOUT_AND_FOCUS=PASS");
    }
}

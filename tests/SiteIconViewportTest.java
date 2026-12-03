package app.moji.vault;

public final class SiteIconViewportTest {
    private static void check(boolean actual, boolean expected, String caseName) {
        if (actual != expected) throw new AssertionError(caseName);
    }
    public static void main(String[] args) {
        check(SiteIconViewport.intersects(10, 20, 30, 40, 0, 0, 100, 100), true, "visible");
        check(SiteIconViewport.intersects(-10, 20, 5, 40, 0, 0, 100, 100), true, "partially clipped");
        check(SiteIconViewport.intersects(10, -20, 30, 0, 0, 0, 100, 100), false, "touching top edge");
        check(SiteIconViewport.intersects(10, 100, 30, 110, 0, 0, 100, 100), false, "touching bottom edge");
        check(SiteIconViewport.intersects(101, 20, 120, 40, 0, 0, 100, 100), false, "offscreen");
        check(SiteIconViewport.intersects(10, 20, 10, 40, 0, 0, 100, 100), false, "empty icon");
        check(SiteIconViewport.intersects(10, 20, 30, 40, 0, 0, 0, 100), false, "empty viewport");
        check(SiteIconViewport.intersects(Float.NaN, 20, 30, 40, 0, 0, 100, 100), false, "invalid bounds");
        System.out.println("Site icon viewport intersection: PASS");
    }
}

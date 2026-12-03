package app.moji.vault;

/** Geometry for deciding whether a website icon may begin a network request. */
final class SiteIconViewport {
    private SiteIconViewport() {}

    static boolean intersects(float left, float top, float right, float bottom,
                              int viewportLeft, int viewportTop, int viewportRight, int viewportBottom) {
        // Reject NaN/empty bounds as well as touching-only edges. Only actual visible
        // area should start a request.
        return viewportRight > viewportLeft && viewportBottom > viewportTop && right > left && bottom > top
                && left < viewportRight && right > viewportLeft && top < viewportBottom && bottom > viewportTop;
    }
}

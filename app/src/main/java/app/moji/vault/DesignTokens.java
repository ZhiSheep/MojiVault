package app.moji.vault;

/** Shared design tokens for the View and Compose renderers. */
final class DesignTokens {
    static final int ONYX = 4;
    static final int IVORY = 5;
    static final int CORAL = 6;

    static final int DARK_PAGE = 0xff000000;
    static final int DARK_SHEET = 0xff17171a;
    static final int DARK_KEY = 0xff2e2e31;
    static final int DARK_LIFT = 0xff3d3c41;
    static final int DARK_INK = 0xffffffff;
    static final int DARK_INK_SECONDARY = 0xffb8b7bc;
    static final int DARK_INK_TERTIARY = 0xff77767b;

    static final int LIGHT_PAGE = 0xfff2f2f4;
    static final int LIGHT_SHEET = 0xffffffff;
    static final int LIGHT_KEY = 0xffe6e6ea;
    static final int LIGHT_LIFT = 0xffd2d2d7;
    static final int LIGHT_INK = 0xff111113;
    static final int LIGHT_INK_SECONDARY = 0xff5e5d63;
    static final int LIGHT_INK_TERTIARY = 0xff9a999f;
    static final int IVORY_SAND = 0xffe6d7b8;
    static final int IVORY_BLUE = 0xffbfd3ea;
    static final int IVORY_BLUSH = 0xffe9a48e;
    static final int CORAL_ACTION = 0xffff5a36;
    // Small button labels need more contrast than white provides on the reference coral.
    static final int CORAL_ON_ACTION = 0xff141414;
    static final int CORAL_MINT = 0xff34c789;
    static final int CORAL_TINT_LIGHT = 0xffffe9e2;
    static final int CORAL_TINT_DARK = 0xff3a231c;

    static final int PAGE_TITLE_SP = 32;
    static final int SECTION_TITLE_SP = 17;
    static final int ROW_TITLE_SP = 16;
    static final int HORIZONTAL_MARGIN_DP = 20;
    static final int KEY_RADIUS_DP = 13;
    static final int ROW_RADIUS_DP = 19;
    static final int TILE_RADIUS_DP = 22;
    static final int STAGE_RADIUS_DP = 24;
    static final int CARD_RADIUS_DP = 30;
    static final int RAIL_HEIGHT_DP = 4;
    static final int RAIL_GAP_DP = 4;

    // Ui palette order: page, sheet, key, text, secondary text, accent, action, on-action.
    private static final int[][] PALETTE = {
        {DARK_PAGE, DARK_SHEET, DARK_KEY, DARK_INK, DARK_INK_SECONDARY, DARK_INK, DARK_INK, DARK_PAGE},
        {LIGHT_PAGE, LIGHT_SHEET, LIGHT_KEY, LIGHT_INK, LIGHT_INK_SECONDARY, LIGHT_INK, LIGHT_INK, LIGHT_SHEET}
    };
    private static final int[][] IVORY_PALETTE = {
        {0xff17161a, 0xff17161a, 0xff2a2928, 0xfff2eee6, 0xffb4aea3, 0xfff2eee6, 0xfff2eee6, 0xff17161a},
        {0xfffaf8f3, 0xfffaf8f3, 0xffffffff, 0xff1f1e1b, 0xff6b675f, 0xff1f1e1b, 0xff1f1e1b, 0xfffaf8f3}
    };
    private static final int[][] CORAL_PALETTE = {
        {0xff141312, 0xff1f1e1c, 0xff2a2826, 0xfff6f3ee, 0xffbcb6ac, 0xffff9b85, CORAL_ACTION, CORAL_ON_ACTION},
        {0xfff7f5f2, 0xffffffff, 0xffefedea, 0xff141414, 0xff69655f, 0xffb63d22, CORAL_ACTION, CORAL_ON_ACTION}
    };

    private DesignTokens() {}

    static int palette(int theme, int role) { return PALETTE[theme][role]; }
    static int palette(int style, int theme, int role) {
        if (style == IVORY) return IVORY_PALETTE[theme][role];
        if (style == CORAL) return CORAL_PALETTE[theme][role];
        return PALETTE[theme][role];
    }
    static int lift(int theme) { return theme == 0 ? DARK_LIFT : LIGHT_LIFT; }
    static int tertiary(int theme) { return theme == 0 ? DARK_INK_TERTIARY : LIGHT_INK_TERTIARY; }
    static int coralTint(int theme) { return theme == 0 ? CORAL_TINT_DARK : CORAL_TINT_LIGHT; }
}

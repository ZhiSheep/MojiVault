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
    static final int DARK_INK_TERTIARY = 0xff99989e;

    static final int LIGHT_PAGE = 0xfff2f2f4;
    static final int LIGHT_SHEET = 0xffffffff;
    static final int LIGHT_KEY = 0xffe6e6ea;
    static final int LIGHT_LIFT = 0xffd2d2d7;
    static final int LIGHT_INK = 0xff111113;
    static final int LIGHT_INK_SECONDARY = 0xff5e5d63;
    static final int LIGHT_INK_TERTIARY = 0xff66656c;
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

    static final int CARD_INSET_DP = 16, GROUP_DP = 12, ITEM_DP = 8, TIGHT_DP = 4, TOUCH_DP = 48;
    static final int PAGE = 0, SHEET = 1, KEY = 2, INK = 3, MUTED = 4, ACCENT = 5, ACTION = 6, ON_ACTION = 7;

    // background, card, raised, primary text, secondary text, accent, selected, on selected
    private static final int[][] GLASS_PALETTES={
        {0xff101010,0xff202020,0xff303030,0xfff5f5f5,0xffb6b6b6,0xffededed,0xfff0f0f0,0xff161616},
        {0xfff7f7f7,0xffffffff,0xffeaeaea,0xff171717,0xff626262,0xff282828,0xff202020,0xffffffff}
    };
    private static final int[][] MINIMAL_PALETTES={
        {0xff090909,0xff1b1b1b,0xff292929,0xfff1f1f1,0xffb3b3b3,0xffeaeaea,0xffe6e6e6,0xff121212},
        {0xfffafafa,0xffffffff,0xfff1f1f1,0xff222222,0xff6c6c6c,0xff222222,0xff252525,0xffffffff}
    };
    // Grouped surfaces and system-blue actions with high-contrast labels.
    private static final int[][] APPLE_PALETTES={
        {0xff000000,0xff1c1c1e,0xff2c2c2e,0xfff5f5f7,0xffb5b5bb,0xff66b3ff,0xff0a84ff,0xff001b36},
        {0xfff2f2f7,0xffffffff,0xffe8e8ed,0xff1c1c1e,0xff626269,0xff0058b4,0xff007aff,0xff0c1218}
    };
    // Opaque workspace surfaces avoid backdrop sampling in protected windows.
    private static final int[][] WORKBENCH_PALETTES={
        {0xff19191b,0xff222224,0xff28282c,0xffceced0,0xffa1a1a5,0xff52c889,0xffdbdbd9,0xff19191b},
        {0xfff3f5f3,0xffffffff,0xffe8ece9,0xff202522,0xff59655e,0xff216a43,0xff202522,0xffffffff}
    };
    // Ui palette order: page, sheet, key, text, secondary text, accent, action, on-action.
    private static final int[][] ONYX_PALETTE = {
        {DARK_PAGE, DARK_SHEET, DARK_KEY, DARK_INK, DARK_INK_SECONDARY, DARK_INK, DARK_INK, DARK_PAGE},
        {LIGHT_PAGE, LIGHT_SHEET, LIGHT_KEY, LIGHT_INK, LIGHT_INK_SECONDARY, LIGHT_INK, LIGHT_INK, LIGHT_SHEET}
    };
    private static final int[][] IVORY_PALETTE = {
        {0xff17161a, 0xff17161a, 0xff2a2928, 0xfff2eee6, 0xffb4aea3, 0xfff2eee6, 0xfff2eee6, 0xff17161a},
        {0xfffaf8f3, 0xfffaf8f3, 0xffffffff, 0xff1f1e1b, 0xff6b675f, 0xff1f1e1b, 0xff1f1e1b, 0xfffaf8f3}
    };
    private static final int[][] CORAL_PALETTE = {
        {0xff141312, 0xff1f1e1c, 0xff2a2826, 0xfff6f3ee, 0xffbcb6ac, 0xffff9b85, CORAL_ACTION, CORAL_ON_ACTION},
        {0xfff7f5f2, 0xffffffff, 0xffefedea, 0xff141414, 0xff69655f, 0xffab341b, CORAL_ACTION, CORAL_ON_ACTION}
    };

    private DesignTokens() {}

    static int palette(int theme, int role) { return ONYX_PALETTE[theme][role]; }
    static int palette(int style, int theme, int role) {
        switch (style) {
            case 0: return GLASS_PALETTES[theme][role];
            case 1: return MINIMAL_PALETTES[theme][role];
            case 2: return APPLE_PALETTES[theme][role];
            case 3: return WORKBENCH_PALETTES[theme][role];
            case IVORY: return IVORY_PALETTE[theme][role];
            case CORAL: return CORAL_PALETTE[theme][role];
            default: return ONYX_PALETTE[theme][role];
        }
    }
    static int lift(int theme) { return theme == 0 ? DARK_LIFT : LIGHT_LIFT; }
    static int tertiary(int theme) { return theme == 0 ? DARK_INK_TERTIARY : LIGHT_INK_TERTIARY; }
    static int coralTint(int theme) { return theme == 0 ? CORAL_TINT_DARK : CORAL_TINT_LIGHT; }

    // Text roles are separate from solid button fills; never reuse onAction over an accent.
    static int success(int style, int theme) {
        if (style == ONYX || style == IVORY) return palette(style,theme,INK);
        if (style == 3) return palette(style,theme,ACCENT);
        return theme == 0 ? (style == CORAL ? CORAL_MINT : 0xff39d77a) : 0xff14683f;
    }
    static int warning(int style, int theme) {
        if (style == ONYX || style == IVORY) return palette(style,theme,INK);
        return theme == 0 ? 0xffffb34c : 0xff874500;
    }
    static int danger(int style, int theme) {
        if (style == ONYX || style == IVORY) return palette(style,theme,INK);
        return theme == 0 ? 0xffff8f84 : 0xffad3028;
    }
    static int tint(int style, int theme) {
        if (style == ONYX) return lift(theme);
        if (style == CORAL) return coralTint(theme);
        return mix(palette(style,theme,SHEET),palette(style,theme,ACTION),.15f);
    }
    static int mix(int from, int to, float amount) {
        int result = 0xff000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int a = (from >>> shift) & 255, b = (to >>> shift) & 255;
            result |= Math.round(a + (b - a) * amount) << shift;
        }
        return result;
    }
    static int lineFor(int style,int theme){
        if(style==DesignTokens.ONYX)return DesignTokens.lift(theme);
        if(style==DesignTokens.IVORY)return theme==0?0xff2c2a27:0xffe9e5dc;
        if(style==DesignTokens.CORAL)return theme==0?0xff33312e:0xffe8e4de;
        return style==3?(theme==0?0xff303033:0xffd9dfda):mix(palette(style,theme,1),palette(style,theme,3),.115f);
    }
    static int titleFor(int style,int theme){return style==3&&theme==0?0xffd9d9db:palette(style,theme,3);}
    static int numberFor(int style,int theme){return style==3&&theme==0?0xffdedee0:palette(style,theme,3);}
    static int titleWeight(int style, int theme) {
        if (style == ONYX) return 800;
        return style == IVORY || (style == 3 && theme == 0) ? 600 : 700;
    }
    static int sectionWeight(int style, int theme) {
        if (style == ONYX) return 700;
        return style == 3 && theme == 0 ? 500 : 600;
    }
    static int cornerRadius(int style,int radius){
        if(style==DesignTokens.CORAL&&radius>0&&radius<40){
            if(radius<=5)return 4;
            if(radius<=10)return 10;
            if(radius<=16)return 16;
            if(radius<=23)return 20;
            return 24;
        }
        if(style==DesignTokens.ONYX&&radius>0&&radius<40){
            if(radius<=5)return 5;
            if(radius<=10)return 10;
            if(radius<=14)return DesignTokens.KEY_RADIUS_DP;
            if(radius<=20)return DesignTokens.ROW_RADIUS_DP;
            if(radius<=23)return DesignTokens.TILE_RADIUS_DP;
            if(radius<=26)return DesignTokens.STAGE_RADIUS_DP;
            return DesignTokens.CARD_RADIUS_DP;
        }
        return style==3?Math.min(radius,12):style==1&&radius>0?Math.max(4,Math.round(radius*.64f)):radius;
    }
}

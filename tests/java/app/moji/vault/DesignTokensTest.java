package app.moji.vault;

import java.util.Locale;
import static app.moji.vault.DesignTokens.*;

/** Test final opaque sRGB tokens without needing an Android runtime. */
public final class DesignTokensTest {
    private static int count;
    private static boolean invalid;
    private static double minimum = Double.MAX_VALUE;
    private static double linear(int channel) {
        double c = (channel & 255) / 255d;
        return c <= .04045 ? c / 12.92 : Math.pow((c + .055) / 1.055, 2.4);
    }
    private static double luminance(int color) {
        return .2126*linear(color >> 16) + .7152*linear(color >> 8) + .0722*linear(color);
    }
    private static void check(int style, int theme, int ink, int fill) {
        double a = luminance(ink), b = luminance(fill);
        double ratio = (Math.max(a,b)+.05) / (Math.min(a,b)+.05);
        minimum = Math.min(minimum, ratio);
        count++;
        if ((ink >>> 24) != 255 || (fill >>> 24) != 255 || ratio < 4.5) {
            invalid = true;
            System.err.printf(Locale.ROOT,"style %d theme %d: %08x on %08x = %.3f%n",style,theme,ink,fill,ratio);
        }
    }
    public static void main(String[] args) {
        for (int s=0; s<=CORAL; s++) for (int t=0;t<2;t++) {
            int ink = palette(s,t,INK);
            for (int fill : new int[]{palette(s,t,PAGE),palette(s,t,SHEET),palette(s,t,KEY)}) {
                for (int label : new int[]{ink,palette(s,t,MUTED),palette(s,t,ACCENT),
                        success(s,t),warning(s,t),danger(s,t),titleFor(s,t),numberFor(s,t),
                        s == ONYX ? tertiary(t) : palette(s,t,MUTED)}) check(s,t,label,fill);
            }
            check(s,t,palette(s,t,ON_ACTION),palette(s,t,ACTION));
            check(s,t,ink,tint(s,t));
            if (cornerRadius(s,0)!=0) throw new AssertionError("square corner");
        }
        if (invalid) throw new AssertionError("unreadable pair");
        System.out.printf(Locale.ROOT,"PASS: %d pairs across 14 palettes, min %.3f:1%n",count,minimum);
    }
}

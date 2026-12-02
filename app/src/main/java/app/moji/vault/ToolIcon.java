package app.moji.vault;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Bundled Lucide vector icons, ISC licensed. No remote image requests. */
final class ToolIcon extends View {
    private final Drawable icon;
    private final int size;
    ToolIcon(Context c,String glyph,int color){this(c,glyph,color,22);}
    ToolIcon(Context c,String glyph,int color,int size){
        super(c);this.size=size;
        icon=glyph.isEmpty()?null:c.getDrawable(resource(glyph)).mutate();
        if(icon!=null)icon.setTint(color);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    private static int resource(String glyph){
        switch(glyph){
            case "app-window": return R.drawable.lucide_app_window;
            case "arrow": return R.drawable.lucide_arrow_right;
            case "back": return R.drawable.lucide_arrow_left;
            case "backup": return R.drawable.lucide_cloud_upload;
            case "bell": return R.drawable.lucide_bell;
            case "book-open": return R.drawable.lucide_book_open;
            case "book-open-text": return R.drawable.lucide_book_open_text;
            case "calendar-days": return R.drawable.lucide_calendar_days;
            case "coffee": return R.drawable.lucide_coffee;
            case "bookmark": return R.drawable.lucide_bookmark;
            case "bookmark-check": return R.drawable.lucide_bookmark_check;
            case "briefcase": return R.drawable.lucide_briefcase;
            case "chart-no-axes-combined": return R.drawable.lucide_chart_no_axes_combined;
            case "check": return R.drawable.lucide_check;
            case "chevron-down": return R.drawable.lucide_chevron_down;
            case "chevron-up": return R.drawable.lucide_chevron_up;
            case "circle-check": return R.drawable.lucide_circle_check;
            case "circle-help": return R.drawable.lucide_circle_help;
            case "clapperboard": return R.drawable.lucide_clapperboard;
            case "clock": return R.drawable.lucide_clock;
            case "time": return R.drawable.lucide_clock;
            case "close": return R.drawable.lucide_x;
            case "cloud": return R.drawable.lucide_cloud;
            case "code-xml": return R.drawable.lucide_code_xml;
            case "compass": return R.drawable.lucide_compass;
            case "config": return R.drawable.lucide_braces;
            case "credit-card": return R.drawable.lucide_credit_card;
            case "download": return R.drawable.lucide_download;
            case "ellipsis": return R.drawable.lucide_ellipsis;
            case "eye": return R.drawable.lucide_eye;
            case "eye-off": return R.drawable.lucide_eye_off;
            case "file-code-2": return R.drawable.lucide_file_code_2;
            case "file-json": return R.drawable.lucide_file_json;
            case "forward": return R.drawable.lucide_chevron_right;
            case "gamepad-2": return R.drawable.lucide_gamepad_2;
            case "globe": return R.drawable.lucide_globe;
            case "gift": return R.drawable.lucide_gift;
            case "grid": return R.drawable.lucide_layout_grid;
            case "history": return R.drawable.lucide_history;
            case "heart": return R.drawable.lucide_heart;
            case "home": return R.drawable.lucide_house;
            case "image-plus": return R.drawable.lucide_image_plus;
            case "images": return R.drawable.lucide_images;
            case "inbox": return R.drawable.lucide_inbox;
            case "key-round": return R.drawable.lucide_key_round;
            case "lock": return R.drawable.lucide_lock_keyhole;
            case "lock-keyhole": return R.drawable.lucide_lock_keyhole;
            case "mail": return R.drawable.lucide_mail;
            case "map-pin": return R.drawable.lucide_map_pin;
            case "menu": return R.drawable.lucide_menu;
            case "message-circle": return R.drawable.lucide_message_circle;
            case "music-2": return R.drawable.lucide_music_2;
            case "newspaper": return R.drawable.lucide_newspaper;
            case "palette": return R.drawable.lucide_palette;
            case "plane": return R.drawable.lucide_plane;
            case "panels-top-left": return R.drawable.lucide_panels_top_left;
            case "pen-tool": return R.drawable.lucide_pen_tool;
            case "plus": return R.drawable.lucide_plus;
            case "scan": return R.drawable.lucide_scan_line;
            case "scan-text": return R.drawable.lucide_scan_text;
            case "search": return R.drawable.lucide_search;
            case "server": return R.drawable.lucide_server;
            case "settings": return R.drawable.lucide_sliders_horizontal;
            case "settings-2": return R.drawable.lucide_settings_2;
            case "shield": return R.drawable.lucide_shield_check;
            case "shield-check": return R.drawable.lucide_shield_check;
            case "shopping-bag": return R.drawable.lucide_shopping_bag;
            case "star": return R.drawable.lucide_star;
            case "trash-2": return R.drawable.lucide_trash_2;
            case "upload": return R.drawable.lucide_upload;
            case "user-round": return R.drawable.lucide_user_round;
            case "user-round-check": return R.drawable.lucide_user_round_check;
            case "vault": return R.drawable.lucide_key_round;
            case "waypoints": return R.drawable.lucide_waypoints;
            case "web": return R.drawable.lucide_globe;
            case "wifi": return R.drawable.lucide_wifi;
            default: return R.drawable.lucide_circle_help;
        }
    }
    void tint(int color){if(icon!=null){icon.setTint(color);invalidate();}}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);
        if(icon==null)return;
        int wanted=Math.min(Ui.dp(getContext(),size),Math.min(getWidth(),getHeight()));
        int left=(getWidth()-wanted)/2,top=(getHeight()-wanted)/2;
        icon.setBounds(left,top,left+wanted,top+wanted);
        icon.draw(canvas);
    }
}

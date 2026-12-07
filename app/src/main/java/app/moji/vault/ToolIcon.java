package app.moji.vault;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Theme-specific local icons; colors and sizes follow the calling control. */
final class ToolIcon extends View {
    private final Drawable icon;
    private final int size;
    ToolIcon(Context c,String glyph,int color){this(c,glyph,color,22);}
    ToolIcon(Context c,String glyph,int color,int size){
        super(c);this.size=size;
        icon=glyph.isEmpty()?null:c.getDrawable(resourceFor(c,glyph)).mutate();
        if(icon!=null)icon.setTint(color);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
    }

    static int resourceFor(Context c,String glyph){return Ui.referenceIcons(c)?appleResource(glyph):resource(glyph);}

    // Phosphor Regular is also used by the three reference-based themes. The few
    // controls without an equivalent use the existing Lucide resources to
    // preserve their meaning (for example, the checked bookmark).
    private static int appleResource(String glyph){
        switch(glyph){
            case "app-window": return R.drawable.phosphor_app_window;
            case "arrow": return R.drawable.phosphor_arrow_right;
            case "back": return R.drawable.phosphor_arrow_left;
            case "backup": return R.drawable.phosphor_cloud_arrow_up;
            case "bell": return R.drawable.phosphor_bell;
            case "book-open": return R.drawable.phosphor_book_open;
            case "book-open-text": return R.drawable.phosphor_book_open_text;
            case "calendar-days": return R.drawable.phosphor_calendar_blank;
            case "coffee": return R.drawable.phosphor_coffee;
            case "bookmark": return R.drawable.phosphor_bookmark_simple;
            case "bookmark-check": return R.drawable.lucide_bookmark_check;
            case "briefcase": return R.drawable.phosphor_briefcase;
            case "chart-no-axes-combined": return R.drawable.phosphor_chart_line_up;
            case "check": return R.drawable.phosphor_check;
            case "chevron-down": return R.drawable.phosphor_caret_down;
            case "chevron-up": return R.drawable.phosphor_caret_up;
            case "circle-check": return R.drawable.phosphor_check_circle;
            case "circle-help": return R.drawable.phosphor_question;
            case "clapperboard": return R.drawable.phosphor_film_slate;
            case "clock": return R.drawable.phosphor_clock;
            case "time": return R.drawable.phosphor_clock;
            case "close": return R.drawable.phosphor_x;
            case "cloud": return R.drawable.phosphor_cloud;
            case "code-xml": return R.drawable.phosphor_code;
            case "compass": return R.drawable.phosphor_compass;
            case "config": return R.drawable.phosphor_code;
            case "credit-card": return R.drawable.phosphor_credit_card;
            case "download": return R.drawable.phosphor_download_simple;
            case "ellipsis": return R.drawable.phosphor_dots_three;
            case "eye": return R.drawable.phosphor_eye;
            case "eye-off": return R.drawable.phosphor_eye_slash;
            case "file-code-2": return R.drawable.phosphor_file_code;
            case "file-json": return R.drawable.lucide_file_json;
            case "forward": return R.drawable.phosphor_caret_right;
            case "gamepad-2": return R.drawable.phosphor_game_controller;
            case "globe": return R.drawable.phosphor_globe;
            case "gift": return R.drawable.phosphor_gift;
            case "grid": return R.drawable.phosphor_squares_four;
            case "history": return R.drawable.phosphor_clock_counter_clockwise;
            case "heart": return R.drawable.phosphor_heart;
            case "home": return R.drawable.phosphor_house;
            case "image-plus": return R.drawable.lucide_image_plus;
            case "images": return R.drawable.phosphor_images;
            case "inbox": return R.drawable.phosphor_tray;
            case "key-round": return R.drawable.phosphor_key;
            case "lock": return R.drawable.phosphor_lock_key;
            case "lock-keyhole": return R.drawable.phosphor_lock_key;
            case "mail": return R.drawable.phosphor_envelope;
            case "map-pin": return R.drawable.phosphor_map_pin;
            case "menu": return R.drawable.phosphor_list;
            case "message-circle": return R.drawable.phosphor_chat_circle;
            case "music-2": return R.drawable.phosphor_music_note;
            case "newspaper": return R.drawable.phosphor_newspaper;
            case "palette": return R.drawable.phosphor_palette;
            case "plane": return R.drawable.phosphor_airplane;
            case "panels-top-left": return R.drawable.phosphor_layout;
            case "pen-tool": return R.drawable.phosphor_pen_nib;
            case "plus": return R.drawable.phosphor_plus;
            case "scan": return R.drawable.phosphor_scan;
            case "scan-text": return R.drawable.lucide_scan_text;
            case "search": return R.drawable.phosphor_magnifying_glass;
            case "server": return R.drawable.phosphor_hard_drives;
            case "settings": return R.drawable.phosphor_sliders_horizontal;
            case "settings-2": return R.drawable.phosphor_gear;
            case "shield": return R.drawable.phosphor_shield_check;
            case "shield-check": return R.drawable.phosphor_shield_check;
            case "shopping-bag": return R.drawable.phosphor_shopping_bag;
            case "star": return R.drawable.phosphor_star;
            case "trash-2": return R.drawable.phosphor_trash;
            case "upload": return R.drawable.phosphor_upload_simple;
            case "user-round": return R.drawable.phosphor_user;
            case "user-round-check": return R.drawable.phosphor_user_check;
            case "vault": return R.drawable.phosphor_key;
            case "waypoints": return R.drawable.phosphor_share_network;
            case "web": return R.drawable.phosphor_globe;
            case "wifi": return R.drawable.phosphor_wifi_high;
            default: return resource(glyph);
        }
    }

    private static int resource(String glyph){
        switch(glyph){
            case "app-window": return R.drawable.koboyo_app_window;
            case "arrow": return R.drawable.koboyo_arrow_right;
            case "back": return R.drawable.koboyo_arrow_left;
            case "backup": return R.drawable.koboyo_cloud_upload;
            case "bell": return R.drawable.koboyo_bell;
            case "book-open": return R.drawable.koboyo_book_open;
            case "book-open-text": return R.drawable.koboyo_book_open;
            case "calendar-days": return R.drawable.koboyo_calendar_days;
            case "coffee": return R.drawable.koboyo_coffee;
            case "bookmark": return R.drawable.koboyo_bookmark;
            case "bookmark-check": return R.drawable.koboyo_bookmark_check;
            case "briefcase": return R.drawable.koboyo_briefcase;
            case "chart-no-axes-combined": return R.drawable.koboyo_chart_no_axes_combined;
            case "check": return R.drawable.koboyo_check;
            case "chevron-down": return R.drawable.koboyo_chevron_down;
            case "chevron-up": return R.drawable.koboyo_chevron_up;
            case "circle-check": return R.drawable.koboyo_circle_check;
            case "circle-help": return R.drawable.lucide_circle_help;
            case "clapperboard": return R.drawable.koboyo_clapperboard;
            case "clock": return R.drawable.koboyo_clock;
            case "time": return R.drawable.koboyo_clock;
            case "close": return R.drawable.koboyo_x;
            case "cloud": return R.drawable.koboyo_cloud;
            case "code-xml": return R.drawable.koboyo_code_xml;
            case "compass": return R.drawable.koboyo_compass;
            case "config": return R.drawable.koboyo_code_xml;
            case "credit-card": return R.drawable.koboyo_credit_card;
            case "download": return R.drawable.koboyo_download;
            case "ellipsis": return R.drawable.lucide_ellipsis;
            case "eye": return R.drawable.koboyo_eye;
            case "eye-off": return R.drawable.koboyo_eye_off;
            case "file-code-2": return R.drawable.lucide_file_code_2;
            case "file-json": return R.drawable.lucide_file_json;
            case "forward": return R.drawable.koboyo_chevron_right;
            case "gamepad-2": return R.drawable.koboyo_gamepad_2;
            case "globe": return R.drawable.lucide_globe;
            case "gift": return R.drawable.koboyo_gift;
            case "grid": return R.drawable.lucide_layout_grid;
            case "history": return R.drawable.lucide_history;
            case "heart": return R.drawable.koboyo_heart;
            case "home": return R.drawable.koboyo_house;
            case "image-plus": return R.drawable.koboyo_image_plus;
            case "images": return R.drawable.koboyo_images;
            case "inbox": return R.drawable.koboyo_inbox;
            case "key-round": return R.drawable.koboyo_key_round;
            case "lock": return R.drawable.koboyo_lock_keyhole;
            case "lock-keyhole": return R.drawable.koboyo_lock_keyhole;
            case "mail": return R.drawable.koboyo_mail;
            case "map-pin": return R.drawable.koboyo_map_pin;
            case "menu": return R.drawable.koboyo_menu;
            case "message-circle": return R.drawable.koboyo_message_circle;
            case "music-2": return R.drawable.koboyo_music_2;
            case "newspaper": return R.drawable.koboyo_newspaper;
            case "palette": return R.drawable.lucide_palette;
            case "plane": return R.drawable.koboyo_plane;
            case "panels-top-left": return R.drawable.koboyo_panels_top_left;
            case "pen-tool": return R.drawable.koboyo_pen_tool;
            case "plus": return R.drawable.koboyo_plus;
            case "scan": return R.drawable.koboyo_scan_line;
            case "scan-text": return R.drawable.koboyo_scan_text;
            case "search": return R.drawable.koboyo_search;
            case "server": return R.drawable.koboyo_server;
            case "settings": return R.drawable.koboyo_sliders_horizontal;
            case "settings-2": return R.drawable.koboyo_settings_2;
            case "shield": return R.drawable.koboyo_shield_check;
            case "shield-check": return R.drawable.koboyo_shield_check;
            case "shopping-bag": return R.drawable.koboyo_shopping_bag;
            case "star": return R.drawable.koboyo_star;
            case "trash-2": return R.drawable.koboyo_trash_2;
            case "upload": return R.drawable.koboyo_upload;
            case "user-round": return R.drawable.koboyo_user_round;
            case "user-round-check": return R.drawable.koboyo_user_round_check;
            case "vault": return R.drawable.koboyo_key_round;
            case "waypoints": return R.drawable.koboyo_waypoints;
            case "web": return R.drawable.lucide_globe;
            case "wifi": return R.drawable.koboyo_wifi;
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

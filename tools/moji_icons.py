"""Generate the app's local Moji Fold VectorDrawables. No external icon files required."""
from pathlib import Path
import sys

RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
DRAW = RES / "drawable"

def box(l,t,r,b,d=2):
    return f"M{l+d} {t} H{r-d} Q{r} {t} {r} {t+d} V{b-d} Q{r} {b} {r-d} {b} H{l+d} Q{l} {b} {l} {b-d} V{t+d} Q{l} {t} {l+d} {t}Z "

def dot(x,y,r):
    return f"M{x-r} {y} A{r} {r} 0 1 1 {x+r} {y} A{r} {r} 0 1 1 {x-r} {y}Z "

face = dot(12,12,9)
book = "M12 6 Q8 3 3 5 V19 Q8 17 12 20 Q16 17 21 19 V5 Q16 3 12 6 V20"
flag = "M5 20 V6 Q5 3 8 3 H16 Q19 3 19 6 V20 Q19 21.5 17.7 20.7 L12 17 6.3 20.7 Q5 21.5 5 20Z"
cloud = "M7 19 C0 19 1 9 6 9 C8 1 19 3 18 11 C23 11 23 19 18 19Z"
corners = "M3 8 V6 Q3 3 6 3 H8 M16 3 H18 Q21 3 21 6 V8 M21 16 V18 Q21 21 18 21 H16 M8 21 H6 Q3 21 3 18 V16 "
page = "M5 6 Q5 3 8 3 H14 L19 8 V18 Q19 21 16 21 H8 Q5 21 5 18Z M14 3 V8 H19 "
ticks = "M3 17 V18 Q3 21 6 21 H18 Q21 21 21 18 V17 "
grip = "M8 8 V6 Q8 3 11 3 H13 Q16 3 16 6 V8 "
hour = "M12 7 V12 L15.5 14 "
# Each entry has a stroke path and optionally a solid silhouette (dots and cut-outs).
icons = {
    "app_window":box(3,4,21,20,4)+"M3 9 H21 M7 6.5 H8",
    "arrow_left":"M21 12 H3 M11 4 L3 12 11 20",
    "arrow_right":"M3 12 H21 M13 4 L21 12 13 20",
    "bell":"M4 17 C7 13 4 4 12 4 C20 4 17 13 20 17 Q12 19 4 17Z M12 2.5 V4 M10 21 Q12 22 14 21",
    "book_open":book,
    "book_open_text":book+" M6 9 L8.5 9.5 M6 13 L8.5 13.5",
    "bookmark":flag,
    "bookmark_check":flag+" M8.7 10 L11 12.3 15.4 7.9",
    "braces":"M9 3 Q6 3 6 6 V9 Q6 12 3 12 Q6 12 6 15 V18 Q6 21 9 21 M15 3 Q18 3 18 6 V9 Q18 12 21 12 Q18 12 18 15 V18 Q18 21 15 21",
    "briefcase":grip+box(3,8,21,20,3)+"M3 12 Q12 16 21 12 M12 13 V15",
    "calendar_days":(box(3,5,21,21,4)+"M8 3 V7 M16 3 V7 M3 10 H21",dot(8,14,1.2)+dot(12,14,1.2)+dot(16,14,1.2)+dot(8,18,1.2)),
    "chart_no_axes_combined":"M3 20 H21 M3 15 L9 9 13 13 21 5 M15 5 H21 V11",
    "check":"M4 12 L9.5 17.5 20 6.5",
    "chevron_down":"M5 9 L12 16 19 9",
    "chevron_right":"M9 5 L16 12 9 19",
    "chevron_up":"M5 15 L12 8 19 15",
    "circle_check":face+"M7.5 12 L10.5 15 16.5 9",
    "circle_help":(face+"M9 9 C9 5 16 5.5 15 9.5 C14.6 11.5 12 11.4 12 13.4",dot(12,17,1.2)),
    "clapperboard":box(3,10,21,20,2)+"M3 10 L2.4 6 20 2.7 20.7 6.7Z M8 5 L10 8 M14 4 L16 7",
    "clock":face+hour,
    "cloud":cloud,
    "cloud_upload":"M7 18 C0 18 1 8 6 8 C8 0 19 2 18 10 C23 10 23 18 17 18 M12 21 V10 M8.5 13.5 L12 10 15.5 13.5",
    "code_xml":"M7 7 L2.5 12 7 17 M17 7 L21.5 12 17 17 M14 4 L10 20",
    "coffee":"M3 9 H17 V14 Q17 21 10 21 Q3 21 3 14Z M17 10 C23 9 23 16 17 16 M6 5 L5.5 3 M11 5 L10.5 3",
    "compass":face+"M16 8 L13.5 13.5 8 16 10.5 10.5Z",
    "credit_card":box(3,5,21,19,3)+"M3 10 H21 M7 15 H10",
    "download":ticks+"M12 3 V16 M7 11 L12 16 17 11",
    "ellipsis":("",dot(5,12,1.8)+dot(12,12,1.8)+dot(19,12,1.8)),
    "eye":"M2.5 12 C7 2.5 17 2.5 21.5 12 C17 21.5 7 21.5 2.5 12Z "+dot(12,12,3),
    "eye_off":"M4 3 L20 21 M10 5 Q17 4 21.5 12 L19.5 15 M5.5 7 Q4 8 2.5 12 Q7 21 16 18 M9.3 10.5 Q8.5 15 13.4 15",
    "file_code_2":page+"M10 12 L8 14.5 10 17 M14 12 L16 14.5 14 17",
    "file_json":page+"M10.5 11 Q9 11 9 13 L8 14.5 9 16 Q9 18 10.5 18 M13.5 11 Q15 11 15 13 L16 14.5 15 16 Q15 18 13.5 18",
    "gamepad_2":("M3 12 Q4 4 9 6 Q12 7 15 6 Q20 4 21 12 C23 21 20 21 15 16 H9 C4 21 1 21 3 12Z M6 11 H10 M8 9 V13",dot(15,12,1.1)+dot(18,10,1.1)),
    "gift":box(3,8,21,13,1.5)+"M5 13 V19 Q5 21 7 21 H17 Q19 21 19 19 V13 M12 21 V8 C5 8 5 2 8 3 Q11 3 12 8 Q13 3 16 3 C19 2 19 8 12 8",
    "globe":face+"M3 12 H21 M12 3 C6 7 6 17 12 21 C18 17 18 7 12 3Z",
    "heart":"M12 20 C9 18 3 14 3 9 C3 3 9 2.5 12 7 C15 2.5 21 3 21 9 C21 14 15 18 12 20Z",
    "history":"M3 5 V10 H8 M3 10 A9 9 0 1 1 4 16 "+hour,
    "house":"M3.5 11 Q3.5 9.5 5 8.4 L10 4 Q12 2.3 14 4 L19 8.4 Q20.5 9.5 20.5 11 V17 Q20.5 21 16.5 21 H7.5 Q3.5 21 3.5 17Z M9.5 16.5 H14.5",
    "image_plus":("M12 4 H7 Q3 4 3 8 V17 Q3 21 7 21 H17 Q21 21 21 17 V12 M3 17 L9 12 14 16 17 14 21 17 M18 2 V9 M14.5 5.5 H21.5",dot(8,8.5,1.45)),
    "images":(box(7,3,21,17,3)+"M7 13 L12 9 16 13 18 11 21 14 M3 7 V17 Q3 21 7 21 H17",dot(16.5,7,1.4)),
    "inbox":"M3 13 L6 5 H18 L21 13 V18 Q21 20 19 20 H5 Q3 20 3 18Z M3 13 H8 L10 16 H14 L16 13 H21",
    "key_round":("M9 10 A6 6 0 1 1 14 15 L12 17 H9 V20 H3 V16Z",dot(16,8,1.5)),
    "layout_grid":box(3,3,10,10)+box(14,3,21,10)+box(3,14,10,21)+box(14,14,21,21),
    "lock_keyhole":box(4,10,20,21,3)+"M7 10 V8 C7 1 17 1 17 8 V10 M12 14.5 V17",
    "mail":box(3,5,21,19,3)+"M4 7 L10 12 Q12 14 14 12 L20 7",
    "map_pin":"M12 21 Q4.5 15 4.5 10.5 C4.5 0 19.5 0 19.5 10.5 Q19.5 15 12 21Z "+dot(12,10,2.8),
    "menu":"M3 6 H21 M3 12 H21 M3 18 H15",
    "message_circle":"M6 19 Q3 16.5 3 12 C3 0 21 0 21 12 Q21 21 12 21 L9 20.5 4 21Z M8 10 H16 M8 14 H13",
    "music_2":dot(7,17.5,3)+dot(17,15.5,3)+"M10 17 V5 L20 3 V15 M10 9 L20 7",
    "newspaper":"M3 5 H17 V18 Q17 21 20 21 H6 Q3 21 3 18Z M20 21 Q21 21 21 18 V9 H17 M7 9 H13 M7 13 H13 M7 17 H10",
    "palette":("M12 21 A9 9 0 1 1 21 12 Q21 15 17.5 15 Q14 15 15 18 Q16 21 12 21Z",dot(7.5,12,1.5)+dot(11,8,1.5)+dot(16,9,1.5)),
    "panels_top_left":box(3,4,21,20,3)+"M3 10 H21 M10 10 V20",
    "pen_tool":"M4 20 L6 10 15 5 19 9 14 18Z M14 4 L16 2 22 8 20 10 M4 20 L9.5 14.5 "+dot(11,13,2),
    "pencil":"M3 21 L4 16 16 4 Q18 2 20 4 Q22 6 20 8 L8 20Z M13 7 L17 11",
    "plane":"M10 10 L10.5 5 Q12 0 13.5 5 L14 10 21 14 V16 L14 14 13.5 18 16 20 V21 L12 20 8 21 V20 L10.5 18 10 14 3 16 V14Z",
    "plus":"M3.5 12 H20.5 M12 3.5 V20.5",
    "scan_line":corners+"M3 12 H21",
    "scan_text":corners+"M7 8 H17 M7 12 H17 M7 16 H13",
    "search":dot(10.5,10.5,7.5)+"M16 16 L21 21",
    "server":(box(3,4,21,10,2)+box(3,14,21,20,2),dot(7,7,1.2)+dot(7,17,1.2)),
    "settings_2":"M3 7 H12 M18 7 H21 M3 17 H6 M12 17 H21 "+dot(15,7,3)+dot(9,17,3),
    "shield_check":"M4 6 Q8 5 12 3 Q16 5 20 6 V10 Q20 18 12 21 Q4 18 4 10Z M8.5 11.5 L11 14 15.5 9.5",
    "shopping_bag":"M4 8 H20 L21 18 Q21 21 18 21 H6 Q3 21 3 18Z M8 11 V7 C8 1 16 1 16 7 V11",
    "sliders_horizontal":"M3 6 H21 M3 12 H21 M3 18 H21 M8 4 V8 M16 10 V14 M10 16 V20",
    "star":"M12 3 L15 8.5 21.5 10 17 14.5 18 21 12 18 6 21 7 14.5 2.5 10 9 8.5Z",
    "trash_2":"M3.5 6 H20.5 M9 6 V3 H15 V6 M5.5 6 L6.5 19 Q6.5 21 9 21 H15 Q17.5 21 17.5 19 L18.5 6 M10 10 V17 M14 10 V17",
    "upload":ticks+"M12 16 V3 M7 8 L12 3 17 8",
    "user_round":dot(12,7.5,4.25)+"M4 21 Q4 15 12 15 Q20 15 20 21",
    "user_round_check":dot(9.5,7.5,4)+"M3 21 Q3 15 9.5 15 Q12 15 13 16 M15 12 L17.5 14.5 22 10",
    "waypoints":dot(6,12,3)+dot(17.5,5.5,3)+dot(17.5,18.5,3)+"M9 10.5 L14.5 7 M9 13.5 L14.5 17",
    "wifi":("M3 9 Q12 1.5 21 9 M6 13 Q12 8 18 13 M9 16.5 Q12 14 15 16.5",dot(12,20,1.3)),
    "x":"M5 5 L19 19 M19 5 L5 19",
    "copy":box(8,8,21,21,3)+"M16 5 Q16 3 13 3 H6 Q3 3 3 6 V13 Q3 16 5 16",
    "folder":"M3 7 Q3 4 6 4 H10 L13 7 H18 Q21 7 21 10 V17 Q21 20 18 20 H6 Q3 20 3 17Z M3 11 H21",
    "receipt":"M5 3 H19 V21 L15 19 12 21 9 19 5 21Z M9 8 H15 M9 12 H13",
}

# Stable resource names are API: both Compose and View callers refer to them.
reference_names = dict(
    airplane="plane",bookmark_simple="bookmark",calendar_blank="calendar_days",
    caret_down="chevron_down",caret_up="chevron_up",caret_right="chevron_right",
    chart_line_up="chart_no_axes_combined",chat_circle="message_circle",check_circle="circle_check",
    clock_counter_clockwise="history",cloud_arrow_up="cloud_upload",code="code_xml",
    dots_three="ellipsis",download_simple="download",envelope="mail",eye_slash="eye_off",
    file_code="file_code_2",film_slate="clapperboard",game_controller="gamepad_2",
    gear="settings_2",hard_drives="server",key="key_round",layout="panels_top_left",
    list="menu",lock_key="lock_keyhole",magnifying_glass="search",music_note="music_2",
    pen_nib="pen_tool",question="circle_help",scan="scan_line",share_network="waypoints",
    squares_four="layout_grid",trash="trash_2",tray="inbox",upload_simple="upload",
    user="user_round",user_check="user_round_check",wifi_high="wifi",
)
variants = {
    "koboyo": "app_window arrow_left arrow_right bell book_open bookmark bookmark_check briefcase calendar_days chart_no_axes_combined check chevron_down chevron_right chevron_up circle_check clapperboard clock cloud cloud_upload code_xml coffee compass credit_card download eye eye_off gamepad_2 gift heart house image_plus images inbox key_round lock_keyhole mail map_pin menu message_circle music_2 newspaper panels_top_left pen_tool pencil plane plus scan_line scan_text search server settings_2 shield_check shopping_bag sliders_horizontal star trash_2 upload user_round user_round_check waypoints wifi x",
    "lucide": "app_window arrow_left arrow_right bell book_open book_open_text bookmark bookmark_check braces briefcase calendar_days chart_no_axes_combined check chevron_down chevron_right chevron_up circle_check circle_help clapperboard clock cloud cloud_upload code_xml coffee compass credit_card download ellipsis eye eye_off file_code_2 file_json gamepad_2 gift globe heart history house image_plus images inbox key_round layout_grid lock_keyhole mail map_pin menu message_circle music_2 newspaper palette panels_top_left pen_tool plane plus scan_line scan_text search server settings_2 shield_check shopping_bag sliders_horizontal star trash_2 upload user_round user_round_check waypoints wifi x",
    "phosphor": "airplane app_window arrow_left arrow_right bell book_open book_open_text bookmark_simple briefcase calendar_blank caret_down caret_right caret_up chart_line_up chat_circle check check_circle clock clock_counter_clockwise cloud cloud_arrow_up code coffee compass credit_card dots_three download_simple envelope eye eye_slash file_code film_slate game_controller gear gift globe hard_drives heart house images key layout list lock_key magnifying_glass map_pin music_note newspaper palette pen_nib plus question scan share_network shield_check shopping_bag sliders_horizontal squares_four star trash tray upload_simple user user_check wifi_high x",
    "moji": "copy folder receipt",
}

def vector(paths, size=24, viewport=24):
    return (f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
            f'    android:width="{size}dp" android:height="{size}dp" '
            f'android:viewportWidth="{viewport}" android:viewportHeight="{viewport}">\n'
            + "".join(paths) + "</vector>\n")

def solid(d,color="#FFFFFFFF"):
    return f'    <path android:fillColor="{color}" android:fillType="evenOdd" android:pathData="{d}"/>\n'

def glyph(symbol,weight,color,size=24):
    line,ink=(symbol,"") if isinstance(symbol,str) else symbol
    paths=[]
    if line:
        paths.append(f'    <path android:fillColor="#00000000" android:strokeColor="{color}" '
                     f'android:strokeWidth="{weight}" android:strokeLineCap="round" '
                     f'android:strokeLineJoin="round" android:pathData="{line}"/>\n')
    if ink:
        paths.append(solid(ink,color))
    return vector(paths,size)

def output():
    for prefix,names in variants.items():
        for key in names.split():
            bold=prefix=="phosphor"
            name=reference_names.get(key,key) if bold else key
            color="#FFFFFFFF" if prefix=="lucide" else "#FF000000"
            yield DRAW/f"{prefix}_{key}.xml",glyph(icons[name],2.35 if bold else 1.9,color)
    yield DRAW/"reader_close.xml",glyph(icons["x"],1.9,"#FFFFFFFF",20)
    yield DRAW/"reader_more.xml",glyph(("",dot(12,5,1.8)+dot(12,12,1.8)+dot(12,19,1.8)),2,"#FFFFFFFF",21)

    # A folded M. Keep every foreground contour inside the 66dp adaptive safe circle.
    left="M30 72 V39 Q30 34 35 34 H41 L41 66 Q41 70 37 72 L33 74 Q30 75.5 30 72Z"
    fold="M40.75 34 L54 48 67 34 H72 Q77 34 77 39 V55 H66 V51 L56 62 Q54 64 52 62 L40.75 50Z"
    stamp=dot(71.5,66.5,6.5)
    mono=[solid(p) for p in (left,fold,stamp)]
    front=[solid(left,"#FFC5D2C9"),solid(fold,"#FFFCF9EF"),solid(stamp,"#FF78CDB5")]
    back=solid("M0 0 H108 V108 H0Z","#FF14231F")
    yield DRAW/"moji_icon_back.xml",vector([back],108,108)
    yield DRAW/"moji_icon_front.xml",vector(front,108,108)
    yield DRAW/"moji_icon_monochrome.xml",vector(mono,108,108)
    yield DRAW/"ic_stat_moji.xml",vector([
        '    <group android:scaleX="1.8" android:scaleY="1.8" android:pivotX="54" android:pivotY="54">\n',
        *mono,'    </group>\n'],24,108)
    fallback=vector([
        '    <group android:scaleX="1.25" android:scaleY="1.25" android:pivotX="54" android:pivotY="54">\n',
        solid(box(18,18,90,90,18),"#FF14231F"),*front,'    </group>\n'],48,108)
    yield RES/"mipmap-anydpi/ic_launcher.xml",fallback
    yield DRAW/"ic_vault.xml",fallback.replace("48dp","64dp")

if __name__ == "__main__":
    for file,data in output():
        if "--check" in sys.argv:
            if not file.exists() or file.read_text(encoding="utf-8")!=data:
                sys.exit(f"Stale asset: {file.name}")
        else:
            file.parent.mkdir(parents=True,exist_ok=True)
            file.write_text(data,encoding="utf-8")

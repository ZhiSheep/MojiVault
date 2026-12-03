package app.moji.vault;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.ResultReceiver;
import android.widget.Toast;

/** Opens links in the reader or in the user's browser, never transferring cookies. */
final class WebOpener {
    private static final String PREFS = "web_opening";
    private static final String USE_TABS = "browser_tabs";
    private static final String CUSTOM_TABS_SERVICE = "android.support.customtabs.action.CustomTabsService";
    private static final String CUSTOM_TABS_SESSION = "android.support.customtabs.extra.SESSION";

    private WebOpener() {}

    static boolean browserTabs(Context context) {
        return context.getSharedPreferences(PREFS,0).getBoolean(USE_TABS,false);
    }
    static void browserTabs(Context context, boolean enabled) {
        context.getSharedPreferences(PREFS,0).edit().putBoolean(USE_TABS,enabled).apply();
    }

    static void open(Activity owner, String link) { open(owner,link,null); }
    static void open(Activity owner, String link, ResultReceiver saved) {
        String url = WebAddress.absolute(link);
        if (url == null) {
            Toast.makeText(owner,"网址无效",Toast.LENGTH_SHORT).show();
            return;
        }
        if (!browserTabs(owner)) {
            Intent reader = new Intent(owner,ReaderActivity.class)
                    .putExtra(ReaderActivity.EXTRA_URL,url)
                    .putExtra(ReaderActivity.EXTRA_COLOR,Ui.bg(owner))
                    .putExtra(ReaderActivity.EXTRA_PALETTE,new int[]{Ui.surface(owner),Ui.fg(owner),Ui.mutedColor(owner),Ui.accent(owner)})
                    .putExtra(ReaderActivity.EXTRA_STYLE,Ui.style(owner));
            if (saved != null) reader.putExtra(ReaderActivity.EXTRA_SAVED,saved);
            owner.startActivity(reader);
            return;
        }
        openBrowser(owner,Uri.parse(url));
    }

    private static void openBrowser(Activity owner, Uri url) {
        PackageManager pm = owner.getPackageManager();
        // Resolve a generic web URL, not the target URL: an app link must not
        // hijack the preferred browser and its login session.
        Intent probe = new Intent(Intent.ACTION_VIEW,Uri.parse("https://example.com/"));
        probe.addCategory(Intent.CATEGORY_BROWSABLE);
        ResolveInfo resolved = pm.resolveActivity(probe,PackageManager.MATCH_DEFAULT_ONLY);
        String browser = resolved == null || resolved.activityInfo == null ? null : resolved.activityInfo.packageName;
        if ("android".equals(browser)) browser = null; // Resolver: no default browser.
        boolean tabs = browser != null && pm.resolveService(
                new Intent(CUSTOM_TABS_SERVICE).setPackage(browser),0) != null;
        Intent intent;
        if (browser != null) {
            intent = new Intent(Intent.ACTION_VIEW,url).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(browser);
        } else {
            // Restrict the chooser to browsers, not apps that claim this site's URL.
            intent = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_BROWSER);
            intent.setAction(Intent.ACTION_VIEW);
            intent.setData(url);
        }
        if (tabs) {
            // Standard Custom Tabs protocol; a null session launches without binding.
            Bundle extras = new Bundle();
            extras.putBinder(CUSTOM_TABS_SESSION,null);
            intent.putExtras(extras);
            intent.putExtra("android.support.customtabs.extra.TOOLBAR_COLOR",Ui.bg(owner));
            intent.putExtra("android.support.customtabs.extra.TITLE_VISIBILITY",1);
        } else {
            Toast.makeText(owner,"当前浏览器未确认支持标签页，将在浏览器中打开",Toast.LENGTH_SHORT).show();
        }
        try { owner.startActivity(intent); }
        catch (ActivityNotFoundException | SecurityException unavailable) {
            try {
                Intent fallback = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN,Intent.CATEGORY_APP_BROWSER);
                fallback.setAction(Intent.ACTION_VIEW);
                fallback.setData(url);
                owner.startActivity(fallback);
                Toast.makeText(owner,"已切换为浏览器打开",Toast.LENGTH_SHORT).show();
            } catch (ActivityNotFoundException | SecurityException noBrowser) {
                Toast.makeText(owner,"设备上没有可用的浏览器",Toast.LENGTH_SHORT).show();
            }
        }
    }
}

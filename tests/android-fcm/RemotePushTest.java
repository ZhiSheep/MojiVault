package test.moji.fcm;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Notification;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import java.lang.reflect.Method;
import java.util.ArrayDeque;

/** Integration checks. The accompanying runner refuses real devices. */
public final class RemotePushTest extends Instrumentation {
    private static void expect(boolean ok, String reason) { if (!ok) throw new AssertionError(reason); }
    private static Method method(Class<?> cls, String name, Class<?>... args) throws Exception {
        Method result = cls.getDeclaredMethod(name, args); result.setAccessible(true); return result;
    }
    private boolean visible(String label) {
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
        if (root == null) return false;
        ArrayDeque<AccessibilityNodeInfo> nodes = new ArrayDeque<>(); nodes.add(root);
        while (!nodes.isEmpty()) {
            AccessibilityNodeInfo node = nodes.removeFirst();
            CharSequence text = node.getText(), description = node.getContentDescription();
            if (node.isVisibleToUser() && ((text != null && text.toString().contains(label)) ||
                    (description != null && description.toString().contains(label)))) return true;
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i); if (child != null) nodes.add(child);
            }
        }
        return false;
    }
    private void waitFor(String label) throws Exception {
        long limit = SystemClock.uptimeMillis() + 90000;
        while (SystemClock.uptimeMillis() < limit) { if (visible(label)) return; Thread.sleep(250); }
        throw new AssertionError("Missing UI text: " + label);
    }
    private static int count(NotificationManager manager) {
        int count = 0;
        for (StatusBarNotification n : manager.getActiveNotifications()) if ("moji-fcm".equals(n.getTag())) count++;
        return count;
    }
    @Override public void onCreate(Bundle args) { super.onCreate(args); start(); }
    @Override public void onStart() {
        Context context = getTargetContext();
        SharedPreferences prefs = context.getSharedPreferences("remote_push", Context.MODE_PRIVATE);
        SharedPreferences privacy = context.getSharedPreferences("privacy", Context.MODE_PRIVATE);
        boolean hadSecure = privacy.contains("secure-window"), previousSecure = privacy.getBoolean("secure-window", true);
        boolean hadEnabled = prefs.contains("enabled"), previousEnabled = prefs.getBoolean("enabled", false);
        boolean hadStopping = prefs.contains("stopping"), previousStopping = prefs.getBoolean("stopping", false);
        boolean hadId = prefs.contains("registration_token"); String previousId = prefs.getString("registration_token", null);
        Activity activity = null; Bundle result = new Bundle(); boolean success = false;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        try {
            ApplicationInfo app = context.getPackageManager().getApplicationInfo(context.getPackageName(), PackageManager.GET_META_DATA);
            expect(!app.metaData.getBoolean("firebase_messaging_auto_init_enabled", true), "FCM must start opt-in");
            expect(!app.metaData.getBoolean("firebase_messaging_installation_id_enabled", false), "Server push needs FCM registration-token mode");
            ClassLoader loader = context.getClassLoader();
            Class<?> firebase = loader.loadClass("com.google.firebase.FirebaseApp");
            expect(!((java.util.List<?>) firebase.getMethod("getApps", Context.class).invoke(null, context)).isEmpty(), "Firebase was not configured");
            Class<?> messaging = loader.loadClass("com.google.firebase.messaging.FirebaseMessaging");
            Object client = messaging.getMethod("getInstance").invoke(null);
            expect(!(Boolean) messaging.getMethod("isAutoInitEnabled").invoke(client), "Messaging auto-init was unexpectedly enabled");

            prefs.edit().clear().commit(); privacy.edit().putBoolean("secure-window", true).commit();
            Class<?> activityClass = loader.loadClass("app.moji.vault.RemotePushActivity");
            activity = startActivitySync(new Intent(context, activityClass).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitFor("启用远程推送"); waitFor("未启用");
            expect((activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0, "Push screen is not protected");
            try {
                context.getPackageManager().getPackageInfo("com.google.android.gms", 0);
            } catch (PackageManager.NameNotFoundException absent) {
                Activity target = activity;
                Throwable[] failure = { null };
                runOnMainSync(() -> { try { method(activityClass, "startRegistration").invoke(target); } catch (Throwable e) { failure[0] = e; } });
                if (failure[0] != null) throw new Exception(failure[0]);
                waitFor("Google Play 服务不可用");
                expect(!prefs.getBoolean("enabled", false), "Missing Play services must not opt in");
            }
            Activity target = activity; runOnMainSync(target::finish); activity = null;

            Class<?> push = loader.loadClass("app.moji.vault.RemotePush");
            Object instance = push.getField("INSTANCE").get(null);
            Method registered = method(push, "registered", Context.class, String.class);
            Method unregistered = method(push, "unregistered", Context.class);
            registered.invoke(instance, context, "test-registration-token");
            expect(!prefs.contains("registration_token"), "Disabled push accepted registration");
            prefs.edit().putBoolean("enabled", true).commit();
            registered.invoke(instance, context, "test-registration-token");
            expect("test-registration-token".equals(prefs.getString("registration_token", null)), "Enabled registration was not saved");

            Class<?> message = loader.loadClass("com.google.firebase.messaging.RemoteMessage");
            Class<?> builder = loader.loadClass("com.google.firebase.messaging.RemoteMessage$Builder");
            Object messageBuilder = builder.getConstructor(String.class).newInstance("test-device");
            builder.getMethod("addData", String.class, String.class).invoke(messageBuilder, "title", "模拟远程通知");
            builder.getMethod("addData", String.class, String.class).invoke(messageBuilder, "body", "前台处理测试");
            Object remoteMessage = builder.getMethod("build").invoke(messageBuilder);
            Method post = method(push, "post", Context.class, message);
            prefs.edit().putBoolean("enabled", false).commit(); int before = count(manager);
            post.invoke(instance, context, remoteMessage);
            expect(count(manager) == before, "Disabled push posted a notification");
            prefs.edit().putBoolean("enabled", true).commit(); post.invoke(instance, context, remoteMessage);
            expect(count(manager) == before + 1, "Enabled foreground notification was not shown");
            boolean found = false;
            for (StatusBarNotification n : manager.getActiveNotifications()) if ("moji-fcm".equals(n.getTag()) &&
                    "模拟远程通知".contentEquals(n.getNotification().extras.getCharSequence(Notification.EXTRA_TITLE, ""))) {
                expect(n.getNotification().visibility == Notification.VISIBILITY_PRIVATE, "Notification content is not private on the lock screen");
                manager.cancel(n.getTag(), n.getId()); found = true;
            }
            expect(found, "Test notification missing");
            prefs.edit().putBoolean("enabled", false).putBoolean("stopping", true).commit();
            unregistered.invoke(instance, context);
            expect(!prefs.getBoolean("stopping", true) && !prefs.contains("registration_token"), "Unregistration state was not cleared");
            success = true; result.putString("result", "PASS: opt-in, configuration, missing Play services, foreground notification, unregister");
        } catch (Throwable error) {
            java.io.StringWriter writer = new java.io.StringWriter(); error.printStackTrace(new java.io.PrintWriter(writer));
            result.putString("error", writer.toString());
        } finally {
            if (activity != null) { Activity target = activity; runOnMainSync(target::finish); }
            SharedPreferences.Editor p = prefs.edit().clear();
            if (hadEnabled) p.putBoolean("enabled", previousEnabled); if (hadStopping) p.putBoolean("stopping", previousStopping);
            if (hadId) p.putString("registration_token", previousId); p.commit();
            SharedPreferences.Editor e = privacy.edit(); if (hadSecure) e.putBoolean("secure-window", previousSecure); else e.remove("secure-window"); e.commit();
            finish(success ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
        }
    }
}

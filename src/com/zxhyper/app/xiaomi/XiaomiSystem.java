package com.zxhyper.app.xiaomi;

import android.app.Activity;
import android.app.AppOpsManager;
import android.content.ComponentName;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Process;
import android.provider.Settings;
import java.lang.reflect.Method;
import java.util.Locale;

/**
 * Xiaomi / Redmi / POCO (HyperOS & MIUI) system integration.
 *
 * <p>Preserves the rootless Joyose broadcast mechanism targeting {@code com.miui.powerkeeper},
 * ROM property inspection, display refresh-rate settings queries, and MIUI permission shortcuts.
 */
public final class XiaomiSystem {
    public static final String ACTION_OVERRIDE_GAME_FRESHRATE =
        "com.xiaomi.joyose.OVERRIDE_GAME_FRESHRATE";
    public static final String POWERKEEPER_PKG = "com.miui.powerkeeper";
    public static final String EXTRA_OVERRIDE_PKG_NAME = "override_pkg_name";
    public static final String EXTRA_OVERRIDE_FRESHRATE = "override_freshrate";

    private static final String SECURITY_CENTER_PKG = "com.miui.securitycenter";
    private static final String AUTOSTART_ACTIVITY =
        "com.miui.permcenter.autostart.AutoStartManagementActivity";
    private static final String PERMISSIONS_EDITOR_ACTIVITY =
        "com.miui.permcenter.permissions.PermissionsEditorActivity";
    private static final int MIUI_OP_HOME_SCREEN_SHORTCUT = 10017;

    private XiaomiSystem() {}

    public static boolean isPowerKeeperInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(POWERKEEPER_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Sends the Joyose-compatible refresh-rate override broadcast to PowerKeeper. */
    public static void sendOverrideBroadcast(Context ctx, String targetPackage, int rate) {
        try {
            Intent intent = new Intent(ACTION_OVERRIDE_GAME_FRESHRATE);
            intent.putExtra(EXTRA_OVERRIDE_PKG_NAME, targetPackage);
            intent.putExtra(EXTRA_OVERRIDE_FRESHRATE, rate);
            intent.setPackage(POWERKEEPER_PKG);
            ctx.sendBroadcast(intent);
        } catch (Throwable t) {
            android.util.Log.e("ZXHyper", "Failed to send Joyose override broadcast", t);
        }
    }

    /**
     * Reads the user's display refresh rate setting from HyperOS/MIUI Secure settings or AOSP
     * System settings, returning -1 if unavailable.
     */
    public static int getSystemRefreshSetting(Context ctx) {
        ContentResolver cr = ctx.getContentResolver();
        for (String key : new String[]{"user_refresh_rate", "miui_refresh_rate"}) {
            try {
                int v = Settings.Secure.getInt(cr, key, -1);
                if (v > 0) return v;
            } catch (Throwable ignored) {
            }
        }
        try {
            float v = Settings.System.getFloat(cr, "peak_refresh_rate", -1f);
            if (v > 0 && !Float.isInfinite(v)) return Math.round(v);
        } catch (Throwable ignored) {
        }
        return -1;
    }

    public static boolean isSystemRefreshTooLow(Context ctx, int maxSupportedFps) {
        int v = getSystemRefreshSetting(ctx);
        return v > 0 && v < 90 && maxSupportedFps >= 90;
    }

    /** Marketing name (e.g. "Xiaomi 14") when exposed by the ROM, else manufacturer + model. */
    public static String getDeviceName(Context ctx) {
        try {
            String n = Settings.Global.getString(ctx.getContentResolver(), "device_name");
            if (n != null && !n.trim().isEmpty()) return n.trim();
        } catch (Exception ignored) {
        }
        String brand = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        return model.toLowerCase(Locale.ROOT).startsWith(brand.toLowerCase(Locale.ROOT))
            ? model
            : (brand + " " + model).trim();
    }

    public static String getSystemProperty(String key) {
        try {
            Class<?> sp = Class.forName("android.os.SystemProperties");
            Object v = sp.getMethod("get", String.class).invoke(null, key);
            return v == null ? "" : v.toString().trim();
        } catch (Exception e) {
            return "";
        }
    }

    /** "CN", "Global", "EEA", "India"... from the ROM's build properties. */
    public static String romRegion() {
        String mod = getSystemProperty("ro.product.mod_device").toLowerCase(Locale.ROOT);
        if (mod.contains("_eea")) return "EEA";
        if (mod.contains("_in_")) return "India";
        if (mod.contains("_ru")) return "Russia";
        if (mod.contains("_id_")) return "Indonesia";
        if (mod.contains("_tw")) return "Taiwan";
        if (mod.contains("_tr")) return "Turkey";
        if (mod.contains("_global")) return "Global";
        String r = getSystemProperty("ro.miui.build.region");
        if (r.isEmpty()) r = getSystemProperty("ro.miui.region");
        if (r.equalsIgnoreCase("cn")) return "CN";
        if (r.equalsIgnoreCase("global")) return "Global";
        return r.isEmpty() ? "Unknown" : r.toUpperCase(Locale.ROOT);
    }

    /** e.g. "HyperOS OS3.0 (OS3.0.307.0.WNCCNXM)" or "MIUI V14 (...)". */
    public static String romVersion() {
        String os = getSystemProperty("ro.mi.os.version.name");
        String inc = getSystemProperty("ro.mi.os.version.incremental");
        if (inc.isEmpty()) inc = getSystemProperty("ro.build.version.incremental");
        if (!os.isEmpty()) return "HyperOS " + os + " (" + inc + ")";
        String miui = getSystemProperty("ro.miui.ui.version.name");
        if (!miui.isEmpty()) return "MIUI " + miui + " (" + inc + ")";
        return Build.DISPLAY;
    }

    /**
     * HyperOS / MIUI gates widget pinning behind "Home screen shortcuts" (app-op 10017).
     * Returns true if granted or on ROMs without that app-op.
     */
    public static boolean isMiuiShortcutAllowed(Context ctx) {
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            Method m = AppOpsManager.class.getMethod(
                "checkOpNoThrow", int.class, int.class, String.class);
            int mode = (Integer) m.invoke(ops, MIUI_OP_HOME_SCREEN_SHORTCUT, Process.myUid(), ctx.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return true;
        }
    }

    /** Opens HyperOS / MIUI per-app permissions editor; runs fallback on failure. */
    public static void openMiuiPermissions(Activity act, Runnable fallback) {
        try {
            Intent i = new Intent("miui.intent.action.APP_PERM_EDITOR");
            i.setClassName(SECURITY_CENTER_PKG, PERMISSIONS_EDITOR_ACTIVITY);
            i.putExtra("extra_pkgname", act.getPackageName());
            act.startActivity(i);
        } catch (Exception e) {
            if (fallback != null) fallback.run();
        }
    }

    /** Opens HyperOS / MIUI Autostart manager; runs fallback on other ROMs. */
    public static void openAutostart(Activity act, Runnable fallback) {
        try {
            Intent i = new Intent();
            i.setComponent(new ComponentName(SECURITY_CENTER_PKG, AUTOSTART_ACTIVITY));
            act.startActivity(i);
        } catch (Exception e) {
            if (fallback != null) fallback.run();
        }
    }
}

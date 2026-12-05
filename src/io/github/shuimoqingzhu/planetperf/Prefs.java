package io.github.shuimoqingzhu.planetperf;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String NAME = "planetperf_v2";
    static final String FPS = "fps";
    static final String HIDE_ICON = "hide_icon";
    static final String HIDE_HINT_SUPPRESSED = "hide_hint_suppressed";
    static final String UNSUPPORTED_SUPPRESSED = "unsupported_suppressed";
    static final String LICENSE_SUPPRESSED = "license_suppressed";
    static final String LAST_MEASURE = "last_measure";
    static final String THEME = "theme";

    private Prefs() {}

    static SharedPreferences get(Context c) {
        return c.getSharedPreferences(NAME, Context.MODE_PRIVATE);
    }

    static int fps(Context c) {
        return get(c).getInt(FPS, 120);
    }

    static void setFps(Context c, int fps) {
        get(c).edit().putInt(FPS, fps).apply();
    }

    static boolean hideIcon(Context c) {
        return get(c).getBoolean(HIDE_ICON, false);
    }

    static void setHideIcon(Context c, boolean hide) {
        get(c).edit().putBoolean(HIDE_ICON, hide).apply();
    }

    static boolean hideHintSuppressed(Context c) {
        return get(c).getBoolean(HIDE_HINT_SUPPRESSED, false);
    }

    static void setHideHintSuppressed(Context c, boolean v) {
        get(c).edit().putBoolean(HIDE_HINT_SUPPRESSED, v).apply();
    }

    static boolean unsupportedSuppressed(Context c) {
        return get(c).getBoolean(UNSUPPORTED_SUPPRESSED, false);
    }

    static void setUnsupportedSuppressed(Context c, boolean v) {
        get(c).edit().putBoolean(UNSUPPORTED_SUPPRESSED, v).apply();
    }

    static boolean licenseSuppressed(Context c) {
        return get(c).getBoolean(LICENSE_SUPPRESSED, false);
    }

    static void setLicenseSuppressed(Context c, boolean v) {
        get(c).edit().putBoolean(LICENSE_SUPPRESSED, v).apply();
    }

    static String lastMeasure(Context c) {
        return get(c).getString(LAST_MEASURE, "");
    }

    static void setLastMeasure(Context c, String s) {
        get(c).edit().putString(LAST_MEASURE, s).apply();
    }

    /** 0 = follow system, 1 = light, 2 = dark. */
    static int theme(Context c) {
        return get(c).getInt(THEME, 0);
    }

    static void setTheme(Context c, int mode) {
        get(c).edit().putInt(THEME, mode).apply();
    }
}

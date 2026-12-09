package io.github.shuimoqingzhu.planetperf.xposed;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed diagnostic entry. The frame-rate patch itself is performed by the
 * root app through /proc/<pid>/mem; this hook only leaves a clear log marker
 * so users can confirm that the module is enabled for the game.
 */
public class PlanetHook implements IXposedHookLoadPackage {
    private static final String[] PKGS = {
        "com.miHoYo.Planet",
        "com.miHoYo.Planet.bilibili",
        "com.miHoYo.Planet.bili",
        "com.HoYoverse.Planet",
        "gg.com.HoYoverse.Planet"
    };
    private static final String TAG = "PlanetPerf";

    private static boolean isTarget(String pkg) {
        if (pkg == null) return false;
        for (String p : PKGS) {
            if (p.equals(pkg)) return true;
        }
        return false;
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || !isTarget(lpparam.packageName)) return;
        XposedBridge.log(TAG + ": module active in " + lpparam.packageName
                + " process=" + lpparam.processName
                + " (frame patch is applied by the root app)");
        try {
            XposedHelpers.findAndHookMethod(android.app.Application.class,
                    "onCreate", new XC_MethodHook() {
                        @Override protected void afterHookedMethod(MethodHookParam param) {
                            XposedBridge.log(TAG + ": game Application.onCreate; "
                                    + "root watchdog will patch libunity memory");
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook failed: " + t);
        }
    }
}

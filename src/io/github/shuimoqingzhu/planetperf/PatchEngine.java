package io.github.shuimoqingzhu.planetperf;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Runtime libunity memory patch engine, based on the working planet_120fps v2.3 logic. */
final class PatchEngine {
    static final String PKG = "com.miHoYo.Planet";
    static final String PKG_BILI = "com.miHoYo.Planet.bilibili";
    static final String PKG_BILI_ALT = "com.miHoYo.Planet.bili";
    static final String PKG_GLOBAL = "com.HoYoverse.Planet";
    static final String PKG_GLOBAL_GG = "gg.com.HoYoverse.Planet";
    static final String[] PKGS = {PKG, PKG_BILI, PKG_BILI_ALT, PKG_GLOBAL, PKG_GLOBAL_GG};
    static final String BASE = "/data/adb/PlanetPerf";
    private static String lastGamePkg;
    static final int[] FPS = {30, 60, 90, 120, 144, 165, 185};
    static final int OFFSET_FPS = 0x19a2fd0;

    private PatchEngine() {}

    static final class Status {
        boolean root;
        boolean game;
        boolean watchdog;
        boolean patchSupported;
        int pid;
        int fpsValue = -1;
        int target = -1;
        int resW;
        int resH;
        boolean resOn;
        String gamePkg = "";
        String raw = "";
        String error = "";
        List<Integer> displayRates = new ArrayList<>();
    }

    static final class Result {
        boolean ok;
        String patch = "";
        int pid;
        int value = -1;
        String message = "";
        String raw = "";
    }

    static Status status(Context c) {
        Status s = new Status();
        s.displayRates = displayRates(c);

        RootShell.Result deploy = deploy(c);
        RootShell.Result r = RootShell.run(c, "status",
                "BASE=" + BASE + "\nsh \"$BASE/watchdog.sh\" --status\n", 20);
        s.raw = deploy.output + "\n" + r.output;
        if (r.timedOut) {
            s.error = "Root 授权超时";
            return s;
        }
        s.root = r.output.contains("ROOT=0");
        s.watchdog = r.output.contains("WATCHDOG=1");
        s.game = r.output.contains("GAME=1");
        s.gamePkg = between(r.output, "GAME_PKG=", "\n").trim();
        if (s.game && !s.gamePkg.isEmpty()) lastGamePkg = s.gamePkg;
        s.target = parseInt(between(r.output, "TARGET=", "\n"), -1);
        s.pid = parseInt(between(r.output, "PID=", "\n"), 0);
        s.fpsValue = parseInt(between(r.output, "FPS_VALUE=", "\n"), -1);
        s.resW = parseInt(between(r.output, "RES_W=", "\n"), 0);
        s.resH = parseInt(between(r.output, "RES_H=", "\n"), 0);
        s.resOn = "on".equals(between(r.output, "RES_ON=", "\n").trim());
        s.patchSupported = s.game;
        if (!r.error.isEmpty()) s.error = r.error;
        else if (!s.root) s.error = "Root 未授权";
        return s;
    }

    static String gamePackage(Context c) {
        if (lastGamePkg != null && installed(c, lastGamePkg)) return lastGamePkg;
        for (String p : PKGS) {
            if (installed(c, p)) return p;
        }
        return PKG;
    }

    static boolean hasActiveConfig(Context c) {
        String script =
                "BASE=" + BASE + "\n" +
                "T=$(cat \"$BASE/fps.conf\" 2>/dev/null)\n" +
                "case \"$T\" in 60|90|120|144|165|185) echo ACTIVE=1; exit 0 ;; esac\n" +
                "if [ -f \"$BASE/res.conf\" ]; then\n" +
                "  { read -r RW; read -r RH; read -r RE; } < \"$BASE/res.conf\" 2>/dev/null\n" +
                "  [ \"$RE\" = on ] && { echo ACTIVE=1; exit 0; }\n" +
                "fi\n" +
                "echo ACTIVE=0\n";
        RootShell.Result r = RootShell.run(c, "check-active", script, 15);
        return r.ok() && r.output.contains("ACTIVE=1");
    }

    private static boolean matchesGameLayer(String layer) {
        if (layer == null) return false;
        for (String p : PKGS) {
            if (layer.contains("SurfaceView[" + p)) return true;
        }
        return false;
    }

    private static boolean installed(Context c, String pkg) {
        try {
            c.getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    static Result apply(Context c, int fps) {
        boolean supported = false;
        for (int v : FPS) if (v == fps) supported = true;
        if (!supported) {
            Result r = new Result();
            r.message = "不支持的帧率";
            return r;
        }
        deploy(c);
        writeText(c, "fps.conf", String.valueOf(fps));
        RootShell.Result start = startWatchdog(c);
        RootShell.Result once = RootShell.run(c, "apply-once",
                "BASE=" + BASE + "\nsh \"$BASE/watchdog.sh\" --once " + fps + "\n", 20);
        Result r = new Result();
        r.raw = start.output + "\n" + once.output;
        r.patch = between(once.output, "PATCH=", "\n").trim();
        r.pid = parseInt(between(once.output, "PID=", "\n"), 0);
        r.value = parseInt(between(once.output, "VALUE=", "\n"), -1);
        r.ok = once.ok() && !"mismatch".equals(r.patch) && !"failed".equals(r.patch);
        if ("mismatch".equals(r.patch)) {
            r.ok = false;
            r.message = "写入失败：帧率参数无效";
            stopWatchdog(c);
        } else if ("waiting".equals(r.patch)) {
            r.ok = true;
            r.message = "已保存。游戏启动后守护进程会自动应用";
        } else if ("already".equals(r.patch)) {
            r.ok = true;
            r.message = "当前已经是 " + fps + " 帧";
        } else if (r.ok) {
            r.message = "已应用 " + fps + " 帧" + (r.pid > 0 ? "（PID " + r.pid + "）" : "");
        } else {
            r.message = "写入失败：" + firstLine(once.error.isEmpty() ? once.output : once.error);
        }
        return r;
    }

    static Result stopAndRestore(Context c) {
        deploy(c);
        writeText(c, "fps.conf", "30");
        RootShell.Result once = RootShell.run(c, "restore-once",
                "BASE=" + BASE + "\nsh \"$BASE/watchdog.sh\" --once 30\n", 20);
        RootShell.Result stop = stopWatchdog(c);
        writeText(c, "fps.conf", "off");
        Result r = new Result();
        r.raw = once.output + "\n" + stop.output;
        r.patch = between(once.output, "PATCH=", "\n").trim();
        r.pid = parseInt(between(once.output, "PID=", "\n"), 0);
        r.value = parseInt(between(once.output, "VALUE=", "\n"), 30);
        r.ok = !"mismatch".equals(r.patch) && !"failed".equals(r.patch);
        r.message = r.ok ? "已停止守护并恢复 30 帧" : "恢复失败，游戏版本可能已更新";
        return r;
    }

    static Result saveResolution(Context c, int w, int h, boolean on) {
        Result r = new Result();
        if (w < 1 || h < 1 || w > 65535 || h > 65535) {
            r.message = "分辨率必须是 1–65535";
            return r;
        }
        deploy(c);
        String script =
                "BASE=" + BASE + "\n" +
                "printf '%s\\n%s\\n%s\\n' " + w + " " + h + " " + (on ? "on" : "off")
                        + " > \"$BASE/res.conf.tmp\" && mv \"$BASE/res.conf.tmp\" \"$BASE/res.conf\"\n" +
                "rm -f \"$BASE/res.applied_pid\"\n" +
                "echo OK=1\n";
        RootShell.Result rr = RootShell.run(c, "save-resolution", script, 20);
        r.ok = rr.ok() && rr.output.contains("OK=1");
        if (r.ok && on) {
            startWatchdog(c);
        }
        r.message = r.ok ? (on ? "分辨率已保存，重启游戏生效" : "已关闭自定义分辨率")
                : "保存失败：" + firstLine(rr.error.isEmpty() ? rr.output : rr.error);
        return r;
    }

    static Result clearResolution(Context c) {
        deploy(c);
        String script =
                "BASE=" + BASE + "\n" +
                "rm -f \"$BASE/res.conf\" \"$BASE/res.applied_pid\"\n" +
                "echo OK=1\n";
        RootShell.Result rr = RootShell.run(c, "clear-resolution", script, 20);
        Result r = new Result();
        r.ok = rr.ok() && rr.output.contains("OK=1");
        r.message = r.ok ? "已关闭自定义分辨率，保存的参数已删除"
                : "关闭失败：" + firstLine(rr.error.isEmpty() ? rr.output : rr.error);
        return r;
    }

    static RootShell.Result deploy(Context c) {
        File cache = new File(c.getCacheDir(), "watchdog.sh");
        try {
            InputStream in = c.getAssets().open("watchdog.sh");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            in.close();
            FileOutputStream fos = new FileOutputStream(cache, false);
            fos.write(out.toByteArray());
            fos.close();
        } catch (Exception e) {
            return new RootShell.Result(-1, "", false, "释放守护脚本失败: " + e);
        }
        String script =
                "BASE=" + BASE + "\n" +
                "mkdir -p \"$BASE\"\n" +
                "cp '" + cache.getAbsolutePath() + "' \"$BASE/watchdog.sh\" || { echo ERROR=copy_failed; exit 3; }\n" +
                "chmod 755 \"$BASE/watchdog.sh\"\n" +
                "echo DEPLOY=1\n";
        return RootShell.run(c, "deploy", script, 20);
    }

    static RootShell.Result startWatchdog(Context c) {
        String script =
                "BASE=" + BASE + "\n" +
                "trap '' HUP\n" +
                "if [ -f \"$BASE/watchdog.pid\" ]; then\n" +
                "  OLD=$(cat \"$BASE/watchdog.pid\" 2>/dev/null)\n" +
                "  if [ -n \"$OLD\" ] && kill -0 \"$OLD\" 2>/dev/null; then echo WATCHDOG=already; exit 0; fi\n" +
                "fi\n" +
                "for f in /proc/[0-9]*/cmdline; do\n" +
                "  if grep -q 'PlanetPerf/watchdog.sh' \"$f\" 2>/dev/null; then\n" +
                "    p=${f#/proc/}; p=${p%/cmdline}; kill \"$p\" 2>/dev/null\n" +
                "  fi\n" +
                "done\n" +
                "( sh \"$BASE/watchdog.sh\" >/dev/null 2>&1 ) &\n" +
                "echo $! > \"$BASE/watchdog.pid\"\n" +
                "echo WATCHDOG=started\n";
        return RootShell.run(c, "start-watchdog", script, 20);
    }

    static RootShell.Result stopWatchdog(Context c) {
        String script =
                "BASE=" + BASE + "\n" +
                "if [ -f \"$BASE/watchdog.pid\" ]; then\n" +
                "  OLD=$(cat \"$BASE/watchdog.pid\" 2>/dev/null)\n" +
                "  [ -n \"$OLD\" ] && kill \"$OLD\" 2>/dev/null\n" +
                "  rm -f \"$BASE/watchdog.pid\"\n" +
                "fi\n" +
                "for f in /proc/[0-9]*/cmdline; do\n" +
                "  if grep -q 'PlanetPerf/watchdog.sh' \"$f\" 2>/dev/null; then\n" +
                "    p=${f#/proc/}; p=${p%/cmdline}; kill \"$p\" 2>/dev/null\n" +
                "  fi\n" +
                "done\n" +
                "echo WATCHDOG=stopped\n";
        return RootShell.run(c, "stop-watchdog", script, 20);
    }

    static final class Measurement {
        boolean ok;
        double fps;
        int frames;
        String error = "";
    }

    static boolean startMeasure(Context c) {
        String script =
                "BASE=" + BASE + "\n" +
                "mkdir -p \"$BASE\"\n" +
                "rm -f \"$BASE/measure.txt\" \"$BASE/measure.done\"\n" +
                "trap '' HUP\n" +
                "( sleep 5\n" +
                "  dumpsys SurfaceFlinger --timestats -clear >/dev/null 2>&1\n" +
                "  sleep 6\n" +
                "  dumpsys SurfaceFlinger --timestats -dump > \"$BASE/measure.txt\" 2>&1\n" +
                "  echo DONE > \"$BASE/measure.done\"\n" +
                ") >/dev/null 2>&1 &\n" +
                "echo STARTED=1\n";
        RootShell.Result r = RootShell.run(c, "start-measure", script, 15);
        return r.ok() && r.output.contains("STARTED=1");
    }

    static Measurement readMeasurement(Context c) {
        String script =
                "BASE=" + BASE + "\n" +
                "if [ ! -f \"$BASE/measure.done\" ]; then echo NOT_READY; exit 0; fi\n" +
                "cat \"$BASE/measure.txt\" 2>/dev/null\n";
        RootShell.Result r = RootShell.run(c, "read-measure", script, 15);
        Measurement m = new Measurement();
        if (r.timedOut) {
            m.error = "读取检测结果超时";
            return m;
        }
        if (r.output.contains("NOT_READY")) {
            m.error = "检测还没完成，请再等几秒后回到本页";
            return m;
        }
        String[] lines = r.output.split("\n");
        String currentLayer = null;
        int totalFrames = 0;
        double average = 0;
        int bestFrames = 0;
        double bestFps = 0;
        for (String line : lines) {
            String s = line.trim();
            if (s.startsWith("layerName = ")) {
                currentLayer = s.substring("layerName = ".length());
                totalFrames = 0;
                average = 0;
            } else if (s.startsWith("totalFrames = ") && currentLayer != null) {
                try { totalFrames = Integer.parseInt(s.substring("totalFrames = ".length()).trim()); }
                catch (Exception ignored) {}
            } else if (s.startsWith("averageFPS = ") && currentLayer != null) {
                try { average = Double.parseDouble(s.substring("averageFPS = ".length()).trim()); }
                catch (Exception ignored) {}
                if (matchesGameLayer(currentLayer) && totalFrames > bestFrames) {
                    bestFrames = totalFrames;
                    bestFps = average;
                }
            }
        }
        if (bestFrames <= 0 || bestFps <= 0) {
            m.error = "未读到游戏画面帧统计，请先进入游戏世界";
            return m;
        }
        m.ok = true;
        m.frames = bestFrames;
        m.fps = bestFps;
        return m;
    }

    static List<Integer> displayRates(Context c) {
        java.util.TreeSet<Integer> set = new java.util.TreeSet<>();
        try {
            android.hardware.display.DisplayManager dm =
                    (android.hardware.display.DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
            android.view.Display d = dm == null ? null : dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
            if (d != null) {
                for (android.view.Display.Mode mode : d.getSupportedModes()) {
                    set.add((int) Math.round(mode.getRefreshRate()));
                }
                set.add((int) Math.round(d.getRefreshRate()));
            }
        } catch (Throwable ignored) {}
        return new ArrayList<>(set);
    }

    static int currentRate(Context c) {
        try {
            android.hardware.display.DisplayManager dm =
                    (android.hardware.display.DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
            android.view.Display d = dm == null ? null : dm.getDisplay(android.view.Display.DEFAULT_DISPLAY);
            if (d != null) return (int) Math.round(d.getRefreshRate());
        } catch (Throwable ignored) {}
        return 0;
    }

    static int maxDisplayRate(Context c) {
        int max = 0;
        for (int r : displayRates(c)) max = Math.max(max, r);
        return max;
    }

    static String ratesString(Context c) {
        List<Integer> rates = displayRates(c);
        if (rates.isEmpty()) return "读取失败";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < rates.size(); i++) {
            if (i > 0) sb.append(" / ");
            sb.append(rates.get(i));
        }
        return sb.append(" Hz").toString();
    }

    private static void writeText(Context c, String name, String text) {
        String script =
                "BASE=" + BASE + "\n" +
                "mkdir -p \"$BASE\"\n" +
                "printf '%s\\n' '" + text + "' > \"$BASE/" + name + "\"\n";
        RootShell.run(c, "write-conf", script, 15);
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s.trim()); } catch (Exception e) { return def; }
    }

    private static String between(String s, String start, String end) {
        if (s == null) return "";
        int a = s.indexOf(start);
        if (a < 0) return "";
        a += start.length();
        int b = s.indexOf(end, a);
        if (b < 0) b = s.length();
        return s.substring(a, b);
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        s = s.trim();
        int i = s.indexOf('\n');
        return (i < 0 ? s : s.substring(0, i)).trim();
    }
}

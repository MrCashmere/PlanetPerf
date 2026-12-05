package io.github.shuimoqingzhu.planetperf;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Runs small shell scripts as root through su. No third-party root library. */
final class RootShell {
    private RootShell() {}

    static final class Result {
        final int code;
        final String output;
        final boolean timedOut;
        final String error;

        Result(int code, String output, boolean timedOut, String error) {
            this.code = code;
            this.output = output == null ? "" : output;
            this.timedOut = timedOut;
            this.error = error == null ? "" : error;
        }

        boolean ok() { return !timedOut && error.isEmpty() && code == 0; }
    }

    static Result run(Context context, String name, String script, int timeoutSeconds) {
        File scriptFile = new File(context.getCacheDir(), name + ".sh");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(scriptFile, false);
            out.write(script.getBytes(StandardCharsets.UTF_8));
            out.write('\n');
            out.flush();
        } catch (Exception e) {
            return new Result(-1, "", false, "写临时脚本失败: " + e);
        } finally {
            if (out != null) try { out.close(); } catch (Exception ignored) {}
        }

        Process process = null;
        try {
            ProcessBuilder pb = new ProcessBuilder("su", "-M", "-c", "sh " + scriptFile.getAbsolutePath());
            pb.redirectErrorStream(true);
            process = pb.start();

            final InputStream in = process.getInputStream();
            final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            Thread reader = new Thread(new Runnable() {
                @Override public void run() {
                    byte[] b = new byte[4096];
                    int n;
                    try {
                        while ((n = in.read(b)) > 0) buffer.write(b, 0, n);
                    } catch (Exception ignored) {}
                }
            }, "planetperf-shell-reader");
            reader.setDaemon(true);
            reader.start();

            boolean finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
            if (!finished) {
                try { process.destroy(); } catch (Exception ignored) {}
                try { process.waitFor(1, TimeUnit.SECONDS); } catch (Exception ignored) {}
                reader.join(800);
                return new Result(-1, buffer.toString("UTF-8"), true,
                        "Root 命令超时，请确认手机已授权 Root");
            }
            reader.join(1200);
            int code = process.exitValue();
            String text = buffer.toString("UTF-8");
            android.util.Log.d("PlanetPerf", "[" + name + "] code=" + code
                    + " len=" + text.length());
            return new Result(code, text, false, "");
        } catch (Exception e) {
            return new Result(-1, "", false, "无法执行 su: " + e);
        } finally {
            try { if (process != null) process.destroy(); } catch (Exception ignored) {}
            // Keep the script for debugging; it contains no secrets.
        }
    }

    static boolean hasRoot(Context context) {
        Result r = run(context, "root-check", "id", 12);
        return r.ok() && r.output.contains("uid=0");
    }
}

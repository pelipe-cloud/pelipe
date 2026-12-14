package online.pelipe.tv;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Build;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * Registro de errores de reproducción (2.62): anota en Firestore (colección "errores") los videos que no cargan y las paradas
 * repetidas, con la película, el equipo y el tipo de conexión. Solo lo lee el administrador (página #/errores de la web).
 * Va en segundo plano y con límites (pocos avisos por sesión); si falla, no afecta a la reproducción.
 */
final class ErrLog {
    private ErrLog() {
    }

    private static final Map<String, Long> LAST = new HashMap<String, Long>();
    private static int sent = 0;

    private static String red(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo n = cm == null ? null : cm.getActiveNetworkInfo();
            if (n == null || !n.isConnected()) return "sin red";
            int t = n.getType();
            if (t == ConnectivityManager.TYPE_WIFI) return "Wi-Fi";
            if (t == ConnectivityManager.TYPE_ETHERNET) return "Ethernet";
            if (t == ConnectivityManager.TYPE_MOBILE) return "Datos móviles";
            return "otra";
        } catch (Throwable e) {
            return "?";
        }
    }

    /** 2.73: si la app se cierra por un error, se guarda y se envía (tipo «crash») la próxima vez que abre. Se ve en #/errores. */
    static void install(final Context c0) {
        final Context c = c0.getApplicationContext();
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        if (old instanceof Handler) return;
        Thread.setDefaultUncaughtExceptionHandler(new Handler(c, old));
        // 2.75: motivo con el que el sistema cerró la app la última vez (memoria baja, cierre nativo, ANR, error…): Android 11+
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                java.util.List<android.app.ApplicationExitInfo> l = am == null ? null : am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 4);
                long seen = Repo.sp(c).getLong("exit_seen", 0);
                long maxTs = seen;
                if (l != null) {
                    for (android.app.ApplicationExitInfo x : l) {
                        if (x.getTimestamp() <= seen) continue;
                        maxTs = Math.max(maxTs, x.getTimestamp());
                        int r = x.getReason();
                        // 10 = el usuario/sistema lo cerró normal (ruido): solo se anotan salidas anormales
                        if (r == android.app.ApplicationExitInfo.REASON_EXIT_SELF || r == android.app.ApplicationExitInfo.REASON_USER_REQUESTED
                                || r == android.app.ApplicationExitInfo.REASON_USER_STOPPED || r == android.app.ApplicationExitInfo.REASON_PERMISSION_CHANGE) continue;
                        String nombre;
                        switch (r) {
                            case android.app.ApplicationExitInfo.REASON_LOW_MEMORY: nombre = "MEMORIA BAJA (el sistema la mató)"; break;
                            case android.app.ApplicationExitInfo.REASON_CRASH: nombre = "error de Java"; break;
                            case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE: nombre = "cierre NATIVO (códec/librería)"; break;
                            case android.app.ApplicationExitInfo.REASON_ANR: nombre = "ANR (no respondía)"; break;
                            case android.app.ApplicationExitInfo.REASON_SIGNALED: nombre = "señal del sistema"; break;
                            case android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: nombre = "fallo al iniciar"; break;
                            case android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: nombre = "uso excesivo de recursos"; break;
                            case android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED: nombre = "murió una dependencia"; break;
                            default: nombre = "otro (" + r + ")";
                        }
                        String desc = x.getDescription() == null ? "" : x.getDescription();
                        report(c, "salida", "app", "r" + r + "-" + x.getTimestamp() % 100000, 0, nombre + " · " + desc + " · rss " + (x.getRss() / 1024) + " MB · pss " + (x.getPss() / 1024) + " MB · importancia " + x.getImportance());
                    }
                }
                if (maxTs > seen) Repo.sp(c).edit().putLong("exit_seen", maxTs).apply();
            }
        } catch (Throwable ignored) {
        }
        try {
            String prev = Repo.sp(c).getString("crash_last", null);
            if (prev != null) {
                Repo.sp(c).edit().remove("crash_last").apply();
                report(c, "crash", "app", "", 0, prev);
            }
        } catch (Throwable ignored) {
        }
    }

    private static final class Handler implements Thread.UncaughtExceptionHandler {
        private final Context c;
        private final Thread.UncaughtExceptionHandler old;

        Handler(Context c, Thread.UncaughtExceptionHandler old) {
            this.c = c;
            this.old = old;
        }

        @Override
        public void uncaughtException(Thread t, Throwable e) {
            try {
                StringBuilder sb = new StringBuilder();
                Throwable x = e;
                int n = 0;
                while (x != null && n < 3) {
                    sb.append(n == 0 ? "" : " ← causa: ").append(x.toString());
                    int k = 0;
                    for (StackTraceElement el : x.getStackTrace()) {
                        if (k >= 4) break;
                        if (el.getClassName().startsWith("online.pelipe") || k == 0) {
                            sb.append(" @ ").append(el.getClassName().replace("online.pelipe.tv.", "")).append('.').append(el.getMethodName()).append(':').append(el.getLineNumber());
                            k++;
                        }
                    }
                    x = x.getCause();
                    n++;
                }
                Repo.sp(c).edit().putString("crash_last", sb.toString()).commit();
            } catch (Throwable ignored) {
            }
            if (old != null) old.uncaughtException(t, e);
        }
    }

    /** 2.76: anota quién llamó a finish() de una pantalla cuando NO fue el botón Atrás ni una pulsación (cierres inesperados). Tipo «finish» en #/errores. */
    static void finishTrace(Context c, String pantalla) {
        try {
            StackTraceElement[] st = new Throwable().getStackTrace();
            StringBuilder sb = new StringBuilder();
            int k = 0;
            for (StackTraceElement el : st) {
                String m = el.getMethodName();
                if (m.equals("finishTrace") || m.equals("finish")) continue;
                if (m.contains("Back") || m.contains("KeyEvent") || m.contains("onKey") || m.contains("onClick") || m.contains("performClick")) return; // salida normal del usuario
                if (k < 7) {
                    sb.append(el.getClassName().replace("online.pelipe.tv.", "").replace("android.", "a.")).append('.').append(m).append(':').append(el.getLineNumber()).append(" < ");
                    k++;
                }
            }
            report(c, "finish", pantalla, "", 0, sb.toString());
        } catch (Throwable ignored) {
        }
    }

    /** tipo: "error" (no cargó) o "parada" (cortes de buffer). peli: título; ep: "1x5" o ""; pos: segundo del video. */
    static void report(final Context c0, final String tipo, final String peli, final String ep, final long pos, final String detalle) {
        if (sent >= 12) return; // tope por sesión de la app
        String key = tipo + "|" + peli + "|" + ep;
        long now = System.currentTimeMillis();
        Long last = LAST.get(key);
        if (last != null && now - last < 60000) return;
        LAST.put(key, now);
        sent++;
        final Context c = c0.getApplicationContext();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String tk = Likes.token(c);
                    if (tk == null) return;
                    String ver = "?";
                    try {
                        ver = c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
                    } catch (Throwable ignored) {
                    }
                    JSONObject o = new JSONObject();
                    o.put("tipo", tipo);
                    o.put("peli", peli == null ? "" : peli);
                    o.put("ep", ep == null ? "" : ep);
                    o.put("pos", pos);
                    o.put("red", red(c));
                    o.put("equipo", (Ui.tv(c) ? "TV" : "Celular") + " · " + Build.MODEL);
                    o.put("ver", ver);
                    o.put("fuente", "app");
                    String d = detalle == null ? "" : detalle;
                    o.put("detalle", d.length() > (tipo.equals("crash") || tipo.equals("salida") ? 900 : 300) ? d.substring(0, tipo.equals("crash") || tipo.equals("salida") ? 900 : 300) : d);
                    o.put("t", System.currentTimeMillis());
                    JSONObject body = new JSONObject().put("fields", Sync.toFs(o).getJSONObject("mapValue").getJSONObject("fields"));
                    Repo.http("POST", "https://firestore.googleapis.com/v1/projects/" + Repo.fbProject + "/databases/(default)/documents/errores", body.toString(), 10000, tk);
                } catch (Throwable ignored) {
                }
            }
        });
    }
}

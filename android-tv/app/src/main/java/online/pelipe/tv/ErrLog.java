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
        // 2.78: motivo con el que Android cerró la app las últimas veces (TODAS, también las «normales») + rastro de pantallas de la sesión anterior
        StringBuilder exits = new StringBuilder();
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                android.app.ActivityManager am = (android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE);
                java.util.List<android.app.ApplicationExitInfo> l = am == null ? null : am.getHistoricalProcessExitReasons(c.getPackageName(), 0, 3);
                long seen = Repo.sp(c).getLong("exit_seen", 0);
                long maxTs = seen;
                if (l != null) {
                    for (android.app.ApplicationExitInfo x : l) {
                        if (x.getTimestamp() <= seen) continue;
                        maxTs = Math.max(maxTs, x.getTimestamp());
                        int r = x.getReason();
                        String nombre;
                        switch (r) {
                            case android.app.ApplicationExitInfo.REASON_LOW_MEMORY: nombre = "MEMORIA BAJA (la mató el sistema)"; break;
                            case android.app.ApplicationExitInfo.REASON_CRASH: nombre = "error de Java"; break;
                            case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE: nombre = "cierre NATIVO (códec/librería)"; break;
                            case android.app.ApplicationExitInfo.REASON_ANR: nombre = "ANR (no respondía)"; break;
                            case android.app.ApplicationExitInfo.REASON_SIGNALED: nombre = "señal del sistema"; break;
                            case android.app.ApplicationExitInfo.REASON_EXIT_SELF: nombre = "la app se cerró sola (exit)"; break;
                            case android.app.ApplicationExitInfo.REASON_USER_REQUESTED: nombre = "el usuario/sistema la cerró"; break;
                            case android.app.ApplicationExitInfo.REASON_USER_STOPPED: nombre = "detenida por el usuario"; break;
                            case android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: nombre = "fallo al iniciar"; break;
                            case android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: nombre = "uso excesivo de recursos"; break;
                            case android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED: nombre = "murió una dependencia"; break;
                            default: nombre = "otro (" + r + ")";
                        }
                        String desc = x.getDescription() == null ? "" : x.getDescription();
                        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US);
                        exits.append(f.format(new java.util.Date(x.getTimestamp()))).append(' ').append(nombre).append(" [").append(desc).append("] rss ").append(x.getRss() / 1024).append("MB imp ").append(x.getImportance()).append(" || ");
                    }
                }
                if (maxTs > seen) Repo.sp(c).edit().putLong("exit_seen", maxTs).apply();
            }
        } catch (Throwable ignored) {
        }
        try {
            String tr = Repo.sp(c).getString("trail", "");
            Repo.sp(c).edit().remove("trail").commit();
            if (!tr.isEmpty() || exits.length() > 0) {
                // 2.81: se guarda como pendiente y se envía con reintentos (al arrancar aún no hay red/sesión y antes se perdía en silencio)
                String nuevo = "SALIDAS: " + (exits.length() == 0 ? "(sin datos)" : exits) + "RASTRO: " + tr;
                String ant = Repo.sp(c).getString("rastro_pend", "");
                String todo = ant.isEmpty() ? nuevo : (nuevo + " ##ANTERIOR## " + ant);
                if (todo.length() > 3800) todo = todo.substring(0, 3800);
                Repo.sp(c).edit().putString("rastro_pend", todo).commit();
            }
            final android.os.Handler hh = new android.os.Handler(android.os.Looper.getMainLooper());
            final Context cc = c;
            for (long ms : new long[]{4000, 15000, 45000, 120000}) {
                hh.postDelayed(new Runnable() { @Override public void run() { flushPend(cc); } }, ms);
            }
        } catch (Throwable ignored) {
        }
        // el rastro de ESTA sesión empieza ahora
        if (c instanceof android.app.Application) {
            ((android.app.Application) c).registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
                private void t(android.app.Activity a, String ev) {
                    trail(c, a.getClass().getSimpleName().replace("Activity", "") + " " + ev);
                }

                @Override public void onActivityCreated(android.app.Activity a, android.os.Bundle b) { t(a, "creada"); }
                @Override public void onActivityStarted(android.app.Activity a) { t(a, "start"); }
                @Override public void onActivityResumed(android.app.Activity a) { t(a, "resume"); }
                @Override public void onActivityPaused(android.app.Activity a) { t(a, "pause"); }
                @Override public void onActivityStopped(android.app.Activity a) { t(a, "stop"); }
                @Override public void onActivitySaveInstanceState(android.app.Activity a, android.os.Bundle b) { }
                @Override public void onActivityDestroyed(android.app.Activity a) { t(a, a.isFinishing() ? "destroy(finishing)" : "destroy"); }
            });
            ((android.app.Application) c).registerComponentCallbacks(new android.content.ComponentCallbacks2() {
                @Override public void onTrimMemory(int level) { trail(c, "TRIM " + level); }
                @Override public void onConfigurationChanged(android.content.res.Configuration n) { }
                @Override public void onLowMemory() { trail(c, "LOWMEM"); }
            });
        }
        trail(c, "proceso nuevo");
        try {
            String prev = Repo.sp(c).getString("crash_last", null);
            if (prev != null) {
                // 2.82: la pila del error viaja por el canal con reintentos (antes se perdía por no haber red al arrancar)
                String ant2 = Repo.sp(c).getString("rastro_pend", "");
                String todo2 = "CRASH: " + (prev.length() > 1800 ? prev.substring(0, 1800) : prev) + (ant2.isEmpty() ? "" : " ##ANTERIOR## " + ant2);
                if (todo2.length() > 3800) todo2 = todo2.substring(0, 3800);
                Repo.sp(c).edit().remove("crash_last").putString("rastro_pend", todo2).commit();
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
                        if (k >= 6) break;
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

    /** 2.78: rastro de eventos (pantallas, memoria) de la sesión: se guarda en el teléfono y se envía al abrir la app la vez siguiente (tipo «rastro»). */
    static void trail(Context c, String ev) {
        try {
            android.content.SharedPreferences sp = Repo.sp(c);
            String old = sp.getString("trail", "");
            Runtime rt = Runtime.getRuntime();
            long usado = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
            String ln = new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US).format(new java.util.Date()) + " " + ev + " h" + usado + "/" + (rt.maxMemory() / (1024 * 1024));
            String[] parts = old.isEmpty() ? new String[0] : old.split(" ; ");
            StringBuilder sb = new StringBuilder();
            for (int i = Math.max(0, parts.length - 27); i < parts.length; i++) sb.append(parts[i]).append(" ; ");
            sb.append(ln);
            sp.edit().putString("trail", sb.toString()).commit();
        } catch (Throwable ignored) {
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
                    int mx = tipo.equals("rastro") ? 2000 : (tipo.equals("crash") || tipo.equals("salida")) ? 900 : 300;
                    o.put("detalle", d.length() > mx ? d.substring(0, mx) : d);
                    o.put("t", System.currentTimeMillis());
                    JSONObject body = new JSONObject().put("fields", Sync.toFs(o).getJSONObject("mapValue").getJSONObject("fields"));
                    Repo.http("POST", "https://firestore.googleapis.com/v1/projects/" + Repo.fbProject + "/databases/(default)/documents/errores", body.toString(), 10000, tk);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static volatile boolean flushing = false;

    /** 2.81: envía el «rastro» pendiente (guardado al arrancar); si no hay red o sesión aún, queda guardado y se reintenta. */
    static void flushPend(final Context c0) {
        final Context c = c0.getApplicationContext();
        final String d = Repo.sp(c).getString("rastro_pend", "");
        if (d.isEmpty() || flushing) return;
        flushing = true;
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
                    o.put("tipo", "rastro");
                    o.put("peli", "app");
                    o.put("ep", "");
                    o.put("pos", 0);
                    o.put("red", red(c));
                    o.put("equipo", (Ui.tv(c) ? "TV" : "Celular") + " · " + Build.MODEL);
                    o.put("ver", ver);
                    o.put("fuente", "app");
                    o.put("detalle", d.length() > 3800 ? d.substring(0, 3800) : d);
                    o.put("t", System.currentTimeMillis());
                    JSONObject body = new JSONObject().put("fields", Sync.toFs(o).getJSONObject("mapValue").getJSONObject("fields"));
                    Repo.http("POST", "https://firestore.googleapis.com/v1/projects/" + Repo.fbProject + "/databases/(default)/documents/errores", body.toString(), 10000, tk);
                    Repo.sp(c).edit().remove("rastro_pend").commit();
                } catch (Throwable ignored) {
                } finally {
                    flushing = false;
                }
            }
        });
    }
}

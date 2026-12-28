package online.pelipe.tv;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

/**
 * Avisos de contenido nuevo en el celular (2.63). Cada ~6 horas revisa el catálogo y, si hay títulos que antes no estaban,
 * muestra una notificación que abre la ficha. No usa Firebase Messaging: es una revisión periódica del propio teléfono,
 * por eso el aviso puede tardar unas horas. La primera vez solo memoriza lo que ya existe (no avisa de todo el catálogo).
 */
public class Novedades extends JobService {
    private static final int JOB_ID = 6301;

    static void programar(Context c) {
        try {
            if (Build.VERSION.SDK_INT < 21 || c.getPackageManager().hasSystemFeature("android.software.leanback")) return; // solo celular
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            for (JobInfo ji : js.getAllPendingJobs()) if (ji.getId() == JOB_ID) return;
            js.schedule(new JobInfo.Builder(JOB_ID, new ComponentName(c, Novedades.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(6L * 3600L * 1000L)
                    .setPersisted(true)
                    .build());
        } catch (Throwable ignored) {
        }
    }

    /** Android 13+: pide el permiso de notificaciones una sola vez (celular). */
    static void pedirPermiso(android.app.Activity a) {
        try {
            if (Build.VERSION.SDK_INT >= 33 && !a.getPackageManager().hasSystemFeature("android.software.leanback")
                    && a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED
                    && !Repo.sp(a).getBoolean("notif_asked", false)) {
                Repo.sp(a).edit().putBoolean("notif_asked", true).apply();
                a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 78);
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean onStartJob(final JobParameters p) {
        final Context app = getApplicationContext();
        final boolean[] fin = {false};
        final Runnable done = new Runnable() {
            @Override
            public void run() {
                if (fin[0]) return;
                fin[0] = true;
                jobFinished(p, false);
            }
        };
        try {
            Repo.loadConfig(app, new Runnable() {
                @Override
                public void run() {
                    Repo.load(app, true, new Repo.Listener() {
                        @Override
                        public void onData() {
                            revisar(app);
                        }

                        @Override
                        public void onError(String msg) {
                            done.run();
                        }
                    });
                }
            });
        } catch (Throwable e) {
            done.run();
        }
        Repo.MAIN.postDelayed(done, 25000);
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters p) {
        return true;
    }

    private static synchronized void revisar(Context c) {
        try {
            Set<String> now = new HashSet<String>();
            JSONObject primero = null;
            int nuevos = 0;
            String saved = Repo.sp(c).getString("nov_ids", "");
            Set<String> antes = new HashSet<String>();
            for (String s : saved.split(",")) if (!s.isEmpty()) antes.add(s);
            for (JSONObject o : Repo.all) {
                String id = Repo.id(o);
                if (id == null || id.isEmpty()) continue;
                now.add(id);
                if (!saved.isEmpty() && !antes.contains(id) && !yaAvisado(c, id)) {
                    nuevos++;
                    if (primero == null) primero = o;
                }
            }
            if (now.isEmpty()) return; // catálogo aún no cargado: no tocar lo guardado
            StringBuilder sb = new StringBuilder();
            for (String s : now) {
                if (sb.length() > 0) sb.append(',');
                sb.append(s);
            }
            Repo.sp(c).edit().putString("nov_ids", sb.toString()).apply();
            if (primero != null && nuevos > 0) avisar(c, primero, nuevos);
            avisarPedidos(c);
        } catch (Throwable ignored) {
        }
    }

    /** 2.90: si algo que pediste ya está en el catálogo, aviso «Ya está lo que pediste» que abre directo su ficha (una vez por título). */
    private static void avisarPedidos(Context c) {
        try {
            if (Repo.modoNinos) return;
            for (JSONObject p : Pedidos.pendientes(c, Repo.all)) {
                String id = Repo.id(p);
                if (id == null || id.isEmpty() || !marcarAvisado(c, "ped_" + Pedidos.clave(c, p))) continue;
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (nm == null) return;
                String ch = "novedades";
                if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(ch, "Novedades", NotificationManager.IMPORTANCE_DEFAULT));
                Intent open = new Intent(c, MainActivity.class).setAction("online.pelipe.tv.OPEN").putExtra("open_id", id)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE : PendingIntent.FLAG_UPDATE_CURRENT;
                PendingIntent pi = PendingIntent.getActivity(c, 6303, open, fl);
                Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
                b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(Pedidos.epNuevo(c, p) != null ? "Episodio nuevo" : "Ya está lo que pediste").setContentText(Repo.titulo(p) + (Pedidos.epNuevo(c, p) != null ? ": ya puedes ver el episodio nuevo" : " ya está disponible"))
                        .setContentIntent(pi).setAutoCancel(true);
                nm.notify(6303, b.build());
                return; // un aviso por revisión; el resto sale en la siguiente
            }
        } catch (Throwable ignored) {
        }
    }

    /** Aviso instantáneo desde FCM: o trae solo id y titulo (no depende del catálogo cargado). */
    static void avisarPush(Context c, JSONObject o) {
        avisarSync(c, o, 1); // ya estamos en el hilo de FCM
    }

    /** Desde la revisión periódica: la imagen se baja en segundo plano. */
    private static void avisar(final Context c, final JSONObject o, final int n) {
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                avisarSync(c, o, n);
            }
        });
    }

    private static android.graphics.Bitmap bajar(String u) {
        try {
            if (u == null || !u.startsWith("http")) return null;
            java.net.HttpURLConnection h = (java.net.HttpURLConnection) new java.net.URL(u).openConnection();
            h.setConnectTimeout(6000);
            h.setReadTimeout(8000);
            java.io.InputStream in = h.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) > 0 && bo.size() < 6000000) bo.write(buf, 0, r);
            in.close();
            byte[] b = bo.toByteArray();
            android.graphics.BitmapFactory.Options op = new android.graphics.BitmapFactory.Options();
            op.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length, op);
            int s = 1;
            while (op.outWidth / (s * 2) >= 1024) s *= 2;
            op = new android.graphics.BitmapFactory.Options();
            op.inSampleSize = s;
            return android.graphics.BitmapFactory.decodeByteArray(b, 0, b.length, op);
        } catch (Throwable e) {
            return null;
        }
    }

    /** Ids ya avisados (últimos 60), compartidos por el aviso push y la revisión periódica. */
    private static synchronized boolean yaAvisado(Context c, String id) {
        if (id == null || id.isEmpty()) return false;
        return ("," + Repo.sp(c).getString("nov_av", "") + ",").contains("," + id + ",");
    }

    /** true si es la primera vez que se avisa este id (y lo anota); false si ya se había avisado. */
    private static synchronized boolean marcarAvisado(Context c, String id) {
        if (id == null || id.isEmpty()) return true;
        if (yaAvisado(c, id)) return false;
        String[] a = Repo.sp(c).getString("nov_av", "").split(",");
        StringBuilder sb = new StringBuilder();
        int desde = Math.max(0, a.length - 59);
        for (int i = desde; i < a.length; i++) if (!a[i].isEmpty()) sb.append(a[i]).append(',');
        sb.append(id);
        Repo.sp(c).edit().putString("nov_av", sb.toString()).apply();
        return true;
    }

    private static void avisarSync(Context c, JSONObject o, int n) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        // 2.66: el mismo título no se avisa dos veces (antes llegaba por push y luego otra vez por la revisión periódica)
        String nid = o.optString("id").isEmpty() ? Repo.id(o) : o.optString("id");
        if (!marcarAvisado(c, nid)) return;
        String ch = "novedades";
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(new NotificationChannel(ch, "Novedades", NotificationManager.IMPORTANCE_DEFAULT));
        Intent open = new Intent(c, MainActivity.class).setAction("online.pelipe.tv.OPEN").putExtra("open_id", o.optString("id").isEmpty() ? Repo.id(o) : o.optString("id"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int fl = Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE : PendingIntent.FLAG_UPDATE_CURRENT;
        PendingIntent pi = PendingIntent.getActivity(c, 6302, open, fl);
        String t = o.has("titulo") ? o.optString("titulo") : Repo.titulo(o);
        String texto = n == 1 ? t : t + " y " + (n - 1) + " más";
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, ch) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Nuevo en Pelipe").setContentText(texto)
                .setContentIntent(pi).setAutoCancel(true);
        // Imagen: fondo (horizontal) o, si no hay, la portada
        String img = o.optString("img");
        if (img.isEmpty()) img = Repo.fondo(o);
        if (img == null || img.isEmpty()) img = Repo.poster(o);
        android.graphics.Bitmap bm = bajar(img);
        if (bm != null) {
            b.setLargeIcon(bm);
            b.setStyle(new Notification.BigPictureStyle().bigPicture(bm).bigLargeIcon((android.graphics.Bitmap) null));
        }
        nm.notify(6301, b.build());
    }
}

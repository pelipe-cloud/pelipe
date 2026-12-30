package online.pelipe.tv;

import android.content.Context;
import android.os.Build;

import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.analytics.AnalyticsListener;
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector;

/**
 * 2.68: ayudas para los videos de fondo (teasers). Limita la calidad que se decodifica (720p) y, si un teaser va a tirones
 * (cuadros perdidos o pausas repetidas), lo corta y lo recuerda para no volver a ponerlo en ese título en este equipo.
 */
final class Teaser {
    private Teaser() {
    }

    static ExoPlayer build(Context c) {
        DefaultTrackSelector ts = new DefaultTrackSelector(c);
        ts.setParameters(ts.buildUponParameters().setMaxVideoSize(1280, 720).setMaxVideoBitrate(3000000));
        return new ExoPlayer.Builder(c).setTrackSelector(ts).build();
    }

    /** URL del teaser de un titulo (campo "teaser" o teasers/<id>.mp4 en R2); null si ya se sabe que no tiene. */
    static String url(Context c, org.json.JSONObject o) {
        String u = Repo.str(o, "teaser");
        if (u != null && u.startsWith("http")) return u;
        String sv = Repo.sp(c).getString("teaser_ids", "");
        if (!sv.isEmpty() && !("," + sv + ",").contains("," + Repo.id(o) + ",")) return null;
        return "https://media.pelipe.online/teasers/" + Repo.id(o) + ".mp4?d=" + (System.currentTimeMillis() / 86400000L);
    }

    private static final java.util.Map<String, Long> NO_HAY = new java.util.concurrent.ConcurrentHashMap<String, Long>();

    /**
     * 3.13: el título no está en la lista de teasers (index.json puede ir atrasada). Se pregunta a R2 si el archivo existe; si está, se anota
     * y se ejecuta `si` en el hilo principal. Si no está, no se vuelve a preguntar en una hora.
     */
    static void comprobar(Context c0, final String id, final Runnable si) {
        Long t = NO_HAY.get(id);
        if (id.isEmpty() || t != null && System.currentTimeMillis() - t < 3600000L) return;
        NO_HAY.put(id, System.currentTimeMillis());
        final Context c = c0.getApplicationContext();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    Repo.http("HEAD", "https://media.pelipe.online/teasers/" + id + ".mp4?d=" + (System.currentTimeMillis() / 86400000L), null, 8000);
                } catch (Throwable e) {
                    return; // 404 o sin internet: queda la imagen
                }
                NO_HAY.remove(id);
                Repo.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        String sv = Repo.sp(c).getString("teaser_ids", "");
                        if (!("," + sv + ",").contains("," + id + ",")) Repo.sp(c).edit().putString("teaser_ids", sv.isEmpty() ? id : sv + "," + id).apply();
                        si.run();
                    }
                });
            }
        });
    }

    static boolean malo(Context c, String id) {
        // 2.69: al instalar una versión nueva (o un teaser rehecho) se vuelve a probar: la lista de «malos» se borra
        try {
            long v = Build.VERSION.SDK_INT >= 28 ? c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode() : c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
            if (Repo.sp(c).getLong("teaser_mal_v", 0) != v) Repo.sp(c).edit().remove("teaser_mal").putLong("teaser_mal_v", v).apply();
        } catch (Throwable ignored) {
        }
        // 2.99: un teaser marcado HDR solo se descarta 3 horas (al rehacerlo en SDR vuelve a probarse solo)
        long th = Repo.sp(c).getLong("teaser_hdr_" + id, 0);
        if (th > 0 && System.currentTimeMillis() - th < 3 * 3600000L) return true;
        return ("," + Repo.sp(c).getString("teaser_mal", "") + ",").contains("," + id + ",");
    }

    private static void marcarMalo(Context c, String id) {
        String v = Repo.sp(c).getString("teaser_mal", "");
        if (("," + v + ",").contains("," + id + ",")) return;
        Repo.sp(c).edit().putString("teaser_mal", v.isEmpty() ? id : v + "," + id).apply();
    }

    /** Vigila el teaser: si pierde muchos cuadros o se pausa a repetición, llama a `abort` (hilo principal) y lo marca como malo. */
    static void vigilar(final Context c, final ExoPlayer p, final String id, final String titulo, final boolean recordar, final Runnable abort) {
        final int[] dropped = {0};
        final int[] stalls = {0};
        final boolean[] first = {false};
        final boolean[] done = {false};
        final long[] t0 = {0}; // 2.97: los primeros segundos tras el primer cuadro no cuentan (el equipo aun carga la ficha)
        final Runnable cut = new Runnable() {
            @Override
            public void run() {
                if (done[0]) return;
                done[0] = true;
                if (recordar) { // 2.97: solo se descarta para siempre si falla 3 veces (antes bastaba una)
                    int n = Repo.sp(c).getInt("teaser_strk_" + id, 0) + 1;
                    Repo.sp(c).edit().putInt("teaser_strk_" + id, n).apply();
                    if (n >= 3) marcarMalo(c, id);
                }
                ErrLog.report(c, "preview-lento", titulo, "", 0, "cuadros=" + dropped[0] + " pausas=" + stalls[0]);
                abort.run();
            }
        };
        p.addAnalyticsListener(new AnalyticsListener() {
            @Override
            public void onDroppedVideoFrames(AnalyticsListener.EventTime t, int n, long ms) {
                if (!first[0] || System.currentTimeMillis() - t0[0] < 4000) return;
                dropped[0] += n;
                if (dropped[0] >= 60) Repo.MAIN.post(cut);
            }
        });
        p.addListener(new Player.Listener() {
            @Override
            public void onRenderedFirstFrame() {
                first[0] = true;
                t0[0] = System.currentTimeMillis();
                // 2.98: un teaser marcado HDR (PQ/HLG: salio de un original Dolby Vision/HDR10 sin pasar a SDR) va a tirones en el TV Box: se corta ya y no se vuelve a poner
                try {
                    androidx.media3.common.Format vf = p.getVideoFormat();
                    if (vf != null && vf.colorInfo != null && (vf.colorInfo.colorTransfer == androidx.media3.common.C.COLOR_TRANSFER_ST2084 || vf.colorInfo.colorTransfer == androidx.media3.common.C.COLOR_TRANSFER_HLG) && !done[0]) {
                        done[0] = true;
                        if (recordar) Repo.sp(c).edit().putLong("teaser_hdr_" + id, System.currentTimeMillis()).apply();
                        ErrLog.report(c, "preview-hdr", titulo, "", 0, "teaser HDR (rehacer con hacer-teaser.ps1)");
                        Repo.MAIN.post(abort);
                    }
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_BUFFERING && first[0] && System.currentTimeMillis() - t0[0] >= 3000) {
                    stalls[0]++;
                    if (stalls[0] >= 4) Repo.MAIN.post(cut);
                }
            }
        });
    }
}

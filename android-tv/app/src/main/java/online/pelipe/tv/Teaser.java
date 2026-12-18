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

    static boolean malo(Context c, String id) {
        // 2.69: al instalar una versión nueva (o un teaser rehecho) se vuelve a probar: la lista de «malos» se borra
        try {
            long v = Build.VERSION.SDK_INT >= 28 ? c.getPackageManager().getPackageInfo(c.getPackageName(), 0).getLongVersionCode() : c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
            if (Repo.sp(c).getLong("teaser_mal_v", 0) != v) Repo.sp(c).edit().remove("teaser_mal").putLong("teaser_mal_v", v).apply();
        } catch (Throwable ignored) {
        }
        return ("," + Repo.sp(c).getString("teaser_mal", "") + ",").contains("," + id + ",");
    }

    private static void marcarMalo(Context c, String id) {
        String v = Repo.sp(c).getString("teaser_mal", "");
        if (("," + v + ",").contains("," + id + ",")) return;
        Repo.sp(c).edit().putString("teaser_mal", v.isEmpty() ? id : v + "," + id).apply();
    }

    /** Vigila el teaser: si pierde muchos cuadros o se pausa a repetición, llama a `abort` (hilo principal) y lo marca como malo. */
    static void vigilar(final Context c, ExoPlayer p, final String id, final String titulo, final boolean recordar, final Runnable abort) {
        final int[] dropped = {0};
        final int[] stalls = {0};
        final boolean[] first = {false};
        final boolean[] done = {false};
        final Runnable cut = new Runnable() {
            @Override
            public void run() {
                if (done[0]) return;
                done[0] = true;
                if (recordar) marcarMalo(c, id); // 2.90: al volver del reproductor no se marca para siempre (el equipo venía ocupado)
                ErrLog.report(c, "preview-lento", titulo, "", 0, "cuadros=" + dropped[0] + " pausas=" + stalls[0]);
                abort.run();
            }
        };
        p.addAnalyticsListener(new AnalyticsListener() {
            @Override
            public void onDroppedVideoFrames(AnalyticsListener.EventTime t, int n, long ms) {
                dropped[0] += n;
                if (dropped[0] >= 30) Repo.MAIN.post(cut);
            }
        });
        p.addListener(new Player.Listener() {
            @Override
            public void onRenderedFirstFrame() {
                first[0] = true;
            }

            @Override
            public void onPlaybackStateChanged(int st) {
                if (st == Player.STATE_BUFFERING && first[0]) {
                    stalls[0]++;
                    if (stalls[0] >= 2) Repo.MAIN.post(cut);
                }
            }
        });
    }
}

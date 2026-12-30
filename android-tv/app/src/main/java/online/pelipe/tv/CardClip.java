package online.pelipe.tv;

import android.app.Activity;
import android.graphics.Outline;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;

import org.json.JSONObject;

/**
 * 2.98 (TV): al quedarse unos segundos sobre la tarjeta de «Continuar viendo» se reproduce, mudo, un fragmento breve
 * del video de fondo (teaser) del titulo dentro de la propia tarjeta. NO cuenta como reproduccion: no guarda progreso,
 * no suma minutos ni vistas. Si el titulo no tiene teaser (o va a tirones / es HDR) no pasa nada y queda la imagen.
 */
final class CardClip {
    private CardClip() {
    }

    private static final long ESPERA = 2500;   // tiempo quieto sobre la tarjeta antes de empezar
    private static final long DURA = 8000;     // cuanto dura el fragmento
    private static ExoPlayer pl;
    private static TextureView tex;
    private static FrameLayout host;
    private static Runnable pend;
    private static Runnable fin;

    static void focus(final Activity a, final FrameLayout frame, final JSONObject o, boolean has) {
        detener();
        if (!has) return;
        pend = new Runnable() {
            @Override
            public void run() {
                pend = null;
                if (frame.isFocused() && frame.isAttachedToWindow() && !a.isFinishing()) iniciar(a, frame, o);
            }
        };
        Repo.MAIN.postDelayed(pend, ESPERA);
    }

    static void detener() {
        if (pend != null) {
            Repo.MAIN.removeCallbacks(pend);
            pend = null;
        }
        if (fin != null) {
            Repo.MAIN.removeCallbacks(fin);
            fin = null;
        }
        if (pl != null) {
            try {
                pl.release();
            } catch (Throwable ignored) {
            }
            pl = null;
        }
        if (tex != null && host != null) {
            try {
                tex.animate().cancel();
                host.removeView(tex);
            } catch (Throwable ignored) {
            }
        }
        tex = null;
        host = null;
    }

    private static void iniciar(final Activity a, final FrameLayout frame, final JSONObject o) {
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) a.getSystemService(Activity.CONNECTIVITY_SERVICE);
            if (cm != null && cm.isActiveNetworkMetered()) return;
        } catch (Throwable ignored) {
        }
        String id = Repo.id(o);
        if (Teaser.malo(a, id)) return;
        String u = Teaser.url(a, o);
        if (u == null) {
            Teaser.comprobar(a, id, new Runnable() {
                @Override
                public void run() {
                    if (pl == null && pend == null && frame.isFocused() && frame.isAttachedToWindow() && !a.isFinishing()) iniciar(a, frame, o);
                }
            });
            return;
        }
        View img = frame.getChildAt(0);
        if (img == null || img.getWidth() <= 0 || img.getHeight() <= 0) return;
        final float rad = Ui.dp(a, 6);
        final TextureView t = new TextureView(a);
        t.setAlpha(0f);
        t.setFocusable(false);
        t.setClickable(false);
        t.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline out) {
                out.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
            }
        });
        t.setClipToOutline(true);
        frame.addView(t, 1, new FrameLayout.LayoutParams(img.getWidth(), img.getHeight()));
        ExoPlayer p = Teaser.build(a);
        p.setVolume(0f);
        p.setRepeatMode(Player.REPEAT_MODE_OFF);
        pl = p;
        tex = t;
        host = frame;
        Teaser.vigilar(a, p, id, Repo.titulo(o), false, new Runnable() {
            @Override
            public void run() {
                detener();
            }
        });
        p.setVideoTextureView(t);
        p.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(androidx.media3.common.VideoSize vs) {
                if (vs.width <= 0 || vs.height <= 0 || t.getWidth() <= 0 || t.getHeight() <= 0) return;
                float w = t.getWidth(), h = t.getHeight();
                float va = (float) vs.width / vs.height, b = w / h;
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.setScale(va > b ? va / b : 1f, va > b ? 1f : b / va, w / 2f, h / 2f);
                t.setTransform(m);
            }

            @Override
            public void onRenderedFirstFrame() {
                if (t != tex) return;
                t.animate().alpha(1f).setDuration(400).start();
                if (fin == null) {
                    fin = new Runnable() {
                        @Override
                        public void run() {
                            fin = null;
                            if (t != tex) return;
                            t.animate().alpha(0f).setDuration(400).withEndAction(new Runnable() {
                                @Override
                                public void run() {
                                    if (t == tex) detener();
                                }
                            }).start();
                        }
                    };
                    Repo.MAIN.postDelayed(fin, DURA);
                }
            }

            @Override
            public void onPlayerError(PlaybackException e) {
                Repo.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (t == tex) detener();
                    }
                });
            }
        });
        p.setMediaItem(MediaItem.fromUri(u));
        p.prepare();
        p.play();
    }
}

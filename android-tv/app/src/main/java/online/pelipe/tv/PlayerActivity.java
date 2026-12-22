package online.pelipe.tv;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Format;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.AspectRatioFrameLayout;
import androidx.media3.ui.PlayerView;

import com.bumptech.glide.Glide;
import android.text.TextUtils;
import org.json.JSONObject;

import java.util.List;

/** Reproductor nativo (ExoPlayer) para videos .mp4 / .webm / HLS. Se maneja con flechas, OK y Atrás. */
public class PlayerActivity extends AppCompatActivity {
    private ExoPlayer player;
    private PlayerView pv;
    private TextView titleTv, hintTv, errTv, infoTv;
    private LinearLayout errBox;
    private final Handler h = new Handler(Looper.getMainLooper());
    private JSONObject it;
    private String id, lang;
    private int season, ep;
    private boolean ended = false;
    // Intro y créditos (marcas del panel web) + siguiente episodio con cuenta regresiva
    private double introA = -1, introB = -1, finD = -1;
    private TextView introBtn, nextCount;
    private LinearLayout nextBox;
    private TextView nextYes;
    private android.widget.ProgressBar nextBar;
    private android.widget.ImageView nextImg;
    private TextView nextTitleTv;
    private boolean nextCancelled = false;
    private Repo.Ep nextEp;
    private int nextSeason;
    // Miniaturas al adelantar/atrasar (2.55): hojas "<video>-thumbs-N.jpg" de 10x10 cuadros, uno cada 10 s (las genera miniaturas.ps1)
    private String thumbBase = null;
    private android.widget.ImageView prevImg;
    private TextView prevTime;
    private LinearLayout prevBox;
    private final java.util.LinkedHashMap<Integer, android.graphics.Bitmap> sheets = new java.util.LinkedHashMap<Integer, android.graphics.Bitmap>();
    private final java.util.HashSet<Integer> sheetBusy = new java.util.HashSet<Integer>();
    private final java.util.HashSet<Integer> sheetMissing = new java.util.HashSet<Integer>();
    private int lastTile = -1;
    // 2.62: velocidad, temporizador de apagado y registro de paradas
    private static final float[] SPEEDS = {0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f};
    private static final int[] SLEEPS = {0, 30, 60, 120};
    private int spIdx = 1, slIdx = 0;
    private LinearLayout optsRow;
    private TextView spBtn, slBtn, szBtn;
    private boolean hadReady = false;
    private boolean audAplicado = false, audPistaHecha = false;
    private long stallStart = 0, seekAt = 0, stallMs = 0;
    private int stallN = 0;
    private final Runnable sleepWarn = new Runnable() {
        @Override
        public void run() {
            hint("Se apagará en 1 minuto");
        }
    };
    private final Runnable sleepNow = new Runnable() {
        @Override
        public void run() {
            save();
            if (player != null) {
                player.pause();
                player.setVolume(1f);
            }
            finish();
        }
    };
    /** 2.90: en los últimos 30 s del temporizador el volumen baja poco a poco (cada segundo). */
    private long sleepAt = 0;
    private final Runnable sleepFade = new Runnable() {
        @Override
        public void run() {
            if (player == null || sleepAt <= 0) return;
            long left = sleepAt - System.currentTimeMillis();
            if (left <= 0) return;
            if (left <= 30000) player.setVolume(Math.max(0.05f, left / 30000f));
            h.postDelayed(this, 1000);
        }
    };

    /** 2.66: estilo de plataforma de streaming: botón translúcido y, al enfocarlo, blanco con texto oscuro. */
    private void styleChip(TextView t) {
        android.graphics.drawable.GradientDrawable on = new android.graphics.drawable.GradientDrawable();
        on.setCornerRadius(Ui.dp(this, 18));
        on.setColor(0xFF2EC4B6); // 2.90: foco turquesa (antes blanco)
        android.graphics.drawable.GradientDrawable off = new android.graphics.drawable.GradientDrawable();
        off.setCornerRadius(Ui.dp(this, 18));
        off.setColor(0x33FFFFFF);
        android.graphics.drawable.StateListDrawable sl = new android.graphics.drawable.StateListDrawable();
        sl.addState(new int[]{android.R.attr.state_focused}, on);
        sl.addState(new int[]{android.R.attr.state_pressed}, on);
        sl.addState(new int[0], off);
        t.setBackground(sl);
        t.setTextColor(new android.content.res.ColorStateList(
                new int[][]{new int[]{android.R.attr.state_focused}, new int[]{android.R.attr.state_pressed}, new int[0]},
                new int[]{0xFF06201D, 0xFF06201D, 0xFFFFFFFF}));
        t.setFocusable(true);
        t.setClickable(true);
    }

    private String logTitle() {
        String t = it == null ? "" : Repo.titulo(it);
        return t.isEmpty() ? String.valueOf(id) : t;
    }

    private String logEp() {
        return season > 0 ? season + "x" + ep : "";
    }

    /** Al salir: si hubo varias paradas o largas, se anota una sola vez con el resumen. */
    private void reportStalls() {
        if (stallN >= 2 || stallMs >= 10000) {
            long pos = player == null ? 0 : player.getCurrentPosition() / 1000;
            ErrLog.report(this, "parada", logTitle(), logEp(), pos, stallN + " paradas, " + (stallMs / 1000) + " s en total");
        }
        stallN = 0;
        stallMs = 0;
    }

    /** 2.93: en vez de la tuerca, la bandera del idioma actual; cambia de idioma sin salir al detalle. */
    private boolean modoIdioma = false;

    private java.util.List<Repo.Srv> opcionesIdioma() {
        java.util.List<Repo.Srv> out = new java.util.ArrayList<Repo.Srv>();
        try {
            java.util.List<Repo.Srv> src = null;
            if (it != null && Repo.isSerie(it) && season > 0) {
                Repo.Ep e0 = Nav.findEp(Repo.seasons(it), season, ep);
                if (e0 != null) src = e0.srv;
            } else if (it != null) {
                src = Repo.servers(it);
            }
            if (src == null) return out;
            java.util.Set<String> vistos = new java.util.HashSet<String>();
            for (Repo.Srv sv : src) {
                if (!sv.direct || sv.lang == null || !vistos.add(sv.lang)) continue;
                out.add(sv);
            }
            java.util.Collections.sort(out, new java.util.Comparator<Repo.Srv>() {
                @Override
                public int compare(Repo.Srv a, Repo.Srv b) {
                    int x = Repo.LANGS.indexOf(a.lang), y = Repo.LANGS.indexOf(b.lang);
                    return (x < 0 ? 99 : x) - (y < 0 ? 99 : y);
                }
            });
        } catch (Throwable ignored) {
        }
        return out;
    }

    private android.graphics.Bitmap flagBitmap(String emoji) {
        int px = Ui.dp(this, 34); // 2.95: un poco mas pequena
        android.graphics.Bitmap bm = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(bm);
        android.graphics.Path circ = new android.graphics.Path();
        circ.addCircle(px / 2f, px / 2f, px / 2f, android.graphics.Path.Direction.CW);
        c.clipPath(circ); // 2.93: la bandera rellena todo el circulo
        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        pt.setTextSize(px * 1.25f);
        pt.setTextAlign(android.graphics.Paint.Align.CENTER);
        android.graphics.Paint.FontMetrics fm = pt.getFontMetrics();
        c.drawText(emoji, px / 2f, px / 2f - (fm.ascent + fm.descent) / 2f, pt);
        return bm;
    }

    /** Muestra la bandera si el episodio/película tiene 2 o más idiomas; si no, la tuerca de siempre (o nada con un MP4 de dos audios). */
    private void botonIdioma() {
        if (!(gearView instanceof android.widget.ImageView)) return;
        android.widget.ImageView g = (android.widget.ImageView) gearView;
        java.util.List<Repo.Srv> ops = opcionesIdioma();
        String f = Repo.flag(lang).trim();
        if (ops.size() >= 2 && !f.isEmpty()) {
            modoIdioma = true;
            g.setPadding(Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7), Ui.dp(this, 7));
            g.setImageBitmap(flagBitmap(f));
            g.setContentDescription("Cambiar idioma");
            g.setVisibility(View.VISIBLE);
        } else {
            modoIdioma = false;
            g.setPadding(Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 9), Ui.dp(this, 9));
            g.setImageResource(R.drawable.ic_pl_settings);
            g.setContentDescription("Ajustes");
            g.setVisibility(pistaAudio < 0 && pistasAudio() >= 2 ? View.VISIBLE : View.GONE); // 2.95: sin nada que elegir no hay tuerca
        }
        // 3.04: sin tuerca ni bandera, 1x / Apagar / Aa ocupan su lugar pegados a la derecha
        if (optsRow != null && optsRow.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams op = (FrameLayout.LayoutParams) optsRow.getLayoutParams();
            int mr = Ui.dp(this, g.getVisibility() == View.VISIBLE ? 84 : 28);
            if (op.rightMargin != mr) {
                op.rightMargin = mr;
                optsRow.setLayoutParams(op);
            }
        }
    }

    /** Cantidad de pistas de audio reproducibles del video actual. */
    private int pistasAudio() {
        int n = 0;
        try {
            if (player != null) {
                for (androidx.media3.common.Tracks.Group g : player.getCurrentTracks().getGroups()) {
                    if (g.getType() == androidx.media3.common.C.TRACK_TYPE_AUDIO && g.isSupported()) n++;
                }
            }
        } catch (Throwable ignored) {
        }
        return n;
    }

    private void idiomaMenu() {
        if (player == null) return;
        h.removeCallbacks(autoHide);
        Ui.tipCerrar();
        final java.util.List<Repo.Srv> ops = opcionesIdioma();
        if (ops.size() < 2) {
            hint("No hay otros idiomas");
            armAutoHide();
            return;
        }
        String[] names = new String[ops.size()];
        int sel = 0;
        for (int i = 0; i < ops.size(); i++) {
            names[i] = Repo.flag(ops.get(i).lang) + Repo.langLabel(ops.get(i).lang);
            if (ops.get(i).lang.equals(lang)) sel = i;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Cambiar idioma")
                .setSingleChoiceItems(names, sel, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        d.dismiss();
                        Repo.Srv sv = ops.get(which);
                        if (sv.lang.equals(lang) || player == null) return;
                        try {
                            long pos = Math.max(0, player.getCurrentPosition() / 1000);
                            long dur = Math.max(0, player.getDuration() / 1000);
                            lang = sv.lang;
                            Repo.setLang(PlayerActivity.this, sv.lang);
                            try { if (id != null) Repo.up(PlayerActivity.this).edit().putString("lg_" + id, sv.lang).apply(); } catch (Throwable ignored) { } // 2.95: se recuerda por titulo
                            if (id != null && pos > 10) Repo.putProg(PlayerActivity.this, id, pos, dur, season, ep); // vuelve al mismo minuto (3.00: ya con el idioma nuevo)
                            load(sv.url);
                        } catch (Throwable ignored) {
                        }
                    }
                })
                .setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(android.content.DialogInterface d) {
                        armAutoHide();
                    }
                })
                .show();
    }

    /** 2.88: lista de pistas de audio (reemplaza el menú de la tuerca, que traía también la velocidad). */
    /** 3.00: nombre que se muestra de una pista de audio (etiqueta, idioma o «Audio N»). */
    private static String nombrePista(androidx.media3.common.Tracks.Group g, int idx) {
        Format f = g.getTrackFormat(0);
        String n = f.label;
        if (n == null && f.language != null && !"und".equals(f.language)) n = new java.util.Locale(f.language).getDisplayLanguage();
        if (n == null || n.isEmpty()) n = "Audio " + (idx + 1);
        return n;
    }

    private void audioMenu() {
        if (player == null) return;
        h.removeCallbacks(autoHide);
        Ui.tipCerrar();
        final java.util.List<androidx.media3.common.Tracks.Group> gs = new java.util.ArrayList<>();
        final java.util.List<String> names = new java.util.ArrayList<>();
        int sel = 0;
        for (androidx.media3.common.Tracks.Group g : player.getCurrentTracks().getGroups()) {
            if (g.getType() != androidx.media3.common.C.TRACK_TYPE_AUDIO || !g.isSupported()) continue;
            String n = nombrePista(g, gs.size());
            if (g.isSelected()) sel = gs.size();
            gs.add(g);
            names.add(n);
        }
        if (gs.size() < 2) {
            hint("No hay otras pistas de audio");
            armAutoHide();
            return;
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle("Audio")
                .setSingleChoiceItems(names.toArray(new String[0]), sel, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        try {
                            androidx.media3.common.Tracks.Group g = gs.get(which);
                            try { // 2.90: recuerda el audio elegido para esta serie/película (3.00: también por nombre y posición, por si la pista no trae idioma)
                                String lg = g.getTrackFormat(0).language;
                                if (id != null) {
                                    Repo.up(PlayerActivity.this).edit()
                                            .putString("aud_" + id, (lg != null && !"und".equals(lg)) ? lg : "")
                                            .putString("audn_" + id, names.get(which))
                                            .putInt("audi_" + id, which).apply();
                                    long pp = Math.max(0, player.getCurrentPosition() / 1000);
                                    if (pp > 10) Repo.putProg(PlayerActivity.this, id, pp, Math.max(0, player.getDuration() / 1000), season, ep); // sube también la elección
                                }
                            } catch (Throwable ignored2) {
                            }
                            player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                    .setOverrideForType(new androidx.media3.common.TrackSelectionOverride(g.getMediaTrackGroup(), 0)).build());
                        } catch (Throwable ignored) {
                        }
                        d.dismiss();
                    }
                })
                .setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
                    @Override
                    public void onDismiss(android.content.DialogInterface d) {
                        armAutoHide();
                    }
                })
                .show();
    }

    private static final float[] SUBSZ = {0.75f, 1f, 1.4f, 1.9f};
    private static final String[] SUBSZ_N = {"pequeno", "mediano", "grande", "muy grande"};
    private int subSz = 1;

    private void aplicaSubSz() {
        try {
            androidx.media3.ui.SubtitleView sv = pv == null ? null : pv.getSubtitleView();
            if (sv != null) sv.setFractionalTextSize(androidx.media3.ui.SubtitleView.DEFAULT_TEXT_SIZE_FRACTION * SUBSZ[subSz]);
            if (szBtn != null) szBtn.setText(subSz == 1 ? "Aa" : "Aa " + (subSz == 0 ? "-" : subSz == 2 ? "+" : "++"));
        } catch (Throwable ignored) {
        }
    }

    private void cycleSpeed() {
        spIdx = (spIdx + 1) % SPEEDS.length;
        if (player != null) player.setPlaybackSpeed(SPEEDS[spIdx]);
        String s = SPEEDS[spIdx] == (int) SPEEDS[spIdx] ? String.valueOf((int) SPEEDS[spIdx]) : String.valueOf(SPEEDS[spIdx]);
        spBtn.setText("⚡ " + s + "x");
        hint("Velocidad " + s + "x");
        armAutoHide();
    }

    private void cycleSleep() {
        slIdx = (slIdx + 1) % SLEEPS.length;
        h.removeCallbacks(sleepNow);
        h.removeCallbacks(sleepWarn);
        h.removeCallbacks(sleepFade);
        sleepAt = 0;
        if (player != null) player.setVolume(1f);
        int m = SLEEPS[slIdx];
        if (m == 0) {
            slBtn.setText("⏲ Apagar");
            hint("Temporizador apagado");
        } else {
            String lb = m >= 60 ? (m / 60) + " h" : m + " min";
            slBtn.setText("⏲ " + lb);
            hint("Se apagará en " + lb);
            h.postDelayed(sleepNow, m * 60000L);
            sleepAt = System.currentTimeMillis() + m * 60000L;
            h.postDelayed(sleepFade, Math.max(0, m * 60000L - 30000L));
            if (m > 1) h.postDelayed(sleepWarn, (m - 1) * 60000L);
        }
        armAutoHide();
    }
    // Logros (2.57)
    private long lastLg = 0;
    private LinearLayout achBox;
    private TextView achTitle, achSub;
    private final java.util.ArrayList<Object[]> achQueue = new java.util.ArrayList<Object[]>();
    private final Runnable achHide = new Runnable() {
        @Override
        public void run() {
            achBox.setVisibility(View.GONE);
            if (!achQueue.isEmpty()) showAch(achQueue.remove(0));
        }
    };

    private void showAch(Object[] d) {
        if (achBox == null) return;
        if (achBox.getVisibility() == View.VISIBLE) {
            achQueue.add(d);
            return;
        }
        Confeti.lanzar(this);
        achTitle.setText((String) d[1] + "  " + d[2]);
        achSub.setText((String) d[3]);
        achBox.setVisibility(View.VISIBLE);
        achBox.setAlpha(0f);
        achBox.animate().alpha(1f).setDuration(300).start();
        h.removeCallbacks(achHide);
        h.postDelayed(achHide, 5000);
    }

    private void ach(java.util.List<Object[]> nuevas) {
        if (nuevas == null || nuevas.isEmpty()) return;
        // 2.89: si se desbloquean muchos de golpe (logros nuevos que ya cumplías), un solo aviso en vez de una cola larga
        if (nuevas.size() > 3) {
            showAch(new Object[]{"lote", "🏆", nuevas.size() + " logros desbloqueados", "Míralos en Logros", "", 0});
            return;
        }
        for (Object[] d : nuevas) showAch(d);
    }

    /** Cada 5 s: si de verdad se está reproduciendo, suma ese tiempo a los logros. */
    private long vistoMs = 0; // 2.92: tiempo realmente reproducido en esta sesión (para las estadísticas del administrador)

    private void logroTick() {
        long now = System.currentTimeMillis();
        if (player != null && player.isPlaying()) {
            if (lastLg > 0) {
                long dl = Math.min(now - lastLg, 8000);
                vistoMs += dl;
                ach(Logros.add(this, dl));
                try {
                    if (it != null) Logros.addGeneros(this, dl, Repo.genres(it));
                } catch (Throwable ignored) {
                }
            }
            lastLg = now;
        } else {
            lastLg = 0;
        }
    }

    private final Runnable saver = new Runnable() {
        @Override
        public void run() {
            save();
            logroTick();
            h.postDelayed(this, 5000);
        }
    };
    // Vigilante: replica lo que haces a mano. Si debería estar reproduciendo y la imagen no avanza,
    // primero hace pausa y play solo (4 s); si sigue, vuelve a pedir los datos (10 s) y luego reabre la conexión (18 s).
    private long lastPos = -1, stuckSince = 0, loadedAt = 0;
    private int stage = 0;
    private final Runnable resume = new Runnable() {
        @Override
        public void run() {
            if (player != null) player.play();
        }
    };
    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (player != null && errBox.getVisibility() != View.VISIBLE) {
                int st = player.getPlaybackState();
                long pos = player.getCurrentPosition();
                boolean want = player.getPlayWhenReady() && st != Player.STATE_ENDED && st != Player.STATE_IDLE;
                long now = System.currentTimeMillis();
                // Al abrir un video se le da tiempo (20 s) antes de intervenir
                boolean grace = pos <= 0 && now - loadedAt < 20000;
                if (want && pos == lastPos && !grace) {
                    if (stuckSince == 0) stuckSince = now;
                    long dur = now - stuckSince;
                    if (stage == 0 && dur > 3000) {
                        stage = 1;
                        player.pause();
                        h.postDelayed(resume, 500);
                    } else if (stage == 1 && dur > 10000) {
                        stage = 2;
                        player.seekTo(pos);
                        player.play();
                    } else if (stage == 2 && dur > 18000) {
                        stage = 3;
                        player.prepare();
                        player.seekTo(pos);
                        player.play();
                    } else if (stage == 3 && dur > 30000) {
                        stage = 0;
                        stuckSince = now;
                    }
                } else {
                    stuckSince = 0;
                    stage = 0;
                }
                lastPos = pos;
            }
            h.postDelayed(this, 1000);
        }
    };
    // Mientras carga, muestra la velocidad medida de la conexión y el peso del video (sirve para saber si es la red o el archivo)
    private final Runnable infoTick = new Runnable() {
        @Override
        public void run() {
            if (player != null) {
                boolean buf = player.getPlaybackState() == Player.STATE_BUFFERING;
                boolean show = (buf || pv.isControllerFullyVisible()) && errBox.getVisibility() != View.VISIBLE;
                if (show) {
                    long bps = DefaultBandwidthMeter.getSingletonInstance(PlayerActivity.this).getBitrateEstimate();
                    Format vf = player.getVideoFormat();
                    long ahead = Math.max(0, (player.getBufferedPosition() - player.getCurrentPosition()) / 1000);
                    StringBuilder t = new StringBuilder(buf ? "Cargando…   " : "");
                    t.append("Colchón ").append(ahead).append(" s");
                    if (bps > 0) t.append("   ·   Conexión ≈ ").append(String.format(java.util.Locale.US, "%.1f", bps / 1e6)).append(" Mbps");
                    if (vf != null && vf.bitrate > 0) t.append("   ·   Video ≈ ").append(String.format(java.util.Locale.US, "%.1f", vf.bitrate / 1e6)).append(" Mbps");
                    if (vf != null && vf.height > 0) t.append("   ·   ").append(vf.width).append("×").append(vf.height);
                    if (vf != null && vf.codecs != null) t.append(" ").append(vf.codecs);
                    Format af = player.getAudioFormat();
                    if (af != null) t.append("\nAudio ").append(af.sampleMimeType == null ? "?" : af.sampleMimeType.replace("audio/", "")).append(" ").append(af.channelCount).append("ch");
                    Runtime rt = Runtime.getRuntime();
                    t.append("   ·   Memoria ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append("/").append(rt.maxMemory() >> 20).append(" MB");
                    t.append("   ·   Estado ").append(new String[]{"", "inactivo", "cargando", "listo", "fin"}[Math.max(0, Math.min(4, player.getPlaybackState()))]);
                    androidx.media3.exoplayer.DecoderCounters dc = player.getVideoDecoderCounters();
                    if (dc != null) {
                        dc.ensureUpdated();
                        t.append("   ·   Frames perdidos ").append(dc.droppedBufferCount);
                    }
                    infoTv.setText(t.toString());
                    infoTv.setVisibility(View.VISIBLE);
                } else {
                    infoTv.setVisibility(View.GONE);
                }
            }
            h.postDelayed(this, 1000);
        }
    };
    /** Oculta los controles a los pocos segundos si el video está reproduciéndose (media3 a veces los deja fijos tras pausar/reanudar). */
    private final Runnable autoHide = new Runnable() {
        @Override
        public void run() {
            if (scrubbing) return; // 2.66: no ocultar los controles mientras se arrastra la barra
            if (player != null && player.isPlaying() && pv != null && pv.isControllerFullyVisible()) pv.hideController();
        }
    };
    private boolean scrubbing = false;
    /** 2.66: los botones de velocidad/temporizador siguen siempre a los controles (se ocultan a la vez). */
    private boolean optsShown = false;

    /** 2.67: los chips (velocidad/temporizador) aparecen y se van con un fundido igual al de los controles (antes saltaban de golpe). */
    private void setOpts(boolean on) {
        if (optsRow == null || on == optsShown) return;
        optsShown = on;
        optsRow.animate().cancel();
        if (on) {
            optsRow.setAlpha(0f);
            optsRow.setVisibility(View.VISIBLE);
            optsRow.animate().alpha(1f).setDuration(250).start();
        } else {
            optsRow.animate().alpha(0f).setDuration(250).withEndAction(new Runnable() {
                @Override
                public void run() {
                    if (!optsShown) optsRow.setVisibility(View.GONE);
                }
            }).start();
        }
    }

    private final Runnable optsSync = new Runnable() {
        @Override
        public void run() {
            // Solo corrige si los controles están a la vista y los chips no; ocultarlos lo hace el aviso de visibilidad (con fundido)
            if (optsRow != null && pv != null && pv.isControllerFullyVisible() && !optsShown) setOpts(true);
            h.postDelayed(this, 400);
        }
    };

    private void armAutoHide() {
        h.removeCallbacks(autoHide);
        h.postDelayed(autoHide, 4500);
    }

    private final Runnable hideHint = new Runnable() {
        @Override
        public void run() {
            hintTv.setVisibility(View.GONE);
        }
    };

    /** Cada medio segundo: botón "Saltar intro" y caja de "Siguiente episodio" según el minuto del video. */
    private final Runnable markTick = new Runnable() {
        @Override
        public void run() {
            try {
                tickMarks();
            } catch (Exception ignored) {
            }
            h.postDelayed(this, 500);
        }
    };

    private void tickMarks() {
        if (player == null || errBox.getVisibility() == View.VISIBLE || ended) return;
        long dm = player.getDuration(), pm = player.getCurrentPosition();
        if (dm <= 0) return;
        double d = dm / 1000.0, t = pm / 1000.0;
        boolean inIntro = introA >= 0 && t >= introA - 0.2 && t < introB - 1;
        boolean estabaIntro = introBtn.getVisibility() == View.VISIBLE;
        introBtn.setVisibility(inIntro ? View.VISIBLE : View.GONE);
        // 2.90: al aparecer «Saltar intro» el foco cae en el botón (se ve el aro turquesa y OK salta); si los controles están abiertos no se los quita
        // 2.96: el foco (aro turquesa) cae en el boton aunque los controles esten abiertos (al iniciar el episodio suelen estarlo), se reintenta mientras dure la intro y OK salta
        if (inIntro && (!estabaIntro || !introBtn.isFocused())) {
            boolean ctlAbiertos = pv != null && pv.isControllerFullyVisible();
            if (!estabaIntro || !ctlAbiertos) {
                introBtn.setFocusableInTouchMode(true);
                introBtn.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (introBtn.getVisibility() == View.VISIBLE) introBtn.requestFocus();
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
        }
        if (nextEp != null && d >= 90) {
            boolean marked = finD > 30 && finD < d - 3;
            double fin = marked ? Math.min(d, finD + 15) : d;
            double av = marked ? fin - finD : 40;
            double r = fin - t;
            if (r > av + 1) {
                nextCancelled = false;
                hideNext();
            } else if (!nextCancelled) {
                if (r <= 0.3) {
                    if (marked) goNextNow(); // sin marcas, al terminar avanza solo (onEnded)
                } else {
                    showNext(av, r);
                }
            }
        } else {
            hideNext();
        }
    }

    private void showNext(double av, double r) {
        if (nextBox.getVisibility() != View.VISIBLE) {
            nextTitleTv.setText("T" + nextSeason + " · E" + nextEp.n + (nextEp.titulo.isEmpty() ? "" : " — " + nextEp.titulo));
            String img = it == null ? "" : (Repo.fondo(it).isEmpty() ? Repo.poster(it) : Repo.fondo(it));
            if (!img.isEmpty()) Glide.with(this).load(img).override(Ui.dp(this, 160), Ui.dp(this, 90)).centerCrop().dontAnimate().into(nextImg);
            nextBox.setVisibility(View.VISIBLE);
            // 2.98: al aparecer «Siguiente episodio» el foco (aro) cae en «Reproducir ahora»; OK reproduce, abajo cancela
            try {
                if (nextYes != null) {
                    nextYes.setFocusableInTouchMode(true);
                    nextYes.post(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (nextBox.getVisibility() == View.VISIBLE) nextYes.requestFocus();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            } catch (Throwable ignored) {
            }
        }
        nextCount.setText("Empieza en " + (int) Math.max(1, Math.ceil(r)) + " s");
        nextBar.setProgress((int) Math.min(1000, Math.max(0, (1 - r / av) * 1000)));
    }

    private void hideNext() {
        if (nextBox != null && nextBox.getVisibility() != View.GONE) nextBox.setVisibility(View.GONE);
    }

    private void goNextNow() {
        hideNext();
        ended = true;
        if (!playNext()) ended = false;
    }

    private void skipIntro() {
        if (player == null || introB < 0) return;
        player.seekTo((long) (introB * 1000));
        player.play();
        introBtn.setVisibility(View.GONE);
    }

    private boolean overlayVisible(View v) {
        return v != null && v.getVisibility() == View.VISIBLE;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.immersive(this);
        autoChain = 0; // se abrió el reproductor: alguien está viendo
        Intent in = getIntent();
        id = in.getStringExtra("id");
        season = in.getIntExtra("s", 0);
        ep = in.getIntExtra("e", 0);
        lang = in.getStringExtra("lang");
        if (lang == null) lang = "";
        String url = in.getStringExtra("url");
        it = id == null ? null : Repo.byId(id);
        if (url == null) {
            finish();
            return;
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        pv = (PlayerView) getLayoutInflater().inflate(R.layout.pelipe_player_view, null); // 2.66: control propio (res/layout/pelipe_controller.xml)
        pv.setUseController(true);
        pv.setResizeMode(AspectRatioFrameLayout.RESIZE_MODE_FIT);
        pv.setControllerShowTimeoutMs(4000);
        pv.setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS);
        root.addView(pv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        titleTv = Ui.text(this, "", 18, 0xFFFFFFFF, true);
        titleTv.setShadowLayer(8, 0, 0, 0xFF000000);
        titleTv.setPadding(Ui.dp(this, 32), Ui.dp(this, 20), Ui.dp(this, 32), 0);
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.gravity = Gravity.TOP | Gravity.START;
        root.addView(titleTv, tp);
        Ui.watermark(root);
        pv.setControllerVisibilityListener(new PlayerView.ControllerVisibilityListener() {
            @Override
            public void onVisibilityChanged(int visibility) {
                titleTv.setVisibility(visibility == View.VISIBLE ? View.VISIBLE : View.GONE);
                setOpts(visibility == View.VISIBLE);
                if (visibility == View.VISIBLE) armAutoHide();
                else h.removeCallbacks(autoHide);
            }
        });

        hintTv = Ui.text(this, "", 30, 0xFFFFFFFF, true);
        hintTv.setShadowLayer(10, 0, 0, 0xFF000000);
        hintTv.setVisibility(View.GONE);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hp.gravity = Gravity.CENTER;
        root.addView(hintTv, hp);

        infoTv = Ui.text(this, "", 14, 0xFFFFFFFF, false);
        infoTv.setShadowLayer(8, 0, 0, 0xFF000000);
        infoTv.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), Ui.dp(this, 28));
        infoTv.setVisibility(View.GONE);
        FrameLayout.LayoutParams ifp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ifp.gravity = Gravity.BOTTOM | Gravity.START;
        root.addView(infoTv, ifp);

        // "Saltar intro ›" (abajo a la derecha, dentro de la franja marcada)
        introBtn = Ui.button(this, "Saltar intro  ›", false);
        introBtn.setVisibility(View.GONE);
        introBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                skipIntro();
            }
        });
        FrameLayout.LayoutParams ibp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ibp.gravity = Gravity.BOTTOM | Gravity.END;
        ibp.rightMargin = Ui.dp(this, 36);
        ibp.bottomMargin = Ui.dp(this, 110);
        root.addView(introBtn, ibp);

        // Caja de "Siguiente episodio" con cuenta regresiva
        nextBox = new LinearLayout(this);
        nextBox.setOrientation(LinearLayout.VERTICAL);
        nextBox.setBackground(Ui.shape(0xF014141C, 0x55FFFFFF, Ui.dp(this, 1), Ui.dp(this, 14)));
        nextBox.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
        nextBox.setVisibility(View.GONE);
        LinearLayout nrow = new LinearLayout(this);
        nrow.setOrientation(LinearLayout.HORIZONTAL);
        nrow.setGravity(Gravity.CENTER_VERTICAL);
        nextImg = new android.widget.ImageView(this);
        nextImg.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        nextImg.setBackgroundColor(Ui.BG3);
        nrow.addView(nextImg, new LinearLayout.LayoutParams(Ui.dp(this, 128), Ui.dp(this, 72)));
        LinearLayout ntx = new LinearLayout(this);
        ntx.setOrientation(LinearLayout.VERTICAL);
        ntx.setPadding(Ui.dp(this, 14), 0, 0, 0);
        TextView nsm = Ui.text(this, "SIGUIENTE EPISODIO", 11, Ui.MUTE, true);
        nextTitleTv = Ui.text(this, "", 15, 0xFFFFFFFF, true);
        nextTitleTv.setMaxLines(2);
        nextTitleTv.setEllipsize(TextUtils.TruncateAt.END);
        nextCount = Ui.text(this, "", 13, Ui.ACC2, true);
        ntx.addView(nsm);
        ntx.addView(nextTitleTv);
        ntx.addView(nextCount);
        nrow.addView(ntx, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        nextBox.addView(nrow);
        nextBar = new android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        nextBar.setMax(1000);
        nextBar.setProgressDrawable(new android.graphics.drawable.ClipDrawable(Ui.shape(Ui.ACC2, 0, 0, Ui.dp(this, 2)), Gravity.START, android.graphics.drawable.ClipDrawable.HORIZONTAL));
        nextBar.setBackground(Ui.shape(0x33FFFFFF, 0, 0, Ui.dp(this, 2)));
        LinearLayout.LayoutParams nbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 4));
        nbp.topMargin = Ui.dp(this, 12);
        nextBox.addView(nextBar, nbp);
        LinearLayout nbtn = new LinearLayout(this);
        nbtn.setOrientation(LinearLayout.HORIZONTAL);
        TextView nyes = Ui.button(this, "▶  Reproducir ahora", true);
        nextYes = nyes;
        nyes.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goNextNow();
            }
        });
        // 2.88: en el reproductor el botón principal es turquesa (anillo blanco al enfocar, para que se note)
        nyes.setBackground(Ui.states(Ui.shape(Ui.ACC2, 0xFFFFFFFF, Ui.dp(this, 3), Ui.dp(this, 24)), Ui.shape(Ui.ACC2, 0, 0, Ui.dp(this, 24))));
        TextView nno = Ui.button(this, "Cancelar", false);
        nno.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                nextCancelled = true;
                hideNext();
            }
        });
        nbtn.addView(nyes, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams nnp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nnp.leftMargin = Ui.dp(this, 8);
        nbtn.addView(nno, nnp);
        LinearLayout.LayoutParams nbtp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nbtp.topMargin = Ui.dp(this, 12);
        nextBox.addView(nbtn, nbtp);
        if (Ui.tv(this)) {
            TextView nh = Ui.text(this, "OK: reproducir ahora   ·   ↓: cancelar", 11, Ui.MUTE, false);
            nh.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams nhp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            nhp.topMargin = Ui.dp(this, 8);
            nextBox.addView(nh, nhp);
        }
        FrameLayout.LayoutParams nxp = new FrameLayout.LayoutParams(Ui.dp(this, 400), ViewGroup.LayoutParams.WRAP_CONTENT);
        nxp.gravity = Gravity.BOTTOM | Gravity.END;
        nxp.rightMargin = Ui.dp(this, 36);
        nxp.bottomMargin = Ui.dp(this, 100);
        root.addView(nextBox, nxp);

        errBox = new LinearLayout(this);
        errBox.setOrientation(LinearLayout.VERTICAL);
        errBox.setGravity(Gravity.CENTER);
        errBox.setBackgroundColor(0xE6000000);
        errBox.setVisibility(View.GONE);
        errTv = Ui.text(this, "", 17, 0xFFFFFFFF, false);
        errTv.setGravity(Gravity.CENTER);
        errTv.setPadding(Ui.dp(this, 32), 0, Ui.dp(this, 32), Ui.dp(this, 16));
        errBox.addView(errTv);
        TextView retry = Ui.button(this, "Reintentar", true);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                errBox.setVisibility(View.GONE);
                player.prepare();
                player.play();
            }
        });
        errBox.addView(retry);
        TextView back = Ui.button(this, "Volver", false);
        LinearLayout.LayoutParams bp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(this, 10);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        errBox.addView(back, bp);
        root.addView(errBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // Velocidad y temporizador (arriba a la derecha, con los controles)
        optsRow = new LinearLayout(this);
        optsRow.setOrientation(LinearLayout.HORIZONTAL);
        optsRow.setClipChildren(false);
        optsRow.setVisibility(View.GONE);
        spBtn = Ui.chip(this, "⚡ 1x", false);
        slBtn = Ui.chip(this, "⏲ Apagar", false);
        spBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cycleSpeed();
            }
        });
        slBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cycleSleep();
            }
        });
        styleChip(spBtn);
        styleChip(slBtn);
        spBtn.setTextSize(12);
        slBtn.setTextSize(12);
        spBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        slBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        h.post(optsSync);
        optsRow.addView(spBtn);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.leftMargin = Ui.dp(this, 10);
        optsRow.addView(slBtn, slp);
        // 2.94: tamaño de los subtitulos (Aa): pequeno / mediano / grande / muy grande; se recuerda
        szBtn = Ui.chip(this, "Aa", false);
        styleChip(szBtn);
        szBtn.setTextSize(12);
        szBtn.setPadding(Ui.dp(this, 10), Ui.dp(this, 5), Ui.dp(this, 10), Ui.dp(this, 5));
        szBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                subSz = (subSz + 1) % SUBSZ.length;
                try { Repo.up(PlayerActivity.this).edit().putInt("subsz", subSz).apply(); } catch (Throwable ignored) { }
                aplicaSubSz();
                hint("Subtitulos: " + SUBSZ_N[subSz]);
                armAutoHide();
            }
        });
        LinearLayout.LayoutParams szp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        szp.leftMargin = Ui.dp(this, 10);
        optsRow.addView(szBtn, szp);
        // 2.98: avisos flotantes al posarse (TV) sobre 1x, Apagar y Aa
        try {
            Ui.tip(spBtn, true, new Ui.Txt() { @Override public String get() { return "Aumentar velocidad"; } });
            Ui.tip(slBtn, true, new Ui.Txt() { @Override public String get() { return "Apagado automatico"; } });
            Ui.tip(szBtn, true, new Ui.Txt() { @Override public String get() { return "Aumentar / disminuir subtitulos"; } });
        } catch (Throwable ignored) {
        }
        try { subSz = Math.max(0, Math.min(SUBSZ.length - 1, Repo.up(this).getInt("subsz", 1))); } catch (Throwable ignored) { }
        aplicaSubSz();
        FrameLayout.LayoutParams orp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        orp.gravity = Gravity.BOTTOM | Gravity.END;
        orp.bottomMargin = Ui.dp(this, 17); // 2.99: un poco mas abajo, a la par de los botones de reproduccion
        orp.rightMargin = Ui.dp(this, 84); // a la izquierda de la tuerca de ajustes (28 de margen + 44 del botón + 12)
        root.addView(optsRow, orp);

        // Aviso de logro desbloqueado (arriba a la derecha)
        achBox = new LinearLayout(this);
        achBox.setOrientation(LinearLayout.VERTICAL);
        achBox.setBackground(Ui.shape(0xF0101C1B, 0xFF2EC4B6, Ui.dp(this, 1), Ui.dp(this, 12)));
        achBox.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        achBox.setVisibility(View.GONE);
        achBox.addView(Ui.text(this, "LOGRO DESBLOQUEADO", 10, 0xFF7FE3D9, true));
        achTitle = Ui.text(this, "", 16, 0xFFFFFFFF, true);
        achSub = Ui.text(this, "", 12, 0xFFD6D6E2, false);
        achBox.addView(achTitle);
        achBox.addView(achSub);
        FrameLayout.LayoutParams abp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        abp.gravity = Gravity.TOP | Gravity.END;
        abp.topMargin = Ui.dp(this, 20);
        abp.rightMargin = Ui.dp(this, 32);
        root.addView(achBox, abp);

        // Vista previa flotante sobre la barra de progreso
        prevBox = new LinearLayout(this);
        prevBox.setOrientation(LinearLayout.VERTICAL);
        prevBox.setGravity(Gravity.CENTER_HORIZONTAL);
        prevBox.setVisibility(View.GONE);
        prevImg = new android.widget.ImageView(this);
        prevImg.setScaleType(android.widget.ImageView.ScaleType.FIT_XY);
        prevImg.setBackground(Ui.shape(0xFF000000, 0xCCFFFFFF, Ui.dp(this, 2), Ui.dp(this, 6)));
        prevImg.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2), Ui.dp(this, 2));
        prevBox.addView(prevImg, new LinearLayout.LayoutParams(Ui.dp(this, 192), Ui.dp(this, 108)));
        prevTime = Ui.text(this, "", 14, 0xFFFFFFFF, true);
        prevTime.setShadowLayer(8, 0, 0, 0xFF000000);
        prevTime.setPadding(0, Ui.dp(this, 4), 0, 0);
        prevBox.addView(prevTime);
        FrameLayout.LayoutParams pbp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pbp.gravity = Gravity.TOP | Gravity.START;
        root.addView(prevBox, pbp);
        try {
            View btnPrevEp = pv.findViewById(androidx.media3.ui.R.id.exo_prev), btnNextEp = pv.findViewById(androidx.media3.ui.R.id.exo_next);
            if (btnPrevEp != null) Ui.tip(btnPrevEp, true, new Ui.Txt() { @Override public String get() { return (it != null && Repo.isSerie(it) && season > 0) ? "Anterior EP" : "Ir al inicio"; } });
            if (btnNextEp != null) Ui.tip(btnNextEp, true, new Ui.Txt() { @Override public String get() { return (it != null && Repo.isSerie(it) && season > 0) ? "Siguiente EP" : "Ir al final"; } });
        } catch (Throwable ignored) {
        }
        // 2.88: avisos flotantes en Pausa, Atrasar y Adelantar (como el de «Siguiente EP»)
        try {
            View btnPlay = pv.findViewById(androidx.media3.ui.R.id.exo_play_pause), btnRew = pv.findViewById(androidx.media3.ui.R.id.exo_rew), btnFfwd = pv.findViewById(androidx.media3.ui.R.id.exo_ffwd);
            if (btnPlay != null) Ui.tip(btnPlay, true, new Ui.Txt() { @Override public String get() { return (player != null && player.getPlayWhenReady()) ? "Pausa" : "Reproducir"; } });
            if (btnRew != null) Ui.tip(btnRew, true, new Ui.Txt() { @Override public String get() { return "Atrasar 10 s"; } });
            if (btnFfwd != null) Ui.tip(btnFfwd, true, new Ui.Txt() { @Override public String get() { return "Adelantar 10 s"; } });
        } catch (Throwable ignored) {
        }
        // 2.88: la tuerca ya no trae «Velocidad» (el botón 1x está afuera): abre solo la lista de audios
        try {
            View gear = pv.findViewById(androidx.media3.ui.R.id.exo_settings);
            gearView = gear;
            if (gear != null) gear.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (modoIdioma) idiomaMenu();
                    else audioMenu();
                }
            });
            if (gear != null) Ui.tip(gear, true, new Ui.Txt() { @Override public String get() { return modoIdioma ? "Cambiar idioma" : "Audio"; } });
        } catch (Throwable ignored) {
        }
        View tb = pv.findViewById(androidx.media3.ui.R.id.exo_progress);
        if (tb instanceof androidx.media3.ui.DefaultTimeBar) {
            // 2.56: con las flechas, cada pulsación mueve 10 s (= un cuadro de la miniatura) y al mantenerla avanza cuadro por cuadro, como Netflix
            ((androidx.media3.ui.DefaultTimeBar) tb).setKeyTimeIncrement(10000);
            // 2.66: colores de la barra (turquesa Pelipe desde 2.88, lo cargado en blanco tenue, scrubber blanco)
            androidx.media3.ui.DefaultTimeBar dtb = (androidx.media3.ui.DefaultTimeBar) tb;
            dtb.setPlayedColor(Ui.ACC2); // 2.88: turquesa (antes naranja)
            dtb.setScrubberColor(0xFFFFFFFF);
            dtb.setBufferedColor(0x66FFFFFF);
            dtb.setUnplayedColor(0x33FFFFFF);
        }
        if (tb instanceof androidx.media3.ui.TimeBar) {
            ((androidx.media3.ui.TimeBar) tb).addListener(new androidx.media3.ui.TimeBar.OnScrubListener() {
                @Override
                public void onScrubStart(androidx.media3.ui.TimeBar t, long position) {
                    scrubbing = true;
                    h.removeCallbacks(autoHide);
                    lastTile = -1;
                    scrubPreview(t, position);
                }

                @Override
                public void onScrubMove(androidx.media3.ui.TimeBar t, long position) {
                    scrubPreview(t, position);
                }

                @Override
                public void onScrubStop(androidx.media3.ui.TimeBar t, long position, boolean canceled) {
                    scrubbing = false;
                    armAutoHide();
                    prevBox.setVisibility(View.GONE);
                }
            });
        }
        setContentView(root);

        // Ajustes de las primeras versiones (los que mejor se portaron en tu TV)
        DefaultHttpDataSource.Factory ds = new DefaultHttpDataSource.Factory()
                .setUserAgent("PelipeApp/2")
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(8000) // una conexión muerta (tras una pausa larga) se detecta rápido
                .setAllowCrossProtocolRedirects(true);
        // Colchón acotado también por memoria (48 MB): en la TV, con películas pesadas, un colchón de 60 s llenaba la memoria de la app
        // 2.55: colchón más grande. Sigue cargando hasta tener 4 min adelantados (rellena si baja de 60 s) y, tras una parada, espera 15 s de reserva.
        // El tope en memoria depende de cada equipo (la app usa "largeHeap"): ~40 % del máximo de la app, entre 80 y 200 MB.
        long heapMax = Runtime.getRuntime().maxMemory();
        int bufMb = (int) Math.max(64L, Math.min(110L, heapMax / (1024L * 1024L) * 25L / 100L)); // 2.75: tope más bajo (antes hasta 200 MB): con videos de 10 Mbps sobraba memoria en el Chromecast y la app podía cerrarse al volver
        DefaultLoadControl lc = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(60000, 240000, 5000, 15000)
                .setTargetBufferBytes(bufMb * 1024 * 1024)
                .setPrioritizeTimeOverSizeThresholds(false)
                .build();
        player = new ExoPlayer.Builder(this, new DefaultRenderersFactory(this).setEnableDecoderFallback(true))
                .setLoadControl(lc)
                .setSeekBackIncrementMs(10000)
                .setSeekForwardIncrementMs(10000)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(ds).setLoadErrorHandlingPolicy(new androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy(6)))
                .build();
        player.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder()
                .setUsage(androidx.media3.common.C.USAGE_MEDIA)
                .setContentType(androidx.media3.common.C.AUDIO_CONTENT_TYPE_MOVIE)
                .build(), false); // sin manejo de foco de audio: otras apps/sonidos del sistema ya no lo pausan
        player.setHandleAudioBecomingNoisy(true);
        // 2.73: en series los botones «anterior» / «siguiente» del control saltan de episodio (antes salían deshabilitados: el reproductor solo tiene un video)
        pv.setPlayer(new androidx.media3.common.ForwardingPlayer(player) {
            private boolean serieOn() {
                return it != null && Repo.isSerie(it) && season > 0;
            }

            @Override
            public boolean isCommandAvailable(int command) {
                if (!serieOn() && (command == COMMAND_SEEK_TO_NEXT || command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                        || command == COMMAND_SEEK_TO_PREVIOUS || command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) return true; // 2.84: en películas = ir al inicio / al final
                if (serieOn() && (command == COMMAND_SEEK_TO_NEXT || command == COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
                        || command == COMMAND_SEEK_TO_PREVIOUS || command == COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)) return true;
                return super.isCommandAvailable(command);
            }

            @Override
            public Player.Commands getAvailableCommands() {
                Player.Commands c = super.getAvailableCommands();
                return c.buildUpon().addAll(COMMAND_SEEK_TO_NEXT, COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, COMMAND_SEEK_TO_PREVIOUS, COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build();
            }

            @Override
            public void seekToNext() {
                if (serieOn()) goNextNow();
                else {
                    long du = player == null ? 0 : player.getDuration();
                    if (du > 0) player.seekTo(Math.max(0, du - 3000)); // «Ir al final»
                }
            }

            @Override
            public void seekToNextMediaItem() {
                seekToNext();
            }

            @Override
            public void seekToPrevious() {
                if (serieOn()) playPrev();
                else if (player != null) player.seekTo(0); // «Ir al inicio»
            }

            @Override
            public void seekToPreviousMediaItem() {
                seekToPrevious();
            }
        });
        player.addListener(new Player.Listener() {
            @Override
            public void onIsPlayingChanged(boolean playing) {
                if (playing) armAutoHide();
            }

            @Override
            public void onPositionDiscontinuity(Player.PositionInfo oldPos, Player.PositionInfo newPos, int reason) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) seekAt = System.currentTimeMillis();
            }

            @Override
            public void onTracksChanged(androidx.media3.common.Tracks tracks) {
                if (!modoIdioma) botonIdioma(); // 2.95: la tuerca aparece solo si el video trae 2 o mas audios
                // 2.92: subtítulos aparte (#s=): se activan explícitamente en cuanto aparece la pista de texto
                if (!subEsperado || subPistaHecha || player == null) return;
                try {
                    for (androidx.media3.common.Tracks.Group g : tracks.getGroups()) {
                        if (g.getType() != androidx.media3.common.C.TRACK_TYPE_TEXT) continue;
                        subPistaHecha = true;
                        ErrLog.trail(PlayerActivity.this, "subtitulos aparte: pista de texto encontrada, soportada=" + g.isSupported());
                        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_TEXT, false)
                                .setOverrideForType(new androidx.media3.common.TrackSelectionOverride(g.getMediaTrackGroup(), 0)).build());
                        break;
                    }
                } catch (Throwable ignored) {
                }
            }

            @Override
            public void onPlaybackStateChanged(int state) {
                ErrLog.trail(PlayerActivity.this, "player estado " + state);
                if (state == Player.STATE_READY && player != null && pistaAudio >= 0 && !audPistaHecha) { // 2.91: pista indicada por la dirección (#a=)
                    audPistaHecha = true;
                    try {
                        int k = 0;
                        for (androidx.media3.common.Tracks.Group g : player.getCurrentTracks().getGroups()) {
                            if (g.getType() != androidx.media3.common.C.TRACK_TYPE_AUDIO || !g.isSupported()) continue;
                            if (k == pistaAudio) {
                                if (!g.isSelected()) player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                        .setOverrideForType(new androidx.media3.common.TrackSelectionOverride(g.getMediaTrackGroup(), 0)).build());
                                break;
                            }
                            k++;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (state == Player.STATE_READY) listoCarga = true;
                if (state == Player.STATE_READY && player != null && !audAplicado) { // 2.90: aplica el audio recordado una sola vez (3.00: por idioma, si no por nombre, si no por posición)
                    try {
                        android.content.SharedPreferences up = Repo.up(PlayerActivity.this);
                        String want = id == null ? "" : up.getString("aud_" + id, "");
                        String wn = id == null ? "" : up.getString("audn_" + id, "");
                        int wi = id == null ? -1 : up.getInt("audi_" + id, -1);
                        if (!want.isEmpty() || !wn.isEmpty() || wi >= 0) {
                            audAplicado = true;
                            java.util.List<androidx.media3.common.Tracks.Group> gs = new java.util.ArrayList<androidx.media3.common.Tracks.Group>();
                            for (androidx.media3.common.Tracks.Group g : player.getCurrentTracks().getGroups()) {
                                if (g.getType() == androidx.media3.common.C.TRACK_TYPE_AUDIO && g.isSupported()) gs.add(g);
                            }
                            int pick = -1;
                            if (!want.isEmpty()) {
                                for (int k = 0; k < gs.size(); k++) {
                                    if (want.equals(gs.get(k).getTrackFormat(0).language) && (pick < 0 || wn.equals(nombrePista(gs.get(k), k)))) pick = k;
                                }
                            }
                            if (pick < 0 && !wn.isEmpty()) {
                                for (int k = 0; k < gs.size(); k++) if (wn.equals(nombrePista(gs.get(k), k))) { pick = k; break; }
                            }
                            if (pick < 0 && wi >= 0 && wi < gs.size() && gs.size() >= 2) pick = wi;
                            if (pick >= 0 && !gs.get(pick).isSelected()) {
                                player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                                        .setOverrideForType(new androidx.media3.common.TrackSelectionOverride(gs.get(pick).getMediaTrackGroup(), 0)).build());
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
                long now = System.currentTimeMillis();
                if (state == Player.STATE_BUFFERING && hadReady && stallStart == 0 && now - seekAt > 2000 && player != null && player.getPlayWhenReady()) {
                    stallStart = now; // parada real (no por adelantar o atrasar)
                } else if (state == Player.STATE_READY) {
                    hadReady = true;
                    if (stallStart > 0) {
                        stallN++;
                        stallMs += now - stallStart;
                        stallStart = 0;
                    }
                } else if (state == Player.STATE_ENDED) {
                    stallStart = 0;
                }
                if (state == Player.STATE_ENDED) onEnded();
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                ErrLog.trail(PlayerActivity.this, "player ERROR " + error.getErrorCodeName());
                String why = error.getErrorCodeName();
                Throwable c0 = error.getCause();
                if (c0 != null) why += " · " + c0.getClass().getSimpleName() + (c0.getMessage() == null ? "" : ": " + c0.getMessage());
                ErrLog.report(PlayerActivity.this, "error", logTitle(), logEp(), player == null ? 0 : player.getCurrentPosition() / 1000, why);
                errTv.setText("No se pudo reproducir este video.\nRevisa tu conexión e inténtalo de nuevo.");
                errBox.setVisibility(View.VISIBLE);
                errBox.getChildAt(1).requestFocus();
            }
        });
        load(url);
    }

    private static String clock(long ms) {
        long t = Math.max(0, ms / 1000), hh = t / 3600, mm = (t % 3600) / 60, ss = t % 60;
        return hh > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", hh, mm, ss) : String.format(java.util.Locale.US, "%d:%02d", mm, ss);
    }

    /** Muestra el cuadro de la posición que se está seleccionando; si no hay hojas de miniaturas solo muestra el tiempo. */
    private void scrubPreview(androidx.media3.ui.TimeBar bar, long pos) {
        if (prevBox == null || player == null) return;
        long dur = player.getDuration();
        View bv = (View) bar;
        if (dur <= 0 || bv.getWidth() <= 0) return;
        pos = Math.max(0, Math.min(dur, pos));
        prevTime.setText(clock(pos));
        int idx = (int) (pos / 10000L), sh = idx / 100, k = idx % 100;
        android.graphics.Bitmap bm = sheets.get(sh);
        if (bm != null) {
            int tw = bm.getWidth() / 10, th = bm.getHeight() / 10;
            if (tw > 0 && th > 0 && (idx != lastTile)) {
                lastTile = idx;
                int x = (k % 10) * tw, y = (k / 10) * th;
                if (x + tw <= bm.getWidth() && y + th <= bm.getHeight()) {
                    prevImg.setImageBitmap(android.graphics.Bitmap.createBitmap(bm, x, y, tw, th));
                }
            }
            prevImg.setVisibility(View.VISIBLE);
            if (sheets.containsKey(sh + 1) == false) fetchSheet(sh + 1); // adelanta la siguiente hoja
        } else {
            fetchSheet(sh);
            prevImg.setVisibility(sheetMissing.contains(sh) || thumbBase == null ? View.GONE : View.VISIBLE);
        }
        // Posición: centrada en el punto de la barra, encima de ella
        int[] lb = new int[2], lr = new int[2];
        bv.getLocationOnScreen(lb);
        ((View) prevBox.getParent()).getLocationOnScreen(lr);
        int pw = prevBox.getWidth() > 0 ? prevBox.getWidth() : Ui.dp(this, 192);
        int ph = prevBox.getHeight() > 0 ? prevBox.getHeight() : Ui.dp(this, 140);
        float frac = (float) pos / dur;
        int pad = Ui.dp(this, 24); // el control reserva márgenes a los lados de la barra
        float cx = lb[0] - lr[0] + pad + frac * Math.max(1, bv.getWidth() - 2 * pad);
        float px = Math.max(Ui.dp(this, 8), Math.min(((View) prevBox.getParent()).getWidth() - pw - Ui.dp(this, 8), cx - pw / 2f));
        prevBox.setX(px);
        prevBox.setY(lb[1] - lr[1] - ph - Ui.dp(this, 6));
        prevBox.setVisibility(View.VISIBLE);
    }

    private void fetchSheet(final int n) {
        if (thumbBase == null || n < 0 || sheets.containsKey(n) || sheetBusy.contains(n) || sheetMissing.contains(n)) return;
        sheetBusy.add(n);
        final String base = thumbBase;
        Glide.with(getApplicationContext()).asBitmap().load(base + n + ".jpg")
                .into(new com.bumptech.glide.request.target.CustomTarget<android.graphics.Bitmap>(com.bumptech.glide.request.target.Target.SIZE_ORIGINAL, com.bumptech.glide.request.target.Target.SIZE_ORIGINAL) {
                    @Override
                    public void onResourceReady(android.graphics.Bitmap r, com.bumptech.glide.request.transition.Transition<? super android.graphics.Bitmap> t) {
                        sheetBusy.remove(n);
                        if (!base.equals(thumbBase)) return;
                        sheets.put(n, r);
                        while (sheets.size() > 3) { // máximo 3 hojas en memoria (~8 MB cada una)
                            Integer first = sheets.keySet().iterator().next();
                            sheets.remove(first);
                        }
                        lastTile = -1;
                    }

                    @Override
                    public void onLoadFailed(android.graphics.drawable.Drawable d) {
                        sheetBusy.remove(n);
                        sheetMissing.add(n); // este video no tiene (o no tiene todavía) hojas: sin vista previa, solo el tiempo
                    }

                    @Override
                    public void onLoadCleared(android.graphics.drawable.Drawable d) {
                    }
                });
    }

    /** Dirección de las hojas: la del video sin extensión + "-thumbs-". Solo para archivos directos (.mp4/.m4v/.webm). */
    private static String thumbBaseOf(String url) {
        if (url == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(https?://[^?#]+)\\.(mp4|m4v|webm)(?:[?#].*)?$", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(url);
        return m.matches() ? m.group(1) + "-thumbs-" : null;
    }

    private String tituloEp(String tmdbName) {
        StringBuilder t = new StringBuilder();
        if (it != null) t.append(Repo.titulo(it));
        if (it != null && Repo.isSerie(it) && season > 0) {
            Repo.Ep e = Nav.findEp(Repo.seasons(it), season, ep);
            t.append("   ·   T").append(season).append(" E").append(ep);
            String n = e != null && !e.titulo.isEmpty() ? e.titulo : (tmdbName == null ? "" : tmdbName);
            if (!n.isEmpty()) t.append("  ·  ").append(n);
        }
        return t.toString();
    }

    /** 2.91: un MP4 con dos audios. La dirección puede traer «#a=1&s=archivo.vtt»: a = pista de audio (0 = primera), s = subtítulos aparte en la misma carpeta. */
    private int pistaAudio = -1;
    private View gearView;
    private boolean subEsperado = false, subPistaHecha = false;

    // 3.00: si el video no arranca en 15 s (se queda en "Cargando" sin error), se vuelve a cargar solo, hasta 2 veces (es lo mismo que salir y entrar)
    private String lastUrl = null;
    private boolean listoCarga = false, recargando = false;
    private int reintentosCarga = 0;
    private final Runnable arranque = new Runnable() {
        @Override
        public void run() {
            if (player == null || isFinishing() || listoCarga || lastUrl == null || errBox.getVisibility() == View.VISIBLE) return;
            if (!player.getPlayWhenReady() || reintentosCarga >= 2) return;
            reintentosCarga++;
            ErrLog.trail(PlayerActivity.this, "no arrancó en 15 s: recarga automática " + reintentosCarga);
            hint("Reintentando…");
            recargando = true;
            load(lastUrl);
        }
    };

    private void load(String url) {
        lastUrl = url;
        listoCarga = false;
        if (!recargando) reintentosCarga = 0;
        recargando = false;
        h.removeCallbacks(arranque);
        h.postDelayed(arranque, 15000);
        pistaAudio = -1;
        String subFile = null;
        int hh = url.indexOf('#');
        if (hh >= 0) {
            for (String kv : url.substring(hh + 1).split("&")) {
                int eq = kv.indexOf('=');
                if (eq <= 0) continue;
                String k = kv.substring(0, eq), v = kv.substring(eq + 1);
                try {
                    if (k.equals("a")) pistaAudio = Integer.parseInt(v.trim());
                    else if (k.equals("s") && v.matches("[\\w.\\-]+\\.(vtt|srt)")) subFile = v;
                } catch (Throwable ignored) {
                }
            }
            url = url.substring(0, hh);
        }
        audPistaHecha = false;
        subEsperado = subFile != null;
        subPistaHecha = false;
        // 2.92: con un MP4 de dos audios el idioma se elige con las banderas de la ficha, no con la tuerca
        botonIdioma();
        audAplicado = pistaAudio >= 0; // si la dirección indica la pista, manda sobre el audio recordado
        thumbBase = thumbBaseOf(url);
        if (thumbBase != null) fetchSheet(0); // 2.66: la primera hoja ya está lista cuando se empieza a arrastrar (celular)
        sheets.clear();
        sheetBusy.clear();
        sheetMissing.clear();
        lastTile = -1;
        if (prevBox != null) prevBox.setVisibility(View.GONE);
        ended = false;
        loadedAt = System.currentTimeMillis();
        errBox.setVisibility(View.GONE);
        titleTv.setText(tituloEp(null));
        if (it != null && Repo.isSerie(it) && season > 0) {
            Repo.Ep e0 = Nav.findEp(Repo.seasons(it), season, ep);
            if (e0 == null || e0.titulo.isEmpty()) {
                // 2.71: si el catálogo no trae el nombre del episodio se usa el de TMDB (queda guardado en el teléfono)
                final int s0 = season, e1 = ep;
                Repo.stills(this, it, season, new Repo.CreditsCb() {
                    @Override
                    public void done(JSONObject st) {
                        if (isFinishing() || s0 != season || e1 != ep || st == null) return;
                        JSONObject x = st.optJSONObject(String.valueOf(e1));
                        String n = x == null ? "" : x.optString("n", "").trim();
                        if (!n.isEmpty()) titleTv.setText(tituloEp(n));
                    }
                });
            }
        }
        // Marcas de intro/créditos de este episodio y cuál sigue
        double[] mk = Repo.marks(it, season, ep);
        introA = mk[0];
        introB = mk[1];
        finD = mk[2];
        nextCancelled = false;
        introBtn.setVisibility(View.GONE);
        hideNext();
        findNext();
        MediaItem.Builder mib = new MediaItem.Builder().setUri(url);
        if (subFile != null) {
            try {
                String basePath = url.substring(0, url.lastIndexOf('/') + 1);
                mib.setSubtitleConfigurations(java.util.Collections.singletonList(
                        new MediaItem.SubtitleConfiguration.Builder(android.net.Uri.parse(basePath + subFile))
                                .setMimeType(androidx.media3.common.MimeTypes.TEXT_VTT)
                                .setLanguage("es")
                                .setSelectionFlags(androidx.media3.common.C.SELECTION_FLAG_DEFAULT)
                                .build()));
            } catch (Throwable ignored) {
            }
        }
        player.setMediaItem(mib.build());
        // Reanudar donde se quedó (mismo título y mismo episodio)
        long start = 0;
        JSONObject p = id == null ? null : Repo.prog(this, id);
        if (p != null && p.optInt("s", 0) == season && p.optInt("e", 0) == ep && p.optLong("t", 0) > 10) {
            start = p.optLong("t") * 1000;
        }
        if (start > 0) player.seekTo(start);
        player.prepare();
        player.play();
        pv.showController();
    }

    /** Busca el episodio que sigue al actual (queda en nextEp / nextSeason; null si no hay). */
    private void findNext() {
        nextEp = null;
        nextSeason = 0;
        if (it == null || !Repo.isSerie(it) || season <= 0) return;
        List<Repo.Season> ss = Repo.seasons(it);
        for (int i = 0; i < ss.size() && nextEp == null; i++) {
            Repo.Season s = ss.get(i);
            if (s.n < season) continue;
            for (Repo.Ep e : s.eps) {
                if ((s.n == season && e.n > ep) || s.n > season) {
                    nextEp = e;
                    nextSeason = s.n;
                    break;
                }
            }
        }
    }

    /** Pasa al siguiente episodio. Devuelve false si no hay o no tiene video disponible. */
    /** Marca el episodio actual como visto completo (se muestra "Visto" en su botón). */
    private void markWatched() {
        if (player == null || id == null || it == null || !Repo.isSerie(it) || season <= 0) return;
        long d = player.getDuration() / 1000;
        if (d > 0) {
            Repo.putEpProg(this, id, season, ep, d, d);
            ach(Logros.finished(this, id + ":" + season + "x" + ep, true, false, id));
        }
    }

    /** Episodios seguidos que han pasado solos, sin que nadie toque el control ni la pantalla («¿Sigues viendo?»). */
    private static int autoChain = 0;

    /** Cualquier toque o tecla significa que hay alguien viendo: se reinicia la cuenta. */
    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        autoChain = 0;
    }

    /** 2.90: «¿Sigues viendo?» con cuenta atrás de 60 s. «Sigo aquí» continúa; sin respuesta, sale y deja «Continuar viendo» en el siguiente. */
    private android.app.AlertDialog siguesDlg;
    private final Runnable siguesTick = new Runnable() {
        int left;
        @Override
        public void run() {
            if (siguesDlg == null || !siguesDlg.isShowing()) return;
            if (siguesLeft <= 0) {
                try {
                    siguesDlg.dismiss();
                } catch (Throwable ignored) {
                }
                finish();
                return;
            }
            siguesDlg.setMessage("Pausamos en " + siguesLeft + " s para no gastar tu internet.\nContinúas en T" + siguesS + " · E" + siguesE);
            siguesLeft--;
            h.postDelayed(this, 1000);
        }
    };
    private int siguesLeft, siguesS, siguesE;

    private void preguntarSigues(int ns, int ne) {
        if (isFinishing()) return;
        try {
            if (player != null) player.pause();
        } catch (Throwable ignored) {
        }
        siguesS = ns;
        siguesE = ne;
        siguesLeft = 60;
        siguesDlg = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("¿Sigues viendo?")
                .setMessage(" ")
                .setCancelable(false)
                .setPositiveButton("Sigo aquí", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        h.removeCallbacks(siguesTick);
                        autoChain = 0;
                        ended = false;
                        nextCancelled = false;
                        if (player != null) player.play();
                        playNext();
                    }
                })
                .setNegativeButton("Salir", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int w) {
                        h.removeCallbacks(siguesTick);
                        finish();
                    }
                }).create();
        siguesDlg.show();
        try {
            siguesDlg.getButton(android.app.AlertDialog.BUTTON_POSITIVE).requestFocus();
        } catch (Throwable ignored) {
        }
        h.post(siguesTick);
    }

    private boolean playNext() {
        markWatched();
        findNext();
        if (nextEp == null) return false;
        Repo.Ep next = nextEp;
        int ns = nextSeason;
        Repo.putProg(this, id, 0, 0, ns, next.n);
        // Si pasaron 3 episodios seguidos sin tocar nada, se detiene (TV encendida con nadie viendo): «Continuar viendo» queda en el siguiente
        if (autoChain >= 3) {
            autoChain = 0;
            ended = true;
            hideNext();
            preguntarSigues(ns, next.n);
            return true;
        }
        autoChain++;
        Repo.Srv sv = Repo.pick(next.srv, lang);
        if (sv != null && sv.direct) {
            season = ns;
            ep = next.n;
            lang = sv.lang;
            Repo.dropProg(this, id);
            Repo.putProg(this, id, 0, 0, ns, next.n);
            load(sv.url);
            return true;
        }
        if (sv != null) {
            Nav.play(this, it, ns, next.n, sv);
            finish();
            return true;
        }
        return false;
    }

    /** Episodio anterior (botón «anterior» del control). */
    private void playPrev() {
        if (it == null || !Repo.isSerie(it) || season <= 0) return;
        Repo.Ep prev = null;
        int ps = 0;
        for (Repo.Season sn : Repo.seasons(it)) {
            for (Repo.Ep e : sn.eps) {
                if (sn.n < season || (sn.n == season && e.n < ep)) {
                    prev = e;
                    ps = sn.n;
                }
            }
        }
        if (prev == null) {
            android.widget.Toast.makeText(this, "Este es el primer episodio", android.widget.Toast.LENGTH_SHORT).show();
            return;
        }
        Repo.Srv sv = Repo.pick(prev.srv, lang);
        if (sv == null) return;
        markWatched();
        hideNext();
        Repo.putProg(this, id, 0, 0, ps, prev.n);
        if (sv.direct) {
            season = ps;
            ep = prev.n;
            lang = sv.lang;
            Repo.dropProg(this, id);
            Repo.putProg(this, id, 0, 0, ps, prev.n);
            load(sv.url);
        } else {
            Nav.play(this, it, ps, prev.n, sv);
            finish();
        }
    }

    private void onEnded() {
        if (ended) return;
        ended = true;
        hideNext();
        markWatched();
        if (nextCancelled && nextEp != null && id != null) { // canceló la cuenta: no avanza solo; "Continuar viendo" queda en el siguiente
            Repo.putProg(this, id, 0, 0, nextSeason, nextEp.n);
            finish();
            return;
        }
        if (it != null && Repo.isSerie(it) && playNext()) return;
        if (id != null) Repo.dropProg(this, id);
        finish();
    }

    private void save() {
        if (player == null || id == null || ended) return;
        long d = player.getDuration() / 1000, t = player.getCurrentPosition() / 1000;
        if (d <= 0) return;
        boolean serie = it != null && Repo.isSerie(it);
        // En créditos / al final: según la marca de créditos del panel, o el último 6 % del video
        // 2.61: sin marca de créditos, cuenta como terminado el último 8 % (o los últimos 3 min en películas largas)
        boolean fin = t > d * 0.92 || (d > 3600 && d - t < 180) || (finD > 30 && finD < d - 3 && t >= finD);
        if (fin) {
            if (serie) {
                Repo.putEpProg(this, id, season, ep, d, d); // visto completo
                findNext();
                ach(Logros.finished(this, id + ":" + season + "x" + ep, true, nextEp == null, id));
                if (nextEp == null) { // último episodio de la última temporada: sale de «Continuar viendo»
                    if (Repo.prog(this, id) != null) Repo.dropProg(this, id);
                } else {
                    JSONObject cur = Repo.prog(this, id);
                    if (cur == null || cur.optInt("s", 0) != nextSeason || cur.optInt("e", 0) != nextEp.n) {
                        Repo.putProg(this, id, 0, 0, nextSeason, nextEp.n); // «Continuar viendo» pasa al siguiente episodio
                    }
                }
                return;
            }
            ach(Logros.finished(this, id, false, false, id));
            if (Repo.prog(this, id) != null) Repo.dropProg(this, id); // película en créditos: ya la vio
        } else if (t > 5) {
            Repo.putProg(this, id, t, d, season, ep);
            if (serie) Repo.putEpProg(this, id, season, ep, t, d);
        }
    }

    private void hint(String s) {
        hintTv.setText(s);
        hintTv.setVisibility(View.VISIBLE);
        h.removeCallbacks(hideHint);
        h.postDelayed(hideHint, 900);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getAction() == KeyEvent.ACTION_DOWN && errBox.getVisibility() != View.VISIBLE) {
            int k = e.getKeyCode();
            boolean ok = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER;
            boolean ctl = pv != null && pv.isControllerFullyVisible();
            if (overlayVisible(nextBox) && !ctl) {
                if (ok) {
                    goNextNow();
                    return true;
                }
                if (k == KeyEvent.KEYCODE_DPAD_DOWN) {
                    nextCancelled = true;
                    hideNext();
                    return true;
                }
            }
            if (overlayVisible(introBtn) && (!ctl || introBtn.isFocused()) && ok) {
                skipIntro();
                return true;
            }
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && pv != null && pv.isControllerFullyVisible()) armAutoHide();
        // 3.01: ya en la fila de abajo (play, atrasar, adelantar, anterior/siguiente, ajustes, 1x, temporizador, Aa), «abajo» no hace nada
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN && pv != null && pv.isControllerFullyVisible() && errBox.getVisibility() != View.VISIBLE) {
            View f = getCurrentFocus();
            if (f != null) {
                int fid = f.getId();
                if (f == spBtn || f == slBtn || f == szBtn
                        || fid == androidx.media3.ui.R.id.exo_play_pause || fid == androidx.media3.ui.R.id.exo_rew || fid == androidx.media3.ui.R.id.exo_ffwd
                        || fid == androidx.media3.ui.R.id.exo_prev || fid == androidx.media3.ui.R.id.exo_next || fid == androidx.media3.ui.R.id.exo_settings) {
                    return true;
                }
            }
        }
        if (player != null && e.getAction() == KeyEvent.ACTION_DOWN && !pv.isControllerFullyVisible() && errBox.getVisibility() != View.VISIBLE) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    player.seekTo(Math.max(0, player.getCurrentPosition() - 10000));
                    hint("⏪ 10 s");
                    return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    player.seekTo(player.getCurrentPosition() + 10000);
                    hint("10 s ⏩");
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (player.isPlaying()) player.pause();
                    else player.play();
                    pv.showController();
                    return true;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    pv.showController();
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.immersive(this);
        h.removeCallbacks(saver);
        h.postDelayed(saver, 5000);
        h.removeCallbacks(watchdog);
        h.postDelayed(watchdog, 4000);
        h.removeCallbacks(markTick);
        h.postDelayed(markTick, 1000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        Ui.tipCerrar();
        Sync.flush(this);
        h.removeCallbacks(saver);
        h.removeCallbacks(watchdog);
        h.removeCallbacks(markTick);
        h.removeCallbacks(infoTick);
        h.removeCallbacks(arranque);
        logroTick();
        lastLg = 0;
        save();
        if (player != null) player.pause();
    }

    @Override
    protected void onDestroy() {
        Vistas.enviar(this, it, vistoMs, it != null && Repo.isSerie(it));
        vistoMs = 0;
        reportStalls();
        h.removeCallbacksAndMessages(null);
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }

    @Override
    public void finish() {
        ErrLog.finishTrace(this, "Reproductor");
        super.finish();
    }
}

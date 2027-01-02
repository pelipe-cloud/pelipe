package online.pelipe.tv;

import android.content.Intent;
import android.graphics.Matrix;
import android.graphics.drawable.GradientDrawable;
import android.view.TextureView;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import com.bumptech.glide.Glide;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Inicio: portada destacada y filas tipo Netflix. Antes revisa el acceso de pago si está activado. */
public class MainActivity extends AppCompatActivity {
    private LinearLayout content;
    private View heroPlay;
    // Estado del banner a nivel de proceso: se elige una vez por inicio de la app y no se reinicia al volver al inicio
    private static List<JSONObject> heroItems;
    private static int heroIdx = 0;
    private static String heroFijo = ""; // 3.21: id del título fijado en el primer lugar ("" = ninguno)
    private static List<JSONObject> heroPool = new ArrayList<JSONObject>();
    private static final List<JSONObject> heroBag = new ArrayList<JSONObject>();
    private static java.util.Set<String> teaserIds = new java.util.HashSet<String>();
    private static boolean teaserIdsAsked = false;
    private List<String> genrePick;
    private ImageView heroBg;
    private TextureView heroTex;
    private ExoPlayer heroPlayer;
    private boolean animatedOnce = false;
    private boolean teaserTimed = false;
    private TextView hKind, hTitle, hMeta, hSyn, heroTrailer;
    private LinearLayout heroDots;
    private boolean built = false;
    private String snap = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ErrLog.install(this);
        setContentView(splash("Cargando…"));
        Repo.loadConfig(this, new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                if (Repo.accesoApp) {
                    Repo.IO.execute(new Runnable() {
                        @Override
                        public void run() {
                            final int r = Access.verifyStored(getApplicationContext());
                            Repo.MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    if (isFinishing()) return;
                                    if (r == Access.OK) start();
                                    else {
                                        Intent i = new Intent(MainActivity.this, GateActivity.class);
                                        i.putExtra("motivo", r);
                                        startActivity(i);
                                        finish();
                                    }
                                }
                            });
                        }
                    });
                } else {
                    start();
                }
            }
        });
    }

    private View splash(String msg) {
        return Splash.view(this, msg);
    }

    private void start() {
        Repo.load(this, false, new Repo.Listener() {
            @Override
            public void onData() {
                if (isFinishing()) return;
                whenReady();
            }

            @Override
            public void onError(String msg) {
                if (isFinishing()) return;
                showError(msg);
            }
        });
    }

    private static boolean introDone = false;
    private boolean waiting = false;
    private final long t0 = android.os.SystemClock.uptimeMillis();

    /** La primera vez que se abre la app deja ver la animación de entrada (unos 5 s); después entra directo. */
    private void whenReady() {
        if (built || introDone) {
            build();
            return;
        }
        if (waiting) return;
        waiting = true;
        long wait = Math.max(0, 5000 - (android.os.SystemClock.uptimeMillis() - t0));
        Repo.MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                introDone = true;
                build();
            }
        }, wait);
    }

    private void showError(String msg) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setBackgroundColor(Ui.BG);
        l.addView(Ui.text(this, "PELIPE", 40, Ui.ACC2, true));
        TextView t = Ui.text(this, msg, 16, Ui.TX, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(Ui.dp(this, 24), Ui.dp(this, 12), Ui.dp(this, 24), Ui.dp(this, 16));
        l.addView(t);
        TextView btn = Ui.button(this, "Reintentar", true);
        btn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                setContentView(splash("Cargando…"));
                start();
            }
        });
        l.addView(btn);
        setContentView(l);
        btn.requestFocus();
    }

    /** Viene de la tarjeta «Seguir mirando» de Google TV: abre la ficha de ese título (una sola vez por intención). */
    private void openFromWatchNext() {
        Intent in = getIntent();
        if (in == null) return;
        String id = in.getStringExtra("open_id");
        if (id == null) return;
        in.removeExtra("open_id");
        abrirTitulo(id, 0);
    }

    /**
     * 2.69: el aviso push llega apenas se publica, pero el catálogo del sitio tarda un poco en actualizarse.
     * Si el título aún no está, se vuelve a pedir el catálogo cada 12 s (hasta ~4 min) y entonces abre su ficha
     * (antes se quedaba en el inicio).
     */
    private void abrirTitulo(final String id, final int intento) {
        if (isFinishing()) return;
        if (Repo.byId(id) != null) {
            Intent d = new Intent(this, DetailActivity.class);
            d.putExtra("id", id);
            startActivity(d);
            return;
        }
        if (intento >= 20) return;
        if (intento == 0) Toast.makeText(this, "Preparando el título nuevo…", Toast.LENGTH_SHORT).show();
        Repo.load(this, true, new Repo.Listener() {
            @Override
            public void onData() {
            }

            @Override
            public void onError(String msg) {
            }
        });
        Repo.MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                abrirTitulo(id, intento + 1);
            }
        }, 12000);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (built) openFromWatchNext();
        if (built && Ui.tv(this) && intent != null && intent.getStringExtra("open_id") == null) irArriba();
    }

    private ScrollView homeScroll;

    /** 2.84: sube al inicio de la pantalla (se ve el banner) y deja el cursor en «Reproducir». */
    void irArriba() {
        try {
            if (homeScroll != null) homeScroll.scrollTo(0, 0);
        } catch (Throwable ignored) {
        }
        if (heroPlay != null) {
            heroPlay.requestFocus();
            if (homeScroll != null) homeScroll.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        homeScroll.scrollTo(0, 0);
                    } catch (Throwable ignored) {
                    }
                }
            });
        }
    }

    private void pedirPermisoTv() {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 23 && getPackageManager().hasSystemFeature("android.software.leanback")
                    && checkSelfPermission("com.android.providers.tv.permission.WRITE_EPG_DATA") != android.content.pm.PackageManager.PERMISSION_GRANTED
                    && !Repo.sp(this).getBoolean("epg_asked", false)) {
                Repo.sp(this).edit().putBoolean("epg_asked", true).apply();
                requestPermissions(new String[]{"com.android.providers.tv.permission.WRITE_EPG_DATA"}, 77);
            }
        } catch (Throwable ignored) {
        }
    }

    private void build() {
        if (!Perfiles.elegido && Perfiles.cuantos(this) > 1) {
            Perfiles.elegir(this, true, false, new Runnable() {
                @Override
                public void run() {
                    build();
                }
            });
            return;
        }
        Perfiles.elegido = true;
        pedirPermisoTv();
        Novedades.pedirPermiso(this);
        Novedades.programar(this);
        Fcm.suscribir(this);
        Updater.check(this);
        openFromWatchNext();
        if (!built) {
            LinearLayout shell = new LinearLayout(this);
            shell.setOrientation(LinearLayout.VERTICAL);
            View tb = Ui.topBar(this, "inicio");
            if (tb != null) shell.addView(tb);
            ScrollView sv = new ScrollView(this);
            homeScroll = sv;
            sv.setVerticalScrollBarEnabled(false);
            sv.setClipChildren(false);
            sv.setClipToPadding(false);
            content = new LinearLayout(this);
            content.setOrientation(LinearLayout.VERTICAL);
            content.setClipChildren(false);
            content.setClipToPadding(false);
            sv.addView(content, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
            if (Ui.tv(this)) shell.addView(sv, svp);
            else {
                // 3.20 (celular): lo de abajo se desvanece hacia la barra del logo, sin borde recto contra el banner
                FrameLayout caja = new FrameLayout(this);
                caja.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                int tq = Ui.TURQ & 0xFFFFFF;
                View velo = new View(this);
                velo.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0xFF000000 | tq, 0xBD000000 | tq, 0x59000000 | tq, 0x1A000000 | tq, tq}));
                caja.addView(velo, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 26), Gravity.TOP));
                shell.addView(caja, svp);
            }
            setContentView(Ui.finish(this, "inicio", shell));
            if (Xmas.on() && !Ui.tv(this)) {
                // 2.67 (celular): la nieve cae desde TODA la barra negra de arriba hacia el banner, y se desvanece al bajar por la lista
                final Xmas.Flakes sn = Xmas.snowHome(this);
                Xmas.homeSnow = sn;
                addContentView(sn, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 206), Gravity.TOP));
                final ScrollView svf = sv;
                sv.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
                    @Override
                    public void onScrollChanged() {
                        float al = 1f - svf.getScrollY() / (float) Ui.dp(MainActivity.this, 150);
                        al = Math.max(0f, Math.min(1f, al));
                        sn.setAlpha(al);
                        int vis = al <= 0f ? View.INVISIBLE : View.VISIBLE;
                        if (sn.getVisibility() != vis) sn.setVisibility(vis);
                    }
                });
            }
            built = true;
        }
        fill();
        if (heroPlay != null) heroPlay.requestFocus();
    }

    // ---- 3.13 (TV): el inicio se rehace al volver del reproductor y al sincronizar; el cursor vuelve a la tarjeta donde estaba ----

    /** {fila, tarjeta, posición} de la tarjeta con el cursor; {"pedir", posición} si está en «¡Solicítala!» / «TU Pelipe»; null en otro caso. */
    private String[] dondeEsta() {
        View f = Ui.tv(this) ? getCurrentFocus() : null;
        if (f == null || content == null) return null;
        if ("pedir".equals(f.getTag())) return new String[]{"pedir", String.valueOf(((ViewGroup) f.getParent()).indexOfChild(f))};
        if (!(f.getTag() instanceof String) || !((String) f.getTag()).startsWith("c:")) return null;
        View c = (View) f.getParent();
        if (!(c.getParent() instanceof ViewGroup)) return null;
        int i = ((ViewGroup) c.getParent()).indexOfChild(c);
        for (android.view.ViewParent p = c.getParent(); p instanceof View; p = p.getParent()) {
            Object t = ((View) p).getTag();
            if (t instanceof String && ((String) t).startsWith("fila:")) return new String[]{(String) t, (String) f.getTag(), String.valueOf(i)};
        }
        return null;
    }

    private boolean volverA(String[] d) {
        if (d == null) return false;
        if (d.length == 2) {
            View p = content.findViewWithTag("pedir");
            if (p == null) return false;
            View q = ((ViewGroup) p.getParent()).getChildAt(Integer.parseInt(d[1]));
            return (q == null ? p : q).requestFocus();
        }
        View fila = content.findViewWithTag(d[0]);
        if (fila == null) return primeraTarjeta("Subidas recientes"); // esa fila ya no está
        View t = fila.findViewWithTag(d[1]);
        if (t != null) return t.requestFocus();
        ViewGroup in = tarjetas(fila); // ese título ya no está en la fila: el que quedó en su lugar
        if (in == null || in.getChildCount() == 0) return false;
        View c = in.getChildAt(Math.min(Integer.parseInt(d[2]), in.getChildCount() - 1));
        return c instanceof ViewGroup && ((ViewGroup) c).getChildAt(0).requestFocus();
    }

    /** La línea de tarjetas de una fila hecha con Ui.row (título + desplazable). */
    private static ViewGroup tarjetas(View fila) {
        View h = fila instanceof ViewGroup ? ((ViewGroup) fila).getChildAt(1) : null;
        View in = h instanceof android.widget.HorizontalScrollView ? ((ViewGroup) h).getChildAt(0) : null;
        return in instanceof ViewGroup ? (ViewGroup) in : null;
    }

    /** Cursor en la primera tarjeta de la primera fila (o de la fila con ese título, si existe). */
    boolean primeraTarjeta(String titulo) {
        View fila = titulo == null ? null : content.findViewWithTag("fila:" + titulo);
        for (int i = 0; fila == null && i < content.getChildCount(); i++) if (tarjetas(content.getChildAt(i)) != null) fila = content.getChildAt(i);
        ViewGroup in = fila == null ? null : tarjetas(fila);
        if (in == null) return false;
        ((View) in.getParent()).scrollTo(0, 0);
        for (int i = 0; i < in.getChildCount(); i++) {
            View c = in.getChildAt(i);
            if (c.getVisibility() == View.VISIBLE && c instanceof ViewGroup) return ((ViewGroup) c).getChildAt(0).requestFocus();
        }
        return false;
    }

    /** Se quitó una tarjeta de «Continuar viendo»: el cursor pasa a la siguiente (o a la anterior si era la última) y, si la fila quedó vacía, a «Subidas recientes». */
    private void trasQuitar(View quitada) {
        if (quitada == null || !(quitada.getParent() instanceof ViewGroup)) return;
        ViewGroup in = (ViewGroup) quitada.getParent();
        int k = in.indexOfChild(quitada);
        View dest = null;
        for (int i = k + 1; i < in.getChildCount() && dest == null; i++) if (in.getChildAt(i).getVisibility() == View.VISIBLE) dest = in.getChildAt(i);
        for (int i = k - 1; i >= 0 && dest == null; i--) if (in.getChildAt(i).getVisibility() == View.VISIBLE) dest = in.getChildAt(i);
        if (dest != null) {
            if (Ui.tv(this)) ((ViewGroup) dest).getChildAt(0).requestFocus();
            return;
        }
        View fila = (View) in.getParent().getParent();
        if (Ui.tv(this)) primeraTarjeta("Subidas recientes");
        content.removeView(fila);
    }

    private void fill() {
        String[] donde = dondeEsta();
        fill0();
        volverA(donde);
    }

    private void fill0() {
        snap = Repo.snap(this);
        stopTeaser();
        content.removeAllViews();
        heroPlay = null;
        List<JSONObject> films = Repo.list(false);
        List<JSONObject> series = Repo.list(true);
        List<JSONObject> every = Repo.list(null);
        if (every.isEmpty()) {
            TextView t = Ui.text(this, "Aún no hay títulos publicados.", 16, Ui.MUTE, false);
            t.setPadding(Ui.margin(this), Ui.dp(this, 30), Ui.margin(this), 0);
            content.addView(t);
            return;
        }
        // Banner: 5 lugares que van rotando entre TODO el catálogo (películas y series), sin repetir
        // hasta haber pasado por todos. Si ya se sabe qué títulos tienen video corto, se prefieren esos.
        JSONObject fijo = Repo.fijado(every);
        String fijoId = fijo == null ? "" : Repo.id(fijo);
        if (heroItems == null) {
            loadTeaserIds();
            heroPool = new ArrayList<JSONObject>();
            for (JSONObject o : every) if (!Repo.fondo(o).isEmpty()) heroPool.add(o);
            if (heroPool.isEmpty()) heroPool.addAll(every);
            quitarDe(heroPool, fijoId);
            heroItems = new ArrayList<JSONObject>();
            if (fijo != null) heroItems.add(fijo);
            int n = Math.min(5 - heroItems.size(), heroPool.size());
            for (int i = 0; i < n; i++) heroItems.add(nextHero());
            heroIdx = 0;
        } else if (!fijoId.equals(heroFijo)) {
            // se fijó, se cambió o se quitó mientras la app estaba abierta
            if (heroItems.size() > 1) quitarDe(heroItems, heroFijo);
            quitarDe(heroItems, fijoId);
            quitarDe(heroPool, fijoId);
            quitarDe(heroBag, fijoId);
            if (fijo != null) heroItems.add(0, fijo);
            else if (heroItems.size() < 5 && heroPool.size() > heroItems.size()) heroItems.add(nextHero());
            while (heroItems.size() > 5) heroItems.remove(heroItems.size() - 1);
            heroIdx = 0;
        }
        heroFijo = fijoId;
        content.addView(hero());
        if (!Repo.modoNinos) { // 2.90: sin pedidos en el perfil infantil
            LinearLayout pb = Pedir.bar(this);
            content.addView(pb);
            Resumen.boton(this, content, pb); // 3.05: «TU Pelipe 2026» (15 dic - 2 ene); en la TV va al lado de «¡Solicítala!»
        }

        // 🔔 Solo si algo que pidió ya está en el catálogo
        List<JSONObject> yaEsta = Pedidos.pendientes(this, every);
        if (!yaEsta.isEmpty()) {
            List<View> cy = new ArrayList<View>();
            for (final JSONObject o : yaEsta) {
                if (cy.size() >= 10) break;
                final int[] nv = Pedidos.epNuevo(this, o);
                View cv = nv == null ? card(o, -1) : cardEp(o, nv[0], nv[1]);
                cy.add(nv == null ? cv : Ui.etiquetaTarjeta(cv, "Nuevo · T" + nv[0] + " · E" + nv[1]));
            }
            filaPedidos = Ui.filaConIcono(Ui.row(this, "Ya está lo que pediste", cy), R.drawable.ic_nav_bell);
            content.addView(filaPedidos);
            cartelPedidos(yaEsta);
        }

        // Continuar viendo
        JSONObject prog = Repo.progAll(this);
        Iterator<String> it = prog.keys();
        List<String> ids = new ArrayList<String>();
        while (it.hasNext()) ids.add(it.next());
        final JSONObject pg = prog;
        Collections.sort(ids, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return Long.compare(pg.optJSONObject(b).optLong("ts", 0), pg.optJSONObject(a).optLong("ts", 0));
            }
        });
        List<View> cards = new ArrayList<View>();
        for (String id : ids) {
            final JSONObject o = Repo.byId(id);
            JSONObject p = prog.optJSONObject(id);
            if (o == null || p == null || !Repo.visible(o)) continue;
            if (Repo.terminado(o, p)) { // ya llegó a los créditos / al final: sale solo de «Continuar viendo»
                Repo.dropProg(this, id);
                continue;
            }
            // 2.90: si ya terminaste ese episodio y hay otro, la tarjeta pasa al siguiente («Siguiente · T1 · E5»)
            String sigTxt = null;
            if (Repo.isSerie(o) && Repo.finEpisodio(o, p)) {
                int[] nx = Repo.siguienteEp(o, p.optInt("s", 0), p.optInt("e", 0));
                if (nx != null) {
                    JSONObject np = Repo.avanzarProg(this, id, nx[0], nx[1]);
                    if (np != null) p = np;
                }
            }
            if (Repo.isSerie(o) && p.optLong("d", 0) <= 0 && p.optInt("s", 0) > 0) sigTxt = "Siguiente · T" + p.optInt("s") + " · E" + p.optInt("e");
            long d = p.optLong("d", 0), t = p.optLong("t", 0);
            int pct = d > 0 ? (int) (t * 100 / d) : 3;
            final String pid = id;
            // 2.97: tarjeta horizontal con la imagen de donde quedaste (still del episodio si lo hay, si no el fondo)
            String imgEp = null;
            try {
                if (Repo.isSerie(o) && p.optInt("s", 0) > 0) {
                    Repo.Ep ee = Nav.findEp(Repo.seasons(o), p.optInt("s", 0), p.optInt("e", 0));
                    if (ee != null && ee.img != null && !ee.img.isEmpty()) imgEp = ee.img;
                }
            } catch (Throwable ignored) {
            }
            String etiq = sigTxt;
            if (etiq == null) {
                if (Repo.isSerie(o) && p.optInt("s", 0) > 0) etiq = "T" + p.optInt("s") + " · E" + p.optInt("e") + (t > 5 ? " · " + Repo.clock(t) : "");
                else if (t > 5) etiq = "Retomar " + Repo.clock(t);
            }
            final View[] esta = new View[1];
            View cardV = Ui.card(this, o, Ui.dp(this, Ui.tv(this) ? 250 : 200), pct, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Nav.continuar(MainActivity.this, o); // 2.98: directo al episodio / pelicula
                }
            }, new Runnable() {
                @Override
                public void run() {
                    Repo.dropProg(MainActivity.this, pid);
                    snap = Repo.snap(MainActivity.this);
                    Toast.makeText(MainActivity.this, "Quitado de «Continuar viendo»", Toast.LENGTH_SHORT).show();
                    trasQuitar(esta[0]);
                }
            }, imgEp, true);
            esta[0] = cardV;
            if (etiq != null) Ui.etiquetaTarjeta(cardV, etiq, true);
            cards.add(cardV);
        }
        if (!cards.isEmpty()) content.addView(Ui.row(this, "Continuar viendo 👀", cards));

        // Mi lista
        cards = new ArrayList<View>();
        for (String id : Repo.lista(this)) {
            JSONObject o = Repo.byId(id);
            if (o != null && Repo.visible(o)) cards.add(card(o, -1));
        }
        if (!cards.isEmpty()) content.addView(Ui.row(this, "Mis cosas 🔖", cards));

        if (!films.isEmpty()) content.addView(Ui.row(this, "Subidas recientes 🍿", cards(every, 20)));
        // 3.05: series en emisión (con episodios anunciados); la que estrena antes, primero
        final Map<JSONObject, Repo.Ep> prox = new java.util.IdentityHashMap<JSONObject, Repo.Ep>();
        List<JSONObject> emi = new ArrayList<JSONObject>();
        for (JSONObject o : series) {
            Repo.Ep x = Repo.proximo(o);
            if (x == null) continue;
            prox.put(o, x);
            emi.add(o);
        }
        if (!emi.isEmpty()) {
            Collections.sort(emi, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject a, JSONObject b) {
                    String x = prox.get(a).estreno, y = prox.get(b).estreno;
                    return (x.isEmpty() ? "9" : x).compareTo(y.isEmpty() ? "9" : y);
                }
            });
            List<View> ce = new ArrayList<View>();
            for (JSONObject o : emi) {
                if (ce.size() >= 20) break;
                Repo.Ep x = prox.get(o);
                String cu = Repo.estrenoCorto(x.estreno);
                ce.add(Ui.etiquetaTarjeta(card(o, -1), "T" + x.t + " · E" + x.n + (cu.isEmpty() ? "" : " · " + cu), true));
            }
            content.addView(Ui.row(this, "Series en emisión", ce));
        }
        View cal = Repo.modoNinos ? null : Calendario.barra(this);
        if (cal != null) content.addView(cal);
        // 3.05: fila de temporada (Navidad, Halloween, Amor): sale y se va sola; los títulos los marca build.mjs en catalogo.json
        final String[] tem = Repo.temporada();
        if (tem != null) {
            List<JSONObject> lt = new ArrayList<JSONObject>();
            for (JSONObject o : every) if (Repo.tema(o, tem[0]) != null) lt.add(o);
            if (lt.size() >= 3) {
                Collections.sort(lt, new Comparator<JSONObject>() {
                    @Override
                    public int compare(JSONObject a, JSONObject b) {
                        return Repo.tema(b, tem[0]).optInt("p", 0) - Repo.tema(a, tem[0]).optInt("p", 0);
                    }
                });
                List<View> ct = new ArrayList<View>();
                for (JSONObject o : lt) {
                    if (ct.size() >= 40) break; // 3.14: antes 20, y quedaban por fuera
                    JSONObject v = Repo.tema(o, tem[0]);
                    View cv = v.has("e") ? cardEp(o, v.optInt("t", 1), v.optInt("e", 1)) : card(o, -1);
                    ct.add(v.has("e") ? Ui.etiquetaTarjeta(cv, "T" + v.optInt("t", 1) + " · E" + v.optInt("e", 1), true) : cv);
                }
                content.addView(Ui.row(this, tem[1], ct));
            }
        }
        if (!series.isEmpty()) content.addView(Ui.row(this, "Series 📺", cards(series, 20)));

        // Las que más encantan: reacciones reales (las mismas de la web); si aún no hay datos, por calificación
        rowLikes = null;
        allItems = every;
        pintarLikes(Ranking.cached(this), true);
        if (!Ranking.fresh(this)) {
            Ranking.load(this, every, new Ranking.Cb() {
                @Override
                public void done(Map<String, Integer> m) {
                    if (!isDestroyed() && !isFinishing()) pintarLikes(m, false);
                }
            });
        }

        // 3.05: «Porque viste…», según lo último que vio
        JSONObject ult = Repo.ultimoVisto(this);
        if (ult != null) {
            List<JSONObject> pq = Repo.parecidos(this, ult, every, 15);
            if (pq.size() >= 4) content.addView(Ui.row(this, "Porque viste " + Repo.titulo(ult), cards(pq, 15)));
        }

        // Siempre tres géneros, distintos en cada apertura de la app
        Map<String, List<JSONObject>> byG = new LinkedHashMap<String, List<JSONObject>>();
        for (JSONObject o : every) {
            for (String g : Repo.genres(o)) {
                if (!byG.containsKey(g)) byG.put(g, new ArrayList<JSONObject>());
                byG.get(g).add(o);
            }
        }
        if (genrePick == null) {
            List<String> ok = new ArrayList<String>();
            for (Map.Entry<String, List<JSONObject>> e : byG.entrySet()) if (e.getValue().size() >= 3) ok.add(e.getKey());
            Collections.shuffle(ok);
            genrePick = new ArrayList<String>(ok.subList(0, Math.min(3, ok.size())));
        }
        for (String g : genrePick) {
            List<JSONObject> l = byG.get(g);
            if (l == null || l.size() < 3) continue;
            List<JSONObject> sh = new ArrayList<JSONObject>(l);
            Collections.shuffle(sh);
            content.addView(Ui.row(this, Repo.genreEmoji(g) + " " + g, cards(sh, 20)));
        }
        if (!animatedOnce) {
            animatedOnce = true;
            for (int i = 1; i < content.getChildCount(); i++) Ui.slideIn(content.getChildAt(i), i - 1);
        }
        View pad = new View(this);
        content.addView(pad, new LinearLayout.LayoutParams(1, Ui.dp(this, 40)));
    }

    private View filaPedidos, cartel;
    private static boolean cartelHecho; // una sola vez por apertura de la app

    /**
     * 3.05: cartel al abrir la app con lo que pidió y ya está. Uno solo aunque haya varios títulos. No toma el foco del control;
     * en el celular se puede tocar. Cada título se anuncia como mucho en 3 aperturas; la fila sigue hasta que abra la ficha.
     */
    private void cartelPedidos(final List<JSONObject> ya) {
        if (cartelHecho || Repo.modoNinos) return;
        final List<JSONObject> l = new ArrayList<JSONObject>();
        JSONObject vistos;
        try {
            vistos = new JSONObject(Repo.up(this).getString("cartel_n", "{}"));
        } catch (Exception e) {
            vistos = new JSONObject();
        }
        for (JSONObject o : ya) if (vistos.optInt(Pedidos.clave(this, o), 0) < 3) l.add(o);
        if (l.isEmpty()) return;
        cartelHecho = true;
        try {
            for (JSONObject o : l) vistos.put(Pedidos.clave(this, o), vistos.optInt(Pedidos.clave(this, o), 0) + 1);
            Repo.up(this).edit().putString("cartel_n", vistos.toString()).apply();
        } catch (Exception ignored) {
        }
        String a = nombrePedido(l.get(0)), msg;
        if (l.size() == 1) msg = "Ya está " + a;
        else if (l.size() == 2) msg = "Ya están " + a + " y " + nombrePedido(l.get(1));
        else msg = "Ya están " + a + ", " + nombrePedido(l.get(1)) + " y " + (l.size() - 2) + " más";
        final String txt = msg;
        Repo.MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing() || isDestroyed() || cartel != null) return;
                mostrarCartel(txt, l);
            }
        }, 1500);
    }

    private String nombrePedido(JSONObject o) {
        return (Pedidos.epNuevo(this, o) != null ? "el episodio nuevo de " : "") + Repo.titulo(o);
    }

    private void mostrarCartel(String txt, final List<JSONObject> l) {
        final boolean tv = Ui.tv(this);
        final LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
        b.setBackground(Ui.shape(0xF0101C1B, Ui.ACC2, Ui.dp(this, 1), Ui.dp(this, 12)));
        b.setElevation(Ui.dp(this, 12));
        b.setFocusable(false);
        ImageView c = new ImageView(this); // la campana, con el mismo estilo de los iconos del menú
        c.setImageResource(R.drawable.ic_nav_bell);
        c.setColorFilter(Ui.ACC2);
        b.addView(c, new LinearLayout.LayoutParams(Ui.dp(this, tv ? 30 : 26), Ui.dp(this, tv ? 30 : 26)));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        TextView t1 = Ui.text(this, txt, tv ? 17 : 15, Ui.TX, true);
        t1.setMaxLines(2);
        t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(t1);
        col.addView(Ui.text(this, tv ? "Baja a «Ya está lo que pediste»" : (l.size() == 1 ? "Toca para verla" : "Toca para verlas"), 12, Ui.MUTE, false));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        cp.leftMargin = Ui.dp(this, 12);
        b.addView(col, cp);
        int w = Math.min(getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 24), Ui.dp(this, tv ? 380 : 330));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.END); // a la derecha, igual que el aviso de los logros
        lp.topMargin = Ui.dp(this, tv ? 20 : 64);
        lp.rightMargin = Ui.dp(this, tv ? 32 : 12);
        addContentView(b, lp);
        cartel = b;
        if (!tv) b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                quitarCartel();
                if (l.size() == 1) {
                    int[] nv = Pedidos.epNuevo(MainActivity.this, l.get(0));
                    Ui.open(MainActivity.this, l.get(0), nv == null ? 0 : nv[0], nv == null ? 0 : nv[1]);
                }
                else if (homeScroll != null && filaPedidos != null) homeScroll.smoothScrollTo(0, filaPedidos.getTop());
            }
        });
        b.setAlpha(0f);
        b.setTranslationX(Ui.dp(this, 80));
        b.animate().alpha(1f).translationX(0f).setDuration(320).start();
        Repo.MAIN.postDelayed(new Runnable() {
            @Override
            public void run() {
                quitarCartel();
            }
        }, 8000);
    }

    private void quitarCartel() {
        final View b = cartel;
        if (b == null) return;
        cartel = null;
        b.animate().alpha(0f).translationX(Ui.dp(this, 80)).setDuration(260).withEndAction(new Runnable() {
            @Override
            public void run() {
                if (b.getParent() instanceof ViewGroup) ((ViewGroup) b.getParent()).removeView(b);
            }
        }).start();
    }

    private View rowLikes;
    private List<JSONObject> allItems;

    private void pintarLikes(Map<String, Integer> m, boolean inicial) {
        if (content == null || allItems == null) return;
        List<JSONObject> l = Ranking.top(allItems, m, 15);
        if (l.size() < 3) { // todavía casi no hay reacciones: se usa la calificación
            List<JSONObject> best = new ArrayList<JSONObject>(allItems);
            Collections.sort(best, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject a, JSONObject b) {
                    return Double.compare(Repo.rating(b), Repo.rating(a));
                }
            });
            l = new ArrayList<JSONObject>();
            for (JSONObject o : best) if (Repo.rating(o) > 0 && l.size() < 15) l.add(o);
        }
        if (l.size() < 3) return;
        View nr = Ui.row(this, "Las que más encantan ❤️", cards(l, 15));
        if (inicial) {
            content.addView(nr);
        } else {
            int idx = rowLikes == null ? -1 : content.indexOfChild(rowLikes);
            if (idx < 0 || rowLikes.hasFocus()) return; // no se cambia la fila si la persona está en ella
            content.removeViewAt(idx);
            content.addView(nr, idx);
        }
        rowLikes = nr;
    }

    private List<View> cards(List<JSONObject> l, int max) {
        List<View> r = new ArrayList<View>();
        for (JSONObject o : l) {
            if (r.size() >= max) break;
            r.add(card(o, -1));
        }
        return r;
    }

    /** Tarjeta que abre la ficha ubicada en un episodio. */
    private View cardEp(final JSONObject o, final int s, final int e) {
        return Ui.card(this, o, Ui.cardW(this), -1, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.open(MainActivity.this, o, s, e);
            }
        });
    }

    private View card(final JSONObject o, int pct) {
        return Ui.card(this, o, Ui.cardW(this), pct, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.open(MainActivity.this, o);
            }
        });
    }

    private View hero() {
        final boolean tv = Ui.tv(this);
        int w = getResources().getDisplayMetrics().widthPixels;
        FrameLayout f = new FrameLayout(this);
        f.setClipChildren(true);
        // Recorte duro: el zoom del banner no puede salirse del marco
        f.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override
            public void getOutline(View view, android.graphics.Outline o) {
                o.setRect(0, 0, view.getWidth(), view.getHeight());
            }
        });
        f.setClipToOutline(true);
        f.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, tv ? 320 : 290)));
        heroBg = new ImageView(this);
        heroBg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heroBg.setBackgroundColor(Ui.BG2);
        f.addView(heroBg, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        heroTex = new TextureView(this);
        heroTex.setAlpha(0f);
        f.addView(heroTex, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        final int t = Ui.TURQ & 0xFFFFFF; // 3.19: el banner se funde con el fondo turquesa
        View left = new View(this);
        left.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, tv ? new int[]{0xF2000000 | t, 0x99000000 | t, 0x26000000 | t, t} : new int[]{0x4D000000, 0x26000000, 0} /* 3.22: sombra neutra, sin teñir de turquesa la imagen */));
        f.addView(left, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View bottom = new View(this);
        bottom.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0xFF000000 | t, t}));
        FrameLayout.LayoutParams bpp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, tv ? 48 : 28));
        bpp.gravity = Gravity.BOTTOM;
        // 3.21: la imagen se ve más; una sombra suave para leer el texto y solo el borde de abajo se funde con el fondo
        View sombra = new View(this);
        sombra.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, tv ? new int[]{0x80000000 | t, 0x33000000 | t, t} : new int[]{0x80000000, 0x40000000, 0}));
        f.addView(sombra, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, tv ? 170 : 220), Gravity.BOTTOM));
        f.addView(bottom, bpp);

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setGravity(Gravity.BOTTOM);
        info.setClipChildren(false);
        info.setClipToPadding(false);
        int m = Ui.margin(this);
        info.setPadding(m, Ui.dp(this, 16), tv ? 0 : m, Ui.dp(this, 30));
        FrameLayout.LayoutParams ip = new FrameLayout.LayoutParams(tv ? (int) (w * 0.55f) : ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        f.addView(info, ip);

        hKind = Ui.text(this, "", 12, Ui.ACC2, true);
        hKind.setLetterSpacing(0.12f);
        info.addView(hKind);
        hTitle = Ui.text(this, "", tv ? 32 : 26, Ui.TX, true);
        hTitle.setMaxLines(2);
        hTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        hTitle.setPadding(0, Ui.dp(this, 4), 0, 0);
        info.addView(hTitle);
        hMeta = Ui.text(this, "", 13, Ui.MUTE, false);
        hMeta.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 8));
        info.addView(hMeta);
        hSyn = Ui.text(this, "", 14, 0xFFD3D3E0, false);
        hSyn.setMaxLines(tv ? 3 : 2);
        hSyn.setLineSpacing(0, 1.15f);
        hSyn.setEllipsize(android.text.TextUtils.TruncateAt.END);
        info.addView(hSyn);

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setClipChildren(false);
        btns.setClipToPadding(false);
        btns.setPadding(Ui.dp(this, 3), Ui.dp(this, 14), Ui.dp(this, 3), Ui.dp(this, 3));
        TextView play = Ui.button(this, "Reproducir", true);
        play.setText(Ui.conPlay(this, "Reproducir", 0xFFFFFFFF, 20));
        play.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Nav.quick(MainActivity.this, heroItems.get(heroIdx));
            }
        });
        heroTrailer = Ui.button(this, "Ver tráiler", false);
        heroTrailer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Nav.trailer(MainActivity.this, heroItems.get(heroIdx));
            }
        });
        TextView more = Ui.button(this, tv ? "Más información" : "Info", false);
        more.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Ui.open(MainActivity.this, heroItems.get(heroIdx));
            }
        });
        btns.addView(play);
        LinearLayout.LayoutParams tp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.leftMargin = Ui.dp(this, 10);
        btns.addView(heroTrailer, tp);
        LinearLayout.LayoutParams mp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mp.leftMargin = Ui.dp(this, 10);
        btns.addView(more, mp);
        info.addView(btns);
        play.setTag("heroplay");
        heroPlay = play;

        // Puntitos del carrusel
        heroDots = new LinearLayout(this);
        heroDots.setOrientation(LinearLayout.HORIZONTAL);
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dp.gravity = Gravity.BOTTOM | Gravity.END;
        dp.setMargins(0, 0, m, Ui.dp(this, 12));
        for (int i = 0; i < heroItems.size(); i++) {
            View d = new View(this);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(Ui.dp(this, 8), Ui.dp(this, 8));
            l.leftMargin = Ui.dp(this, 5);
            heroDots.addView(d, l);
        }
        if (heroItems.size() > 1) f.addView(heroDots, dp);
        showHero(false);
        // 2.66: Navidad — nieve que cae un poco sobre el banner (no llega al fondo) y solo en el home
        if (Xmas.on() && tv) {
            Xmas.Flakes sn = Xmas.snowHome(this);
            Xmas.homeSnow = sn;
            f.addView(sn, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 170)));
        } else if (!Xmas.on()) {
            Xmas.homeSnow = null;
        }
        return f;
    }

    private void showHero(boolean fade) {
        if (heroItems == null || heroItems.isEmpty()) return;
        JSONObject o = heroItems.get(heroIdx);
        hKind.setText(Repo.isSerie(o) ? "SERIE" : "PELÍCULA");
        hTitle.setText(Repo.titulo(o));
        hMeta.setText(Repo.meta(o));
        String syn = Repo.sinopsis(o);
        hSyn.setText(syn);
        hSyn.setVisibility(syn.isEmpty() ? View.GONE : View.VISIBLE);
        heroTrailer.setVisibility(Nav.hasTrailer(o) ? View.VISIBLE : View.GONE);
        String img = Repo.fondo(o).isEmpty() ? Repo.poster(o) : Repo.fondo(o);
        int w = getResources().getDisplayMetrics().widthPixels;
        if (!img.isEmpty()) {
            heroBg.setAlpha(fade ? 0.3f : 1f);
            Glide.with(this).load(img).timeout(Ui.ESPERA).error(Glide.with(this).load(img).timeout(Ui.ESPERA)).override(Math.max(w, 800), Ui.dp(this, 320)).centerCrop().dontAnimate().into(heroBg);
            if (fade) android.animation.ObjectAnimator.ofFloat(heroBg, "alpha", 0.3f, 1f).setDuration(450).start();
        }
        // Zoom lento (Ken Burns) mientras se ve el banner
        heroBg.animate().cancel();
        heroBg.setScaleX(1f);
        heroBg.setScaleY(1f);
        heroBg.animate().scaleX(1.03f).scaleY(1.03f).setDuration(12000).setStartDelay(0)
                .setInterpolator(new android.view.animation.LinearInterpolator()).start();
        // Teaser corto (si existe) tras un momento
        stopTeaser();
        Repo.MAIN.postDelayed(teaserRun, 1500);
        scheduleRotate(11000); // sin teaser: cambia a los ~11 s; con teaser se ajusta a 3 repeticiones
        for (int i = 0; i < heroDots.getChildCount(); i++) {
            heroDots.getChildAt(i).setBackground(Ui.shape(i == heroIdx ? Ui.ACC2 : 0x66FFFFFF, 0, 0, Ui.dp(this, 4)));
        }
    }

    private final Runnable teaserRun = new Runnable() {
        @Override
        public void run() {
            startTeaser();
        }
    };

    /** URL del teaser: campo "teaser" del título o la convención teasers/<id>.mp4 en R2. */
    private String teaserUrl(JSONObject o) {
        String u = Repo.str(o, "teaser");
        if (u.startsWith("http")) return u;
        // el parámetro cambia cada día: así un "no existe" viejo guardado en la caché de Cloudflare se refresca solo
        return "https://media.pelipe.online/teasers/" + Repo.id(o) + ".mp4?d=" + (System.currentTimeMillis() / 86400000L);
    }

    private void stopTeaser() {
        Repo.MAIN.removeCallbacks(teaserRun);
        if (heroPlayer != null) {
            try {
                heroPlayer.release();
            } catch (Exception ignored) {
            }
            heroPlayer = null;
        }
        Repo.MAIN.removeCallbacks(mirarFranjas);
        if (heroTex != null) {
            heroTex.animate().cancel();
            heroTex.setAlpha(0f);
        }
    }

    private void startTeaser() {
        if (heroItems == null || heroItems.isEmpty() || heroTex == null || heroPlayer != null) return;
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null && cm.isActiveNetworkMetered()) return; // con datos móviles no gastamos
        } catch (Exception ignored) {
        }
        if (Teaser.malo(this, Repo.id(heroItems.get(heroIdx)))) return; // iba a tirones en este equipo: queda la imagen
        String u = teaserUrl(heroItems.get(heroIdx));
        teaserTimed = false;
        zoom = 1f;
        zoomT = 0;
        franjaAntes = 0;
        ExoPlayer p = Teaser.build(this);
        Teaser.vigilar(this, p, Repo.id(heroItems.get(heroIdx)), Repo.titulo(heroItems.get(heroIdx)), true, new Runnable() {
            @Override
            public void run() {
                stopTeaser();
                scheduleRotate(4000);
            }
        });
        p.setVolume(0f);
        p.setRepeatMode(Player.REPEAT_MODE_OFF); // una sola reproducción
        p.setVideoTextureView(heroTex);
        p.addListener(new Player.Listener() {
            @Override
            public void onVideoSizeChanged(VideoSize vs) {
                cropTeaser(vs);
            }

            @Override
            public void onRenderedFirstFrame() {
                if (heroTex != null && Ui.tv(MainActivity.this)) heroTex.animate().alpha(1f).setDuration(500).start();
                else if (heroTex != null && zoomT == 0) { // celular: primero se mira si trae franjas negras y luego aparece
                    heroTex.setAlpha(0.02f);
                    zoomT = 1;
                    Repo.MAIN.postDelayed(mirarFranjas, 250);
                }
                if (heroPlayer != null && !teaserTimed) {
                    teaserTimed = true; // el temporizador se programa una sola vez por video
                    long d = heroPlayer.getDuration();
                    // se ve una sola vez y luego pasa al siguiente título
                    scheduleRotate(d > 0 ? Math.max(6000L, d + 300) : 12000L);
                }
            }

            @Override
            public void onPlayerError(PlaybackException e) {
                Repo.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        stopTeaser(); // sin teaser: queda la imagen
                        scheduleRotate(6000);
                    }
                });
            }
        });
        p.setMediaItem(MediaItem.fromUri(u));
        p.prepare();
        p.play();
        heroPlayer = p;
    }

    /** Recorte tipo "cover" para que el video llene el banner sin deformarse. */
    private void cropTeaser(VideoSize vs) {
        vsTeaser = vs;
        if (heroTex == null || vs.width <= 0 || vs.height <= 0) return;
        float w = heroTex.getWidth(), h = heroTex.getHeight();
        if (w <= 0 || h <= 0) return;
        float a = (float) vs.width / vs.height, b = w / h;
        float sx = a > b ? a / b : 1f, sy = a > b ? 1f : b / a;
        Matrix m = new Matrix();
        m.setScale(sx * zoom, sy * zoom, w / 2f, h / 2f);
        heroTex.setTransform(m);
    }

    // 3.23 (celular): muchos tráileres traen franjas negras arriba y abajo dentro del propio video. En el banner se veía un hueco oscuro bajo el logo
    // y un corte recto. Se miden en un cuadro muy pequeño del video y se agranda la imagen lo justo para que queden fuera.
    private VideoSize vsTeaser;
    private float zoom = 1f;
    private int zoomT = 0, franjaAntes = 0;
    private final Runnable mirarFranjas = new Runnable() {
        @Override
        public void run() {
            if (heroPlayer == null || heroTex == null || zoomT <= 0) return;
            int f = franja(heroTex);
            // dos medidas seguidas iguales: así una escena oscura no se confunde con una franja
            if (f > 0 && Math.abs(f - franjaAntes) <= 1) {
                zoom = 1.02f * ALTO / (ALTO - 2f * Math.max(f, franjaAntes));
                if (vsTeaser != null) cropTeaser(vsTeaser);
                zoomT = 9;
            }
            franjaAntes = f;
            zoomT++;
            if (zoomT == 3 || zoomT >= 10) heroTex.animate().alpha(1f).setDuration(500).start();
            if (zoomT < 9) Repo.MAIN.postDelayed(this, zoomT < 3 ? 250 : 900);
        }
    };
    private static final int ALTO = 90;

    /** Filas negras (de 90) que hay a la vez arriba y abajo del cuadro actual; 0 = no hay franjas o no se puede saber. */
    private static int franja(TextureView t) {
        try {
            android.graphics.Bitmap b = t.getBitmap(24, ALTO);
            if (b == null) return 0;
            int[] px = new int[24 * ALTO];
            b.getPixels(px, 0, 24, 0, 0, 24, ALTO);
            b.recycle();
            int arriba = 0, abajo = 0;
            while (arriba < ALTO / 2 && negra(px, arriba)) arriba++;
            while (abajo < ALTO / 2 && negra(px, ALTO - 1 - abajo)) abajo++;
            // simétricas y de un tamaño normal (de 2:1 a 2.76:1 dentro de 16:9)
            return Math.abs(arriba - abajo) <= 2 && arriba >= 4 && arriba <= 18 ? Math.min(arriba, abajo) : 0;
        } catch (Throwable e) {
            return 0;
        }
    }

    private static boolean negra(int[] px, int y) {
        for (int x = 0; x < 24; x++) {
            int c = px[y * 24 + x];
            if (((c >> 16) & 255) > 26 || ((c >> 8) & 255) > 26 || (c & 255) > 26) return false;
        }
        return true;
    }

    /** Siguiente título del banner: bolsa mezclada de todo el catálogo; no repite hasta vaciarla. */
    private static void quitarDe(List<JSONObject> l, String id) {
        if (!id.isEmpty()) for (int i = l.size() - 1; i >= 0; i--) if (id.equals(Repo.id(l.get(i)))) l.remove(i);
    }

    private JSONObject nextHero() {
        if (heroBag.isEmpty()) {
            List<JSONObject> pref = new ArrayList<JSONObject>();
            if (!teaserIds.isEmpty()) {
                for (JSONObject o : heroPool) if (teaserIds.contains(Repo.id(o))) pref.add(o);
            }
            heroBag.addAll(pref.size() >= 8 ? pref : heroPool);
            Collections.shuffle(heroBag);
            if (heroItems != null && heroBag.size() > heroItems.size()) heroBag.removeAll(heroItems);
        }
        return heroBag.remove(0);
    }

    /** Lista de títulos que tienen teaser (teasers/index.json en R2). Se guarda para el próximo inicio. */
    private void loadTeaserIds() {
        if (teaserIdsAsked) return;
        teaserIdsAsked = true;
        try {
            String saved = Repo.sp(this).getString("teaser_ids", "");
            for (String s : saved.split(",")) if (!s.isEmpty()) teaserIds.add(s);
        } catch (Exception ignored) {
        }
        final android.content.Context app = getApplicationContext();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String body = Repo.http("GET", "https://media.pelipe.online/teasers/index.json?h=" + (System.currentTimeMillis() / 3600000L), null, 8000);
                    org.json.JSONArray a = new JSONObject(body).getJSONArray("ids");
                    final java.util.HashSet<String> ids = new java.util.HashSet<String>();
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < a.length(); i++) {
                        String id = a.optString(i, "");
                        if (id.isEmpty()) continue;
                        ids.add(id);
                        if (sb.length() > 0) sb.append(',');
                        sb.append(id);
                    }
                    Repo.sp(app).edit().putString("teaser_ids", sb.toString()).apply();
                    Repo.MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            teaserIds = ids;
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    private final Runnable rotate = new Runnable() {
        @Override
        public void run() {
            if (heroItems != null && heroItems.size() > 1) {
                heroIdx = (heroIdx + 1) % heroItems.size();
                // el lugar que sigue se renueva con un título que aún no se ha mostrado
                // (el primero no cambia si es el título fijado desde el panel)
                if (heroPool.size() > heroItems.size() && !(heroIdx == 0 && !heroFijo.isEmpty())) heroItems.set(heroIdx, nextHero());
                showHero(true);
            }
        }
    };

    private void scheduleRotate(long ms) {
        Repo.MAIN.removeCallbacks(rotate);
        Repo.MAIN.postDelayed(rotate, ms);
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (Ui.noSaltarAlMenu(this, e)) return true; // 2.69: abajo/arriba no abren el menú lateral por error
        return super.dispatchKeyEvent(e);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.resume(this);
        Ui.refreshCuenta(this);
        Sync.pull(this, new Runnable() {
            @Override
            public void run() {
                if (built && !isFinishing() && !Repo.all.isEmpty()) {
                    fill();
                    // 2.76: al reconstruir el inicio el cursor vuelve a «Reproducir» de la portada (antes quedaba en cualquier parte)
                    View fc = getCurrentFocus();
                    if (Ui.tv(MainActivity.this) && heroPlay != null && (fc == null || !fc.isAttachedToWindow() || Ui.esTab(fc))) heroPlay.requestFocus();
                }
            }
        });
        // Al volver del reproductor o de una ficha: refrescar "Continuar viendo" / "Mi lista" si cambiaron
        if (built && !snap.equals(Repo.snap(this)) && !Repo.all.isEmpty()) {
            fill();
            View fv = getCurrentFocus(); // 3.13: si volvió a su tarjeta, ahí se queda; si no, a «Reproducir»
            if (heroPlay != null && (fv == null || !fv.isAttachedToWindow() || Ui.esTab(fv))) heroPlay.requestFocus();
        }
        // TV: al volver (atrás o desde otra pestaña) el menú se cierra y el cursor queda en el contenido (antes quedaba en «Inicio» con el menú abierto)
        if (built && Ui.tv(this)) {
            View f = getCurrentFocus();
            if (Ui.esTab(f)) {
                if (Ui.railClose != null) Ui.railClose.run();
                if (heroPlay != null) heroPlay.requestFocus();
                else Ui.enfocarContenido(this);
            }
        }
        Repo.MAIN.removeCallbacks(autoSync);
        Repo.MAIN.postDelayed(autoSync, 10000);
        Repo.MAIN.removeCallbacks(rotate);
        if (built) {
            scheduleRotate(11000);
            Repo.MAIN.removeCallbacks(teaserRun);
            Repo.MAIN.postDelayed(teaserRun, 1500);
        }
    }

    /** Sincronización automática con la cuenta cada 10 s mientras la app está abierta. */
    private final Runnable autoSync = new Runnable() {
        @Override
        public void run() {
            Sync.flush(MainActivity.this);
            Sync.pullNow(MainActivity.this, new Runnable() {
                @Override
                public void run() {
                    if (built && !isFinishing() && !Repo.all.isEmpty()) fill();
                }
            });
            Repo.MAIN.postDelayed(this, 10000);
        }
    };

    @Override
    protected void onPause() {
        super.onPause();
        Sync.flush(this);
        Repo.MAIN.removeCallbacks(autoSync);
        Repo.MAIN.removeCallbacks(rotate);
        stopTeaser();
        Preview.hide();
        CardClip.detener();
        Trailer.dismiss();
    }

    @Override
    protected void onDestroy() {
        Xmas.homeSnow = null;
        super.onDestroy();
        stopTeaser();
    }

    @Override
    public void finish() {
        ErrLog.finishTrace(this, "Inicio");
        super.finish();
    }
}

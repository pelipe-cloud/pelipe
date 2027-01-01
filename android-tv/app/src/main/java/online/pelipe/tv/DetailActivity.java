package online.pelipe.tv;

import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Ficha de una película o serie (diseño 2.44).
 * Celular: héroe con fondo, idiomas, sinopsis con "Leer más", reparto en círculos y barra de acciones fija abajo.
 * TV: pantalla dividida; a la izquierda datos y botones grandes, a la derecha un panel con pestañas
 * (Episodios · Reparto · Similares), con el menú lateral de siempre.
 */
public class DetailActivity extends AppCompatActivity {
    private JSONObject it;
    private boolean serie, tv;
    private List<Repo.Srv> srvs = new ArrayList<Repo.Srv>();
    private List<Repo.Season> seasons = new ArrayList<Repo.Season>();
    private int curSrv = 0;
    private int curSeason = 0;
    private String lang = "lat";
    private LinearLayout col;
    private TextView playBtn, listBtn, likeBtn;
    private LinearLayout langBox, epsBox, seasonBox, contBox, castBox, simBox, tabsRow, tabBody;
    private View selView, focusEp, tabSel, seasonSel;
    private boolean volvi, upSalto; // 2.90: volvi = ya se salió de la ficha una vez (reproductor); upSalto = salto de «arriba» sostenido en curso
    private int lastS = -1, lastE = -1;
    private ScrollView bodyScroll;
    private LinearLayout btnsRow, btnsRow2;
    private final List<TextView> iconList = new ArrayList<TextView>();
    private int epNext = 0, epLimit = 40;
    // 2.90 (TV): temporadas con más de 50 episodios se muestran por rangos de 25 (chips «1 – 25», «26 – 50»…)
    private static final int RANGO = 25, RANGO_UMBRAL = 50;
    private int epFrom = 0, epEnd = 0, rangoElegido = -1, rangoSeason = -1, rangoLastE = -1;
    private View rangoSel;
    private View panel; // TV: columna derecha (pestañas y su contenido)
    private int curTab = 0;
    private JSONObject epMap;
    private int epsGen = 0;
    private boolean focusWanted = false;
    private final List<String> tabNames = new ArrayList<String>();
    private final java.util.Map<Integer, JSONObject> stills = new java.util.HashMap<Integer, JSONObject>();
    private final Set<Integer> stillsAsked = new java.util.HashSet<Integer>(), stillsYa = new java.util.HashSet<Integer>(); // stillsYa: TMDB ya contestó (aunque no tenga nada)

    private int d(int n) {
        return Ui.dp(this, n);
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String id = getIntent().getStringExtra("id");
        it = id == null ? null : Repo.byId(id);
        if (it == null) {
            ErrLog.report(this, "finish", "Detalle", "", 0, "se cerró porque no encontró el título id=" + id + " (catálogo con " + Repo.all.size() + " títulos)");
            finish();
            return;
        }
        tv = Ui.tv(this);
        Pedidos.vistoPorItem(this, it); // si había pedido este título, el aviso ya cuenta como visto
        serie = Repo.isSerie(it);
        lang = Repo.lang(this);
        try { // 2.95: el idioma elegido para este titulo
            String lt = Repo.up(this).getString("lg_" + Repo.id(it), null);
            if (lt != null && !lt.isEmpty()) lang = lt;
        } catch (Throwable ignored) {
        }
        if (serie) seasons = Repo.seasons(it);
        else {
            srvs = Repo.servers(it);
            Repo.Srv p = Repo.pick(srvs, lang);
            curSrv = Math.max(0, srvs.indexOf(p));
        }
        if (serie) {
            JSONObject p = Repo.prog(this, Repo.id(it));
            if (p != null) {
                for (int i = 0; i < seasons.size(); i++) if (seasons.get(i).n == p.optInt("s", -1)) curSeason = i;
            }
            int xs = getIntent().getIntExtra("s", 0), xe = getIntent().getIntExtra("e", 0); // 3.05: abrir en un episodio concreto
            if (xs > 0 && xe > 0) for (int i = 0; i < seasons.size(); i++) if (seasons.get(i).n == xs) {
                curSeason = i;
                lastS = xs;
                lastE = xe;
            }
        }
        langBox = new LinearLayout(this);
        langBox.setOrientation(LinearLayout.VERTICAL);
        castBox = new LinearLayout(this);
        castBox.setOrientation(LinearLayout.VERTICAL);
        if (serie) {
            seasonBox = new LinearLayout(this);
            seasonBox.setOrientation(LinearLayout.VERTICAL);
            epsBox = new LinearLayout(this);
            epsBox.setOrientation(LinearLayout.VERTICAL);
            contBox = new LinearLayout(this);
            contBox.setOrientation(LinearLayout.VERTICAL);
        }
        if (tv) buildTv();
        else buildPhone();
        updateButtons();
        buildLang();
        if (serie) {
            buildSeasons();
            buildEps();
        }
        loadCast();
    }

    /* ---------------- piezas comunes ---------------- */

    private ImageView backdrop(float alpha) {
        ImageView bg = new ImageView(this);
        bg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        bg.setAlpha(alpha);
        String img = Repo.fondo(it).isEmpty() ? Repo.poster(it) : Repo.fondo(it);
        int w = getResources().getDisplayMetrics().widthPixels;
        if (!img.isEmpty()) Glide.with(this).load(img).timeout(Ui.ESPERA).error(Glide.with(this).load(img).timeout(Ui.ESPERA)).override(Math.max(w, 800), 720).centerCrop().into(bg);
        return bg;
    }

    private void makeActions() {
        playBtn = Ui.button(this, "Ver ahora", true);
        playBtn.setText(Ui.conPlay(this, "Ver ahora", 0xFFFFFFFF, 20));
        playBtn.setPadding(d(26), d(13), d(26), d(13));
        playBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                playMain();
            }
        });
        likeBtn = Ui.roundButton(this, "♥\uFE0E", Likes.cached(this, Repo.id(it)));
        likeBtn.setContentDescription("Me encanta");
        likeBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Likes.toggle(DetailActivity.this, Repo.id(it), new Likes.Cb() {
                    @Override
                    public void done(boolean liked) {
                        Ui.styleRound(likeBtn, liked);
                        Ui.likePop(likeBtn, liked);
                        if (!Ui.tv(DetailActivity.this)) android.widget.Toast.makeText(DetailActivity.this, liked ? "Te encanta \u2764\ufe0f" : "Quitado de Me encanta", android.widget.Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
        Likes.refresh(this, Repo.id(it), new Likes.Cb() {
            @Override
            public void done(boolean liked) {
                if (likeBtn != null) Ui.styleRound(likeBtn, liked);
            }
        });
        listBtn = Ui.roundButton(this, "", false);
        listBtn.setText(Ui.soloIcono(this, R.drawable.ic_nav_bookmark, tv ? 17 : 22));
        listBtn.setContentDescription("Agregar a Mis cosas");
        listBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Repo.toggleLista(DetailActivity.this, Repo.id(it));
                updateButtons();
            }
        });
    }

    /** Idiomas distintos disponibles del titulo (serie: de todos los episodios; pelicula: de sus servidores), en el orden de Repo.LANGS. */
    private List<String> idiomasTitulo() {
        Set<String> langs = new LinkedHashSet<String>();
        try {
            if (serie) {
                for (Repo.Season s : seasons) for (Repo.Ep e : s.eps) for (Repo.Srv v : e.srv) if (v.lang != null && !v.lang.isEmpty()) langs.add(v.lang);
            } else if (srvs != null) {
                for (Repo.Srv v : srvs) if (v.lang != null && !v.lang.isEmpty()) langs.add(v.lang);
            }
        } catch (Throwable ignored) {
        }
        final List<String> out = new ArrayList<String>(langs);
        java.util.Collections.sort(out, new java.util.Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int x = Repo.LANGS.indexOf(a), y = Repo.LANGS.indexOf(b);
                return (x < 0 ? 99 : x) - (y < 0 ? 99 : y);
            }
        });
        return out;
    }

    /** 2.95: al darle «Ver ahora» en un titulo con mas de un idioma, una ventana flotante pregunta cual (una vez por titulo; luego se cambia con la bandera del reproductor). */
    private void playMain() {
        final List<String> ls = idiomasTitulo();
        String guardado = null;
        try { guardado = Repo.up(this).getString("lg_" + Repo.id(it), null); } catch (Throwable ignored) { }
        if (ls.size() >= 2 && (guardado == null || !ls.contains(guardado))) {
            String[] names = new String[ls.size()];
            int sel = Math.max(0, ls.indexOf(lang));
            for (int i = 0; i < ls.size(); i++) names[i] = Repo.flag(ls.get(i)) + Repo.langLabel(ls.get(i));
            new android.app.AlertDialog.Builder(this)
                    .setTitle("Elige el idioma")
                    .setSingleChoiceItems(names, sel, new android.content.DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(android.content.DialogInterface d, int which) {
                            d.dismiss();
                            lang = ls.get(which);
                            try { Repo.up(DetailActivity.this).edit().putString("lg_" + Repo.id(it), lang).apply(); } catch (Throwable ignored) { }
                            if (!serie && srvs != null) {
                                for (int i = 0; i < srvs.size(); i++) if (lang.equals(srvs.get(i).lang)) { curSrv = i; break; }
                            }
                            buildLang();
                            reproducir();
                        }
                    })
                    .show();
            return;
        }
        if (guardado != null && ls.contains(guardado)) {
            lang = guardado;
            if (!serie && srvs != null) {
                for (int i = 0; i < srvs.size(); i++) if (lang.equals(srvs.get(i).lang)) { curSrv = i; break; }
            }
        }
        reproducir();
    }

    /** 3.04: al elegir un episodio con 2 o más idiomas se pregunta cuál, solo si en esta serie aún no se ha elegido. */
    private void playEp(final Repo.Season s, final Repo.Ep ep) {
        String g = null;
        try { g = Repo.up(this).getString("lg_" + Repo.id(it), null); } catch (Throwable ignored) { }
        final List<String> tit = idiomasTitulo(), ls = new ArrayList<String>();
        for (String l : tit) for (Repo.Srv v : ep.srv) if (l.equals(v.lang)) { ls.add(l); break; }
        boolean elegido = g != null && tit.contains(g);
        if (elegido) lang = g;
        if (elegido || ls.size() < 2) {
            abrirEp(s, ep);
            return;
        }
        String[] names = new String[ls.size()];
        for (int i = 0; i < names.length; i++) names[i] = Repo.flag(ls.get(i)) + Repo.langLabel(ls.get(i));
        new android.app.AlertDialog.Builder(this)
                .setTitle("Elige el idioma")
                .setSingleChoiceItems(names, Math.max(0, ls.indexOf(lang)), new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface d, int which) {
                        d.dismiss();
                        lang = ls.get(which);
                        try { Repo.up(DetailActivity.this).edit().putString("lg_" + Repo.id(it), lang).apply(); } catch (Throwable ignored) { }
                        Repo.setLang(DetailActivity.this, lang);
                        abrirEp(s, ep);
                    }
                })
                .show();
    }

    private void abrirEp(Repo.Season s, Repo.Ep ep) {
        lastS = s.n;
        lastE = ep.n;
        Nav.play(this, it, s.n, ep.n, Repo.pick(ep.srv, lang));
    }

    private void reproducir() {
        if (serie) {
            Repo.setLang(this, lang);
            Nav.quick(this, it);
        } else if (!srvs.isEmpty()) {
            Repo.Srv s = srvs.get(Math.min(curSrv, srvs.size() - 1));
            Repo.setLang(this, s.lang);
            Nav.play(this, it, 0, 0, s);
        } else {
            Nav.quick(this, it);
        }
    }

    private TextView kindLabel() {
        TextView kind = Ui.text(this, serie ? (Repo.enEmision(it) ? "SERIE  ·  EN EMISIÓN" : "SERIE") : "PELÍCULA", 12, Ui.ACC2, true);
        kind.setLetterSpacing(0.12f);
        return kind;
    }

    private TextView genresLine() {
        List<String> gs = Repo.genres(it);
        if (gs.isEmpty()) return null;
        StringBuilder gl = new StringBuilder();
        for (String x : gs) gl.append(gl.length() > 0 ? "   " : "").append(x); // 2.90: en TV sin emojis
        return Ui.text(this, gl.toString(), 14, Ui.ACC2, false);
    }

    /* ---------------- CELULAR (ideas 1 y 2) ---------------- */

    private void buildPhone() {
        int mg = Ui.margin(this);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.addView(backdrop(1f), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(340)));
        View scrim = new View(this);
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x550B0B10, 0x990B0B10, 0xFF0B0B10}));
        root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(340)));

        ScrollView sv = new ScrollView(this);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setPadding(mg, d(170), mg, d(110));
        sv.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        col.addView(kindLabel());
        TextView title = Ui.text(this, Repo.titulo(it), 28, Ui.TX, true);
        title.setPadding(0, d(4), 0, 0);
        col.addView(title);
        TextView meta = Ui.text(this, Repo.meta(it), 14, Ui.MUTE, false);
        meta.setPadding(0, d(8), 0, d(6));
        col.addView(meta);
        TextView g = genresLine();
        if (g != null) {
            g.setPadding(0, 0, 0, d(6));
            col.addView(g);
        }
        col.addView(langBox);

        String syn = Repo.sinopsis(it);
        if (!syn.isEmpty()) {
            final TextView s = Ui.text(this, syn, 15, 0xFFD3D3E0, false);
            s.setLineSpacing(0, 1.25f);
            s.setMaxLines(3);
            s.setEllipsize(TextUtils.TruncateAt.END);
            s.setPadding(0, d(10), 0, 0);
            col.addView(s);
            if (syn.length() > 130) {
                final TextView more = Ui.text(this, "Leer más", 14, Ui.ACC2, true);
                more.setPadding(0, d(6), 0, d(4));
                more.setClickable(true);
                more.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        boolean open = s.getMaxLines() > 3;
                        s.setMaxLines(open ? 3 : 100);
                        more.setText(open ? "Leer más" : "Leer menos");
                    }
                });
                col.addView(more);
            }
        }
        String cr = Repo.str(it, "creditos");
        if (!cr.isEmpty()) {
            TextView c = Ui.text(this, cr, 12, Ui.MUTE, false);
            c.setPadding(0, d(8), 0, 0);
            col.addView(c);
        }
        if (serie) {
            LinearLayout.LayoutParams cp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.topMargin = d(14);
            col.addView(contBox, cp);
            col.addView(seasonBox);
            col.addView(epsBox);
        }
        col.addView(castBox);

        // Barra de acciones fija abajo
        makeActions();
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(d(14), d(26), d(14), d(14));
        bar.setClipChildren(false);
        bar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{0x000B0B10, 0xF20B0B10, 0xFF0B0B10}));
        bar.addView(playBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        addRound(bar, likeBtn);
        addRound(bar, listBtn);
        if (Nav.hasTrailer(it)) {
            TextView tr = Ui.roundButton(this, "", false);
            tr.setText(Ui.soloIcono(this, R.drawable.ic_nav_movie, tv ? 17 : 22));
            tr.setContentDescription("Ver tráiler");
            tr.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Nav.trailer(DetailActivity.this, it);
                }
            });
            addRound(bar, tr);
        }
        TextView sh = Ui.roundButton(this, "", false);
        sh.setText(Ui.soloIcono(this, R.drawable.ic_nav_share, 20));
        sh.setContentDescription("Compartir");
        sh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Nav.share(DetailActivity.this, it);
            }
        });
        addRound(bar, sh);
        if (!Repo.modoNinos) { // 3.05: ver juntos (celular)
            TextView vj = Ui.roundButton(this, "", false);
            vj.setText(Ui.soloIcono(this, R.drawable.ic_nav_group, 22));
            vj.setContentDescription("Ver juntos");
            vj.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    JSONObject pj = serie ? Repo.prog(DetailActivity.this, Repo.id(it)) : null;
                    SalaActivity.abrir(DetailActivity.this, it, pj == null ? 0 : pj.optInt("s", 0), pj == null ? 0 : pj.optInt("e", 0));
                }
            });
            addRound(bar, vj);
        }
        root.addView(bar, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        // Volver (flecha dibujada, gruesa y centrada)
        View back = new ArrowView(this);
        back.setContentDescription("Volver");
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(d(46), d(46));
        bp.setMargins(d(14), d(14), 0, 0);
        root.addView(back, bp);

        setContentView(root);
        for (int i = 0; i < col.getChildCount(); i++) Ui.rise(col.getChildAt(i), i);
        addSaga(col);
        addSimilar(col, true);
    }


    /** Botón "volver": círculo con flecha gruesa dibujada al centro exacto. */
    private static final class ArrowView extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path path = new android.graphics.Path();

        ArrowView(android.content.Context c) {
            super(c);
            float dn = c.getResources().getDisplayMetrics().density;
            p.setColor(0xFFFFFFFF);
            p.setStyle(android.graphics.Paint.Style.STROKE);
            p.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            p.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            p.setStrokeWidth(3.6f * dn);
            setFocusable(true);
            setClickable(true);
            float r = 23 * dn;
            setBackground(Ui.states(Ui.shape(0xFF30303F, Ui.RING, Ui.dp(c, 3), r), Ui.shape(0xB0101018, 0x55FFFFFF, Ui.dp(c, 1), r)));
            Ui.pop(this, 1.07f, 0f);
        }

        @Override
        protected void onDraw(android.graphics.Canvas cv) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, s = getWidth() * 0.19f;
            path.reset();
            path.moveTo(cx + s, cy);
            path.lineTo(cx - s, cy);
            path.moveTo(cx - s + s * 0.95f, cy - s * 0.95f);
            path.lineTo(cx - s, cy);
            path.lineTo(cx - s + s * 0.95f, cy + s * 0.95f);
            cv.drawPath(path, p);
        }
    }

    private void readAll() {
        final android.app.Dialog dg = new android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(Ui.BG2, 0x552EC4B6, d(1), d(18)));
        box.setPadding(d(24), d(20), d(24), d(18));
        box.addView(Ui.text(this, Repo.titulo(it), 20, Ui.TX, true));
        ScrollView sv = new ScrollView(this);
        TextView m = Ui.text(this, Repo.sinopsis(it), 16, 0xFFD3D3E0, false);
        m.setLineSpacing(0, 1.25f);
        m.setPadding(0, d(12), 0, d(12));
        m.setFocusable(true);
        sv.addView(m);
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(240)));
        TextView ok = Ui.button(this, "Cerrar", true);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dg.dismiss();
            }
        });
        box.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        dg.setContentView(box);
        if (dg.getWindow() != null) {
            dg.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            dg.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - d(80), d(620)), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dg.show();
        ok.requestFocus();
    }

    private void addRound(LinearLayout bar, TextView b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d(48), d(48));
        p.leftMargin = d(8);
        bar.addView(b, p);
    }

    /* ---------------- TV (idea 3) ---------------- */

    private void buildTv() {
        int mg = Ui.margin(this);
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        FrameLayout stage = new FrameLayout(this);
        stage.addView(backdrop(0.5f), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        prevTex = new android.view.TextureView(this); // vista previa (teaser) sobre el fondo, tras unos segundos
        prevTex.setAlpha(0f);
        prevTex.setFocusable(false);
        stage.addView(prevTex, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View scrim = new View(this);
        prevScrim = scrim;
        scrim.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xF50B0B10, 0xCC0B0B10, 0xB80B0B10}));
        stage.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        shell.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout split = new LinearLayout(this);
        split.setOrientation(LinearLayout.HORIZONTAL);
        split.setClipChildren(false);
        stage.addView(split, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Izquierda: datos y botones
        ScrollView ls = new ScrollView(this);
        ls.setVerticalScrollBarEnabled(false);
        ls.setClipChildren(false);
        ls.setClipToPadding(false);
        col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false); // 2.88: sin esto el aro de foco de los botones pegados al párrafo se cortaba en el borde del margen
        col.setPadding(mg + d(14), d(36), d(20), d(30));
        ls.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        split.addView(ls, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.48f));

        col.addView(kindLabel());
        TextView title = Ui.text(this, Repo.titulo(it), 34, Ui.TX, true);
        title.setPadding(0, d(4), 0, 0);
        col.addView(title);
        TextView meta = Ui.text(this, Repo.meta(it), 14, Ui.MUTE, false);
        meta.setPadding(0, d(10), 0, d(6));
        col.addView(meta);
        TextView g = genresLine();
        if (g != null) {
            g.setPadding(0, 0, 0, d(8));
            col.addView(g);
        }
        String syn = Repo.sinopsis(it);
        if (!syn.isEmpty()) {
            TextView s = Ui.text(this, syn, 15, 0xFFD3D3E0, false);
            s.setLineSpacing(0, 1.25f);
            s.setMaxLines(4);
            s.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(s);
            if (syn.length() > 200) {
                TextView more = Ui.chip(this, "Leer todo", false);
                more.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        readAll();
                    }
                });
                LinearLayout.LayoutParams mp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                mp.topMargin = d(8);
                mp.leftMargin = 0; // 2.88: pegado al párrafo
                col.addView(more, mp);
            }
        }
        makeActions();
        // Una sola fila: ▶ Ver ahora + íconos pequeños (♥, ＋, 🎞) a su derecha, juntos y alineados.
        // Medidas contenidas para que nada pase la línea donde empieza el panel de Episodios / Reparto.
        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.CENTER_VERTICAL);
        btns.setClipChildren(false);
        btns.setClipToPadding(false);
        btns.setPadding(0, d(18), d(8), d(10));
        playBtn.setPadding(d(22), d(11), d(22), d(11));
        btns.addView(playBtn, Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        List<TextView> icons = new ArrayList<TextView>();
        icons.add(likeBtn);
        icons.add(listBtn);
        if (Nav.hasTrailer(it)) {
            TextView tr = Ui.roundButton(this, "", false);
            tr.setText(Ui.soloIcono(this, R.drawable.ic_nav_movie, tv ? 17 : 22));
            tr.setContentDescription("Ver tráiler");
            tr.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Nav.trailer(DetailActivity.this, it);
                }
            });
            icons.add(tr);
        }
        for (final TextView ib : icons) {
            if (ib == likeBtn) Ui.tip(ib, false, new Ui.Txt() { @Override public String get() { return "Me encanta!"; } });
            else Ui.tip(ib, false, new Ui.Txt() { @Override public String get() { CharSequence cd = ib.getContentDescription(); return cd == null ? "" : cd.toString(); } });
            ib.setTextSize(14);
            ib.setMinWidth(0);
            ib.setMinHeight(0);
            ib.setTag("ico");
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(d(34), d(34));
            ip.leftMargin = d(10);
            btns.addView(ib, ip);
            iconList.add(ib);
        }
        btnsRow = btns;
        col.addView(btns);
        if (serie) { // 2.99: en series, «abajo» desde «Ver ahora» y sus iconos no salta a los episodios: el foco se queda
            View[] fijos = new View[icons.size() + 1];
            fijos[0] = playBtn;
            for (int q = 0; q < icons.size(); q++) fijos[q + 1] = icons.get(q);
            for (View fv : fijos) {
                if (fv.getId() == View.NO_ID) fv.setId(View.generateViewId());
                fv.setNextFocusDownId(fv.getId());
            }
        }
        // 2.72: si «Continuar T·E minuto» es muy largo, los iconos bajan a su propia fila (debajo del botón)
        btnsRow2 = new LinearLayout(this);
        btnsRow2.setOrientation(LinearLayout.HORIZONTAL);
        btnsRow2.setGravity(Gravity.CENTER_VERTICAL);
        btnsRow2.setClipChildren(false);
        btnsRow2.setClipToPadding(false);
        btnsRow2.setPadding(0, 0, d(8), d(10));
        btnsRow2.setVisibility(View.GONE);
        col.addView(btnsRow2);
        langBox.setPadding(0, 0, 0, 0); // 2.88: pegado al párrafo, igual que «Leer todo»
        col.addView(langBox);

        // Derecha: panel con pestañas
        LinearLayout right = new LinearLayout(this);
        panel = right;
        right.setOrientation(LinearLayout.VERTICAL);
        right.setClipChildren(true); // 2.88: la lista de episodios se recorta en su propio borde y ya no se dibuja encima de las pestañas
        right.setPadding(d(4), d(26), mg - d(6), d(10));
        split.addView(right, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.52f));
        if (serie) tabNames.add("Episodios");
        tabNames.add("Reparto");
        if (!Repo.saga(it).isEmpty()) tabNames.add("Saga");
        tabNames.add("Similares");
        HorizontalScrollView ths = new HorizontalScrollView(this);
        ths.setHorizontalScrollBarEnabled(false);
        ths.setClipChildren(false);
        ths.setClipToPadding(false);
        tabsRow = new LinearLayout(this);
        tabsRow.setOrientation(LinearLayout.HORIZONTAL);
        tabsRow.setPadding(d(14), d(8), d(14), d(10));
        ths.addView(tabsRow, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        right.addView(ths);
        ScrollView bs = new ScrollView(this);
        bodyScroll = bs;
        bs.setVerticalScrollBarEnabled(false);
        bs.setClipChildren(true); // 2.72: los episodios ya no se dibujan encima de las pestañas
        bs.setClipToPadding(false);
        tabBody = new LinearLayout(this);
        tabBody.setOrientation(LinearLayout.VERTICAL);
        tabBody.setClipChildren(false);
        tabBody.setPadding(d(16), d(10), d(16), d(28));
        bs.addView(tabBody, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        right.addView(bs, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        simBox = new LinearLayout(this);
        simBox.setOrientation(LinearLayout.VERTICAL);
        addSimilar(simBox, false);
        buildTabs();
        showTab();

        setContentView(Ui.finish(this, serie ? "series" : "peliculas", shell));
        playBtn.requestFocus();
        Ui.rise(ls, 0);
        Ui.rise(right, 1);
    }

    private void buildTabs() {
        tabsRow.removeAllViews();
        tabSel = null;
        for (int i = 0; i < tabNames.size(); i++) {
            final int k = i;
            TextView c = Ui.chip(this, tabNames.get(i), i == curTab);
            if (i == curTab) tabSel = c;
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    curTab = k;
                    buildTabs();
                    showTab();
                    if (tabSel != null) tabSel.requestFocus();
                }
            });
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = d(10);
            tabsRow.addView(c, p);
        }
    }

    private void showTab() {
        tabBody.removeAllViews();
        String n = tabNames.get(Math.min(curTab, tabNames.size() - 1));
        if (n.equals("Episodios")) {
            tabBody.addView(seasonBox);
            tabBody.addView(epsBox);
        } else if (n.equals("Reparto")) {
            tabBody.addView(castBox);
        } else if (n.equals("Saga")) {
            if (sagaBox == null) {
                sagaBox = new LinearLayout(this);
                sagaBox.setOrientation(LinearLayout.VERTICAL);
                addSaga(sagaBox);
            }
            tabBody.addView(sagaBox);
        } else {
            tabBody.addView(simBox);
        }
    }


    /** Dirección y reparto principal (TMDB). Si no hay datos o no hay internet, no se muestra nada. */
    private void loadCast() {
        Repo.credits(this, it, new Repo.CreditsCb() {
            @Override
            public void done(JSONObject r) {
                if (r == null || isFinishing()) return;
                fillCast(r);
            }
        });
    }


    private void fillCast(JSONObject r) {
        org.json.JSONArray dir = r.optJSONArray("dir"), rep = r.optJSONArray("rep");
        if (!tv) {
            // Celular: círculos con foto y nombre debajo
            List<JSONObject> ps = new ArrayList<JSONObject>();
            if (dir != null) for (int i = 0; i < dir.length() && ps.size() < 2; i++) if (dir.optJSONObject(i) != null) ps.add(dir.optJSONObject(i));
            if (rep != null) for (int i = 0; i < rep.length() && ps.size() < 12; i++) if (rep.optJSONObject(i) != null) ps.add(rep.optJSONObject(i));
            if (ps.isEmpty()) return;
            castBox.addView(castHead("REPARTO"));
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            hs.addView(row);
            for (JSONObject p : ps) row.addView(castCircle(p.optString("n"), p.optString("f")));
            castBox.addView(hs);
            return;
        }
        List<View> l = new ArrayList<View>();
        if (dir != null) for (int i = 0; i < dir.length() && l.size() < 2; i++) {
            JSONObject p = dir.optJSONObject(i);
            if (p != null) l.add(castCircle(p.optString("n"), p.optString("f")));
        }
        if (rep != null) for (int i = 0; i < rep.length() && l.size() < 10; i++) {
            JSONObject p = rep.optJSONObject(i);
            if (p != null) l.add(castCircle(p.optString("n"), p.optString("f")));
        }
        if (l.isEmpty()) return;
        castBox.addView(castHead("REPARTO"));
        castBox.addView(castRows(l, 5));
    }

    private View castCircle(String name, String foto) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(d(4), 0, d(4), 0);
        int sz = d(62);
        FrameLayout av = new FrameLayout(this);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(Ui.BG3);
        av.setBackground(oval);
        TextView ini = Ui.text(this, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), 20, Ui.ACC2, true);
        ini.setGravity(Gravity.CENTER);
        av.addView(ini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!foto.isEmpty()) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            av.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            Glide.with(this).load("https://image.tmdb.org/t/p/w185" + foto).timeout(Ui.ESPERA).override(sz * 2, sz * 2).circleCrop().into(iv);
        }
        c.addView(av, new LinearLayout.LayoutParams(sz, sz));
        TextView n = Ui.text(this, name, 11, Ui.MUTE, false);
        n.setGravity(Gravity.CENTER);
        n.setMaxLines(2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        n.setPadding(0, d(5), 0, 0);
        c.addView(n, new LinearLayout.LayoutParams(d(76), ViewGroup.LayoutParams.WRAP_CONTENT));
        return c;
    }

    private TextView castHead(String s) {
        TextView t = Ui.text(this, s, 12, Ui.ACC2, true);
        t.setLetterSpacing(0.12f);
        t.setPadding(0, Ui.dp(this, 18), 0, Ui.dp(this, 8));
        return t;
    }

    private LinearLayout castRows(List<View> cards, int cols) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < cards.size(); i += cols) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < cols; k++) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                lp.setMargins(Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3), Ui.dp(this, 3));
                View v = i + k < cards.size() ? cards.get(i + k) : new View(this);
                row.addView(v, lp);
            }
            box.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        return box;
    }

    private View personCard(String name, String foto, String role, boolean director) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(android.view.Gravity.CENTER_VERTICAL);
        int pd = Ui.dp(this, 8);
        c.setPadding(pd, pd, Ui.dp(this, 12), pd);
        c.setBackground(Ui.shape(director ? 0xFF2A1A1A : Ui.BG2, director ? 0x66FF5A36 : Ui.LINE, 1, Ui.dp(this, 12)));
        int sz = Ui.dp(this, 44);
        FrameLayout av = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable oval = new android.graphics.drawable.GradientDrawable();
        oval.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        oval.setColor(Ui.BG3);
        if (director) oval.setStroke(Ui.dp(this, 2), Ui.ACC2);
        av.setBackground(oval);
        TextView ini = Ui.text(this, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), 16, Ui.ACC2, true);
        ini.setGravity(android.view.Gravity.CENTER);
        av.addView(ini, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        if (!foto.isEmpty()) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            av.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            Glide.with(this).load("https://image.tmdb.org/t/p/w185" + foto).timeout(Ui.ESPERA).override(sz * 2, sz * 2).circleCrop().into(iv);
        }
        c.addView(av, new LinearLayout.LayoutParams(sz, sz));
        LinearLayout tx = new LinearLayout(this);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView n = Ui.text(this, name, 13, Ui.TX, true);
        n.setSingleLine(true);
        n.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tx.addView(n);
        if (!role.isEmpty()) {
            TextView rl = Ui.text(this, role, 11, Ui.MUTE, false);
            rl.setSingleLine(true);
            rl.setEllipsize(android.text.TextUtils.TruncateAt.END);
            tx.addView(rl);
        }
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = Ui.dp(this, 10);
        c.addView(tx, tp);
        return c;
    }

    private static final class Scored {
        JSONObject o;
        double s;
    }

    /** "Más como esta 😉": títulos que comparten géneros con este (con un poco de azar entre los parecidos). */
    private LinearLayout sagaBox;

    /** 3.05: las demás películas de la saga, con su número de orden. */
    private void addSaga(LinearLayout target) {
        List<JSONObject> l = Repo.saga(it);
        if (l.isEmpty()) return;
        List<View> cards = new ArrayList<View>();
        for (final JSONObject o : l) {
            if (cards.size() >= 15) break;
            cards.add(Ui.etiquetaTarjeta(Ui.card(this, o, Ui.cardW(this), -1, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ui.open(DetailActivity.this, o);
                }
            }), Repo.isSerie(o) ? "Serie" : "Parte " + o.optJSONObject("saga").optInt("o", 1)));
        }
        int mg = Ui.margin(this);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.setMargins(-mg, d(12), -mg, 0);
        target.addView(Ui.row(this, "Saga " + it.optJSONObject("saga").optString("n", ""), cards), rp);
    }

    private void addSimilar(LinearLayout target, boolean phone) {
        List<String> mine = Repo.genres(it);
        if (mine.isEmpty()) return;
        List<Scored> sc = new ArrayList<Scored>();
        for (JSONObject o : Repo.list(null)) {
            if (Repo.id(o).equals(Repo.id(it))) continue;
            int shared = 0;
            for (String g : Repo.genres(o)) if (mine.contains(g)) shared++;
            if (shared == 0) continue;
            Scored x = new Scored();
            x.o = o;
            x.s = shared * 10 + (Repo.isSerie(o) == serie ? 4 : 0) + Math.random() * 6;
            sc.add(x);
        }
        java.util.Collections.sort(sc, new java.util.Comparator<Scored>() {
            @Override
            public int compare(Scored a, Scored b) {
                return Double.compare(b.s, a.s);
            }
        });
        List<View> cards = new ArrayList<View>();
        int lim = phone ? 3 : 8;
        for (int i = 0; i < sc.size() && cards.size() < lim; i++) {
            final JSONObject o = sc.get(i).o;
            cards.add(Ui.card(this, o, Ui.cardW(this), -1, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ui.open(DetailActivity.this, o);
                }
            }));
        }
        if (cards.isEmpty()) return;
        int mg = Ui.margin(this);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.setMargins(-mg, d(12), -mg, 0);
        target.addView(Ui.row(this, "Más como esta 😉", cards), rp);
    }

    private Repo.Ep findEp(int s, int e) {
        for (Repo.Season sn : seasons) {
            if (sn.n != s) continue;
            for (Repo.Ep ep : sn.eps) if (ep.n == e) return ep;
        }
        return null;
    }

    /** Segundos (o ms) guardados → 1:02:03 / 12:34. */
    private static String hms(long t) {
        if (t > 100000L * 1000) t = t / 1000; // por si viniera en ms
        long sec = t;
        long h = sec / 3600, m = (sec % 3600) / 60, x = sec % 60;
        return h > 0 ? String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, x) : String.format(java.util.Locale.US, "%d:%02d", m, x);
    }

    private void reflowIcons(boolean abajo) {
        LinearLayout dst = abajo ? btnsRow2 : btnsRow;
        if (iconList.isEmpty() || iconList.get(0).getParent() == dst) return;
        for (TextView ib : iconList) {
            ViewGroup pr = (ViewGroup) ib.getParent();
            if (pr != null) pr.removeView(ib);
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(d(34), d(34));
            ip.leftMargin = d(10);
            dst.addView(ib, ip);
        }
        btnsRow2.setVisibility(abajo ? View.VISIBLE : View.GONE);
    }

    private void updateButtons() {
        JSONObject p = Repo.prog(this, Repo.id(it));
        String label = "Ver ahora";
        // 2.67: solo «Continuar» (el episodio o el minuto a veces se cortaban en pantallas chicas; ya se ven en la tarjeta)
        // 2.69: en TV sí se muestra dónde se quedó (T2·E5 12:34); en celular solo «Continuar»
        if (serie) {
            if (p != null && p.optInt("s", 0) > 0) {
                label = "Continuar";
                if (tv) {
                    label += "  T" + p.optInt("s") + "·E" + p.optInt("e") + (p.optLong("t", 0) > 10 ? "  " + hms(p.optLong("t", 0)) : "");
                }
            }
        } else {
            long t = p == null ? 0 : p.optLong("t", 0);
            if (t > 10) label = tv ? "Continuar  " + hms(t) : "Continuar";
        }
        playBtn.setText(Ui.conPlay(this, label, 0xFFFFFFFF, 20));
        try {
            if (tv && btnsRow != null && btnsRow2 != null) reflowIcons(label.length() >= 24);
        } catch (Throwable ignored) {
        }
        boolean in = Repo.inLista(this, Repo.id(it));
        listBtn.setContentDescription(in ? "Quitar de Mis cosas" : "Agregar a Mis cosas");
        Ui.styleRound(listBtn, in);
        // Tarjeta "CONTINUAR" (celular, series)
        if (serie && !tv && contBox != null) {
            contBox.removeAllViews();
            if (p != null && p.optInt("s", 0) > 0) {
                int cs = p.optInt("s"), ce = p.optInt("e");
                Repo.Ep ep = findEp(cs, ce);
                long t = p.optLong("t", 0), dd = p.optLong("d", 0);
                LinearLayout card = new LinearLayout(this);
                card.setOrientation(LinearLayout.VERTICAL);
                card.setPadding(d(16), d(14), d(16), d(14));
                card.setClickable(true);
                card.setBackground(Ui.shape(0xFF241A1A, 0x66FF5A36, d(1), d(14)));
                card.addView(Ui.text(this, "CONTINUAR  ·  T" + cs + "  ·  E" + ce, 12, Ui.ACC2, true));
                String nm = ep == null || ep.titulo.isEmpty() ? "" : "  ·  " + ep.titulo;
                TextView t1 = Ui.text(this, "Ep. " + ce + nm, 16, Ui.TX, true);
                t1.setPadding(0, d(4), 0, 0);
                card.addView(t1);
                if (t > 5) {
                    TextView t2 = Ui.text(this, "Retomar en " + Repo.clock(t), 13, Ui.MUTE, false);
                    t2.setPadding(0, d(2), 0, d(6));
                    card.addView(t2);
                    if (dd > 0) {
                        ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                        pb.setMax(100);
                        pb.setProgress((int) Math.min(100, t * 100 / dd));
                        pb.setProgressTintList(android.content.res.ColorStateList.valueOf(Ui.ACC2));
                        card.addView(pb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, d(4)));
                    }
                }
                card.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        playMain();
                    }
                });
                contBox.addView(card);
            }
        }
    }

    /** 2.95: «Idiomas disponibles»: solo banderas pequenas (informativas, no se eligen aqui); al enfocar o mantener se ve el nombre. Si los servidores de una pelicula no son idiomas distintos, queda el selector de antes. */
    private void buildLang() {
        langBox.removeAllViews();
        filaIdiomas = null;
        buildLang0();
        botonEscenas();
    }

    private LinearLayout filaIdiomas; // la fila de banderas, si la hay

    /** 3.21: «Escenas eliminadas» (campo `escenas` de la película). Al lado de las banderas si cabe; si no, en su propia línea debajo. */
    private void botonEscenas() {
        if (serie || !Repo.str(it, "escenas").startsWith("http")) return;
        TextView b = Ui.button(this, "Escenas eliminadas", false);
        b.setTextSize(14);
        b.setPadding(d(14), d(8), d(16), d(8));
        android.graphics.drawable.Drawable ic = androidx.appcompat.content.res.AppCompatResources.getDrawable(this, R.drawable.ic_escenas);
        if (ic != null) {
            ic.setBounds(0, 0, d(27), d(18));
            b.setCompoundDrawables(ic, null, null, null);
            b.setCompoundDrawablePadding(d(9));
        }
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Nav.escenas(DetailActivity.this, it);
            }
        });
        LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        langBox.setClipChildren(false);
        langBox.setClipToPadding(false);
        if (filaIdiomas != null) {
            int ancho = getResources().getDisplayMetrics().widthPixels;
            ancho = tv ? (int) ((ancho - d(78)) * 0.48f) - Ui.margin(this) - d(34) : ancho - 2 * Ui.margin(this);
            filaIdiomas.measure(0, 0);
            b.measure(0, 0);
            if (filaIdiomas.getMeasuredWidth() + b.getMeasuredWidth() <= ancho) {
                filaIdiomas.setGravity(Gravity.CENTER_VERTICAL);
                filaIdiomas.addView(b, p);
                return;
            }
        }
        p.leftMargin = tv ? d(4) : d(20);
        p.topMargin = d(filaIdiomas == null ? 12 : 2);
        p.bottomMargin = d(12);
        langBox.addView(b, p);
    }

    private void buildLang0() {
        final List<String> ls = idiomasTitulo();
        boolean soloIdiomas = serie || (srvs != null && ls.size() == srvs.size());
        if (!soloIdiomas) {
            buildVersion();
            return;
        }
        if (ls.isEmpty()) return;
        TextView h = Ui.text(this, "Idiomas disponibles", 13, Ui.MUTE, true);
        h.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        langBox.addView(h);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(tv ? Ui.dp(this, 4) : Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 10));
        row.setClipChildren(false);
        for (final String l : ls) {
            // 2.95: solo se ven (no se eligen); si el idioma es original con subtitulos lleva la marca «SUB»
            boolean conSub = Repo.langLabel(l).contains("Sub.");
            String ft = Repo.flag(l).trim().isEmpty() ? l.toUpperCase() : Repo.flag(l).trim();
            TextView f = Ui.text(this, conSub ? ft + "  SUB" : ("lat".equals(l) ? ft + "  LAT" : ft), 18, Ui.TX, false);
            f.setGravity(Gravity.CENTER);
            f.setPadding(Ui.dp(this, 10), Ui.dp(this, 4), Ui.dp(this, 10), Ui.dp(this, 4));
            f.setBackground(Ui.shape(Ui.BG3, Ui.LINE, Ui.dp(this, 1), Ui.dp(this, 14)));
            f.setContentDescription(Repo.langLabel(l));
            f.setFocusable(false);
            f.setClickable(false);
            if (!tv) {
                f.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        Toast.makeText(DetailActivity.this, Repo.langLabel(l), Toast.LENGTH_SHORT).show();
                        return true;
                    }
                });
            }
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = Ui.dp(this, 8);
            row.addView(f, p);
        }
        filaIdiomas = row;
        langBox.addView(row);
    }

    /** Selector de versión (peliculas con varios servidores del mismo idioma). */
    private void buildVersion() {
        List<String> labels = new ArrayList<String>();
        if (srvs.isEmpty()) return;
        curSrv = Math.min(curSrv, srvs.size() - 1);
        for (int i = 0; i < srvs.size(); i++) {
            Repo.Srv s = srvs.get(i);
            labels.add(s.label(i) + (s.direct ? "" : "  (web)"));
        }
        addChips("Versión", labels, curSrv, new Chooser() {
            @Override
            public void choose(int i) {
                curSrv = i;
                lang = srvs.get(i).lang;
                Repo.setLang(DetailActivity.this, lang);
                buildLang();
                if (selView != null) selView.requestFocus();
            }
        });
    }

    private interface Chooser {
        void choose(int i);
    }

    private void addChips(String label, List<String> labels, int selected, final Chooser ch) {
        TextView h = Ui.text(this, label, 13, Ui.MUTE, true);
        h.setPadding(0, Ui.dp(this, 12), 0, Ui.dp(this, 4));
        langBox.addView(h);
        langBox.setClipChildren(false);
        langBox.setClipToPadding(false);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setClipChildren(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setClipChildren(false);
        row.setClipToPadding(false);
        // 2.61: más margen alrededor de las pastillas para que el aro de foco y el efecto de crecer no se recorten
        row.setPadding(tv ? 0 : Ui.dp(this, 20), Ui.dp(this, 14), Ui.dp(this, 20), Ui.dp(this, 16)); // 2.88: en TV pegado al párrafo
        hs.addView(row);
        for (int i = 0; i < labels.size(); i++) {
            final int k = i;
            TextView c = Ui.chip(this, labels.get(i), i == selected);
            if (i == selected) selView = c;
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ch.choose(k);
                }
            });
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = Ui.dp(this, 8);
            row.addView(c, p);
        }
        langBox.addView(hs);
    }
    private void buildSeasons() {
        seasonBox.removeAllViews();
        if (seasons.size() < 2) return;
        final TextView h = Ui.text(this, "Temporadas", 13, Ui.MUTE, true);
        h.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 4));
        seasonBox.addView(h);
        final HorizontalScrollView hs = new Ui.Linea(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setClipChildren(false);
        final LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 10));
        hs.addView(row);
        for (int i = 0; i < seasons.size(); i++) {
            final int k = i;
            TextView c = Ui.chip(this, "Temporada " + seasons.get(i).n, i == curSeason);
            if (i == curSeason) { selView = c; seasonSel = c; }
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    curSeason = k;
                    buildSeasons();
                    buildEps();
                    if (selView != null) selView.requestFocus();
                }
            });
            LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            p.rightMargin = Ui.dp(this, 8);
            row.addView(c, p);
        }
        // 2.88: si no caben todas las temporadas, se muestra el total y un degradado con flecha en el borde donde hay más
        FrameLayout wrap = new FrameLayout(this);
        wrap.setClipChildren(false);
        wrap.addView(hs, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        final View fadeL = seasonFade(false), fadeR = seasonFade(true);
        wrap.addView(fadeL, new FrameLayout.LayoutParams(Ui.dp(this, 32), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.START));
        wrap.addView(fadeR, new FrameLayout.LayoutParams(Ui.dp(this, 32), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
        seasonBox.addView(wrap);
        final String total = seasons.size() + " en total";
        final Runnable upd = new Runnable() {
            @Override
            public void run() {
                boolean mr = hs.canScrollHorizontally(1), ml = hs.canScrollHorizontally(-1);
                fadeR.setVisibility(mr ? View.VISIBLE : View.GONE);
                fadeL.setVisibility(ml ? View.VISIBLE : View.GONE);
                h.setText((mr || ml) ? "Temporadas  ·  " + total : "Temporadas");
            }
        };
        hs.getViewTreeObserver().addOnScrollChangedListener(new android.view.ViewTreeObserver.OnScrollChangedListener() {
            @Override
            public void onScrollChanged() {
                upd.run();
            }
        });
        hs.getViewTreeObserver().addOnGlobalLayoutListener(new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
            private boolean corto = false;

            @Override
            public void onGlobalLayout() {
                // 3.14: con pocas temporadas que no caben por poco, «Temp. 3» en vez de «Temporada 3»: entran todas y no hace falta la flecha
                if (!corto && hs.getWidth() > 0 && row.getWidth() > hs.getWidth() && row.getChildCount() <= 6) {
                    corto = true;
                    for (int i = 0; i < row.getChildCount(); i++) ((TextView) row.getChildAt(i)).setText("Temp. " + seasons.get(i).n);
                }
                upd.run();
            }
        });
        hs.post(upd);
    }

    /** 2.89: flecha pequeña (dibujada, centrada) en el borde de la fila de temporadas donde hay más; sin degradado (no recibe foco). */
    private View seasonFade(final boolean derecha) {
        FrameLayout f = new FrameLayout(this);
        final float dd = getResources().getDisplayMetrics().density;
        View ar = new View(this) {
            @Override
            protected void onDraw(android.graphics.Canvas c) {
                float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f;
                android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                pt.setColor(0xCC0B0B10);
                c.drawCircle(cx, cy, Math.min(w, h) / 2f, pt);
                pt.setColor(Ui.ACC2);
                pt.setStyle(android.graphics.Paint.Style.STROKE);
                pt.setStrokeWidth(3f * dd);
                pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                pt.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                float k = 4f * dd, sy = 6f * dd, dir = derecha ? 1f : -1f;
                android.graphics.Path pa = new android.graphics.Path();
                pa.moveTo(cx - dir * k * 0.6f, cy - sy);
                pa.lineTo(cx + dir * k * 0.6f, cy);
                pa.lineTo(cx - dir * k * 0.6f, cy + sy);
                c.drawPath(pa, pt);
            }
        };
        FrameLayout.LayoutParams ap = new FrameLayout.LayoutParams(Ui.dp(this, 28), Ui.dp(this, 28), (derecha ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL);
        f.addView(ar, ap);
        f.setFocusable(false);
        f.setVisibility(View.GONE);
        return f;
    }
    private void buildEps() {
        epsBox.removeAllViews();
        focusEp = null;
        if (seasons.isEmpty()) return;
        final Repo.Season s = seasons.get(curSeason);
        if (!stillsAsked.contains(s.n)) {
            stillsAsked.add(s.n);
            final int sn = s.n;
            Repo.stills(this, it, sn, new Repo.CreditsCb() {
                @Override
                public void done(JSONObject r) {
                    if (isFinishing()) return;
                    stillsYa.add(sn);
                    if (r != null) stills.put(sn, r);
                    else if (epsBox.hasFocus()) return; // sin datos nuevos no se rehace la lista con el cursor adentro
                    if (seasons.get(curSeason).n == sn) buildEps();
                }
            });
        }
        JSONObject p = Repo.prog(this, Repo.id(it));
        // 2.71: al abrir, la lista se ubica en el episodio donde ibas
        if (lastS < 0 && p != null && p.optInt("s", -1) == s.n) {
            lastS = p.optInt("s", -1);
            lastE = p.optInt("e", -1);
        }
        TextView h = Ui.text(this, tv && s.eps.size() >= 30 ? "Episodios  ·  Mantén ↑ para ir a Temporadas" : "Episodios", 13, Ui.MUTE, true); // 2.89: atajo en series largas
        h.setPadding(0, d(10), 0, d(4));
        epsBox.addView(h);
        Repo.Ep px = Repo.proximo(it); // 3.05: serie en emisión
        if (px != null) {
            TextView pv = Ui.text(this, "Próximo episodio: T" + px.t + " · E" + px.n + (px.estreno.isEmpty() ? "" : "  ·  " + Repo.estrenoTxt(px.estreno)), 14, Ui.ACC2, true);
            pv.setPadding(0, 0, 0, d(8));
            epsBox.addView(pv);
            if (!Repo.modoNinos) {
                LinearLayout.LayoutParams ap = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ap.bottomMargin = d(10);
                epsBox.addView(Pedidos.boton(this, "ep:" + Repo.id(it), new Pedidos.Hacer() {
                    @Override
                    public void seguir() {
                        Pedidos.seguirSerie(DetailActivity.this, it);
                    }
                }), ap);
            }
        }
        // Series con cientos de episodios: se arman por tandas para que la ficha abra al instante
        epMap = null;
        try {
            JSONObject all = new JSONObject(Repo.up(this).getString("eprog", "{}"));
            JSONObject o = all.optJSONObject(Repo.id(it));
            epMap = o == null ? null : o.optJSONObject("eps");
        } catch (Exception ignored) {
        }
        epsGen++;
        // 2.72: series largas (Rebelde, 440 eps): se arman pocas filas y el resto bajo demanda (antes todas hasta el episodio actual, y la ficha iba lenta)
        int target = 0;
        if (s.n == lastS) for (int i = 0; i < s.eps.size(); i++) if (s.eps.get(i).n == lastE) target = i;
        // 2.90 (TV): rango de episodios (se abre el rango donde ibas; si la persona eligió otro, se respeta mientras no cambie el episodio)
        epFrom = 0;
        epEnd = s.eps.size();
        rangoSel = null;
        if (tv && s.eps.size() > RANGO_UMBRAL) {
            final int nr = (s.eps.size() + RANGO - 1) / RANGO;
            int ri = s.n == lastS ? target / RANGO : 0;
            if (rangoElegido >= 0 && rangoSeason == s.n && rangoLastE == lastE && rangoElegido < nr) ri = rangoElegido;
            epFrom = ri * RANGO;
            epEnd = Math.min(s.eps.size(), epFrom + RANGO);
            HorizontalScrollView rs = new Ui.Linea(this);
            rs.setHorizontalScrollBarEnabled(false);
            rs.setClipToPadding(false);
            rs.setClipChildren(false);
            LinearLayout rr = new LinearLayout(this);
            rr.setOrientation(LinearLayout.HORIZONTAL);
            rr.setClipChildren(false);
            rr.setPadding(d(14), d(6), d(14), d(10));
            for (int k = 0; k < nr; k++) {
                final int kk = k;
                int a0 = k * RANGO, b0 = Math.min(s.eps.size(), a0 + RANGO);
                TextView c = Ui.chip(this, s.eps.get(a0).n + " – " + s.eps.get(b0 - 1).n, k == ri);
                if (k == ri) rangoSel = c;
                c.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        rangoElegido = kk;
                        rangoSeason = s.n;
                        rangoLastE = lastE;
                        buildEps();
                        if (rangoSel != null) rangoSel.requestFocus();
                    }
                });
                LinearLayout.LayoutParams cp = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.rightMargin = d(8);
                rr.addView(c, cp);
            }
            rs.addView(rr);
            epsBox.addView(rs);
        }
        epLimit = Math.max(epFrom + 40, target + 20);
        epNext = epFrom;
        addEpBatch(s, p, epFrom, 12, epsGen);
    }

    private boolean addingEps = false;

    private void addEpBatch(final Repo.Season s, final JSONObject p, int from, int count, final int gen) {
        if (gen != epsGen || isFinishing()) return;
        if (addingEps) return; // 2.82: sin re-entradas (el foco del episodio actual disparaba otra tanda dentro de la tanda y se desbordaba la pila)
        int to = Math.min(epEnd, from + count);
        addingEps = true;
        try {
            for (int i = from; i < to; i++) {
                addEpRow(s, s.eps.get(i), p, i);
                epNext = Math.max(epNext, i + 1);
            }
        } finally {
            addingEps = false;
        }
        epNext = Math.max(epNext, to);
        if (epNext >= s.eps.size() && esperaGen != gen) { // 3.03: al final de la temporada, los episodios anunciados
            esperaGen = gen;
            for (Repo.Ep e : s.espera) addEsperaRow(e);
        }
        if (to < epEnd && to < epLimit) {
            final int next = to;
            epsBox.postDelayed(new Runnable() {
                @Override
                public void run() {
                    addEpBatch(s, p, next, 20, gen);
                }
            }, 60);
        }
    }

    private int esperaGen = -1;

    /** 3.03: episodio anunciado en el panel que aún no tiene video: se ve, pero no se reproduce. */
    private void addEsperaRow(Repo.Ep ep) {
        final String nm = ep.titulo.isEmpty() ? "Próximamente" : ep.titulo;
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setFocusable(true);
        r.setClickable(true);
        r.setTag("ep");
        r.setPadding(d(10), d(10), d(14), d(10));
        float rad = d(12);
        r.setBackground(Ui.states(Ui.shape(0xFF30303F, Ui.RING, d(3), rad), Ui.shape(Ui.BG2, Ui.LINE, d(1), rad)));
        TextView n = Ui.text(this, String.valueOf(ep.n), 20, Ui.MUTE, true);
        n.setGravity(Gravity.CENTER);
        n.setBackground(Ui.shape(Ui.BG3, 0, 0, d(8)));
        r.addView(n, new LinearLayout.LayoutParams(d(tv ? 112 : 92), d(tv ? 64 : 52)));
        final String cuando = Repo.estrenoTxt(ep.estreno);
        TextView tt = Ui.text(this, nm + (cuando.isEmpty() ? "" : "\n" + cuando), 15, Ui.MUTE, true);
        tt.setMaxLines(3);
        tt.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tp.leftMargin = d(12);
        r.addView(tt, tp);
        r.addView(Ui.conIcono(Ui.text(this, "", 15, Ui.MUTE, false), R.drawable.ic_nav_calendar, Ui.MUTE, 18));
        r.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                android.widget.Toast.makeText(DetailActivity.this, cuando.isEmpty() ? "Este episodio todavía no está disponible." : cuando, android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rp.bottomMargin = d(8);
        epsBox.addView(r, rp);
    }

    /** Foto del episodio (dirección o archivo) con su número en la esquina. */
    private void ponerFoto(FrameLayout tile, Object src, int num) {
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        tile.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        Glide.with(this).load(src).timeout(Ui.ESPERA).override(d(tv ? 200 : 160), d(tv ? 116 : 96))
                .transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(), new com.bumptech.glide.load.resource.bitmap.RoundedCorners(d(8)))
                .error(Glide.with(this).load(src).timeout(Ui.ESPERA).override(d(tv ? 200 : 160), d(tv ? 116 : 96))
                        .transform(new com.bumptech.glide.load.resource.bitmap.CenterCrop(), new com.bumptech.glide.load.resource.bitmap.RoundedCorners(d(8)))).into(iv);
        TextView nb = Ui.text(this, String.valueOf(num), 12, 0xFFFFFFFF, true);
        nb.setPadding(d(6), d(1), d(6), d(1));
        nb.setBackground(Ui.shape(0xB0000000, 0, 0, d(6)));
        FrameLayout.LayoutParams nbp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        nbp.setMargins(d(4), 0, 0, d(4));
        tile.addView(nb, nbp);
    }

    private void addEpRow(final Repo.Season s, final Repo.Ep ep, final JSONObject p, final int idx) {
            LinearLayout r = new LinearLayout(this);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setFocusable(true);
            r.setClickable(true);
            r.setTag("ep"); // 2.88: «derecha» sobre un episodio no salta a las temporadas
            r.setPadding(d(10), d(10), d(14), d(10));
            float rad = d(12);
            r.setBackground(Ui.states(Ui.shape(0xFF30303F, Ui.RING, d(3), rad), Ui.shape(Ui.BG2, Ui.LINE, d(1), rad)));
            Ui.pop(r, 1.015f, d(4));
            // Miniatura: casilla con el número del episodio
            FrameLayout tile = new FrameLayout(this);
            tile.setBackground(Ui.shape(Ui.BG3, 0, 0, d(8)));
            JSONObject sj = stills.get(s.n);
            JSONObject se = sj == null ? null : sj.optJSONObject(String.valueOf(ep.n));
            String sp = se == null ? "" : se.optString("s", "");
            String full = ep.img.startsWith("http") ? ep.img : (sp.isEmpty() ? "" : "https://image.tmdb.org/t/p/w300" + sp);
            int runMin = se == null ? 0 : se.optInt("r", 0);
            final String cb = full.isEmpty() && stillsYa.contains(s.n) ? Cuadro.base(ep.srv) : null; // 3.13: TMDB no tiene foto: se usa un cuadro del propio video
            java.io.File cf = cb == null ? null : Cuadro.guardado(this, cb);
            if (!full.isEmpty() || cf != null) {
                ponerFoto(tile, cf != null ? cf : full, ep.n);
            } else {
                TextView n = Ui.text(this, String.valueOf(ep.n), 22, Ui.ACC2, true);
                n.setGravity(Gravity.CENTER);
                tile.addView(n, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                if (cb != null) {
                    final FrameLayout tl = tile;
                    final int g0 = epsGen;
                    Cuadro.pedir(this, cb, new Cuadro.Listo() {
                        @Override
                        public void ok(java.io.File f) {
                            if (isFinishing() || isDestroyed() || g0 != epsGen) return;
                            tl.removeAllViews();
                            ponerFoto(tl, f, ep.n);
                        }
                    });
                }
            }
            r.addView(tile, new LinearLayout.LayoutParams(d(tv ? 112 : 92), d(tv ? 64 : 52)));
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            // 2.69: si el catálogo no trae el nombre / sinopsis del episodio, se usan los de TMDB
            String tn = se == null ? "" : se.optString("n", "").trim();
            String nm = !ep.titulo.isEmpty() ? ep.titulo : (!tn.isEmpty() ? tn : "Episodio " + ep.n);
            String sinEp = !ep.sinopsis.isEmpty() ? ep.sinopsis : (se == null ? "" : se.optString("o", "").trim());
            TextView tt = Ui.text(this, nm, 15, Ui.TX, true);
            tt.setSingleLine(true);
            tt.setEllipsize(TextUtils.TruncateAt.END);
            t.addView(tt);
            if (tv && !sinEp.isEmpty()) {
                TextView sy = Ui.text(this, sinEp, 12, Ui.MUTE, false);
                sy.setMaxLines(2);
                sy.setEllipsize(TextUtils.TruncateAt.END);
                t.addView(sy);
            }
            // Por dónde quedaste en ESTE episodio
            org.json.JSONArray ea = epMap == null ? null : epMap.optJSONArray(s.n + "x" + ep.n);
            long[] ep0 = ea != null && ea.length() >= 2 ? new long[]{ea.optLong(0), ea.optLong(1)} : null;
            boolean cur = p != null && p.optInt("s", -1) == s.n && p.optInt("e", -1) == ep.n;
            long tv0 = 0, dv0 = 0;
            if (ep0 != null && ep0[1] > 0) {
                tv0 = ep0[0];
                dv0 = ep0[1];
            } else if (cur && p.optLong("d", 0) > 0) {
                tv0 = p.optLong("t", 0);
                dv0 = p.optLong("d", 0);
            }
            if (dv0 <= 0 && runMin > 0) {
                TextView rm = Ui.text(this, runMin + " min", 12, Ui.MUTE, false);
                rm.setPadding(0, d(3), 0, 0);
                t.addView(rm);
            }
            String dur = dv0 > 0 ? Repo.clock(dv0) + "  ·  " : (runMin > 0 ? runMin + " min  ·  " : "");
            if (dv0 > 0 && tv0 > 5) {
                int pct0 = (int) Math.min(100, tv0 * 100 / dv0);
                boolean visto = pct0 >= 95;
                String txt = visto ? "✓  visto" : (tv ? "Retomar en " + Repo.clock(tv0) : "a medias  ·  " + Repo.clock(tv0));
                TextView rs = Ui.text(this, dur + txt, 12, visto ? 0xFF49D17D : Ui.ACC2, true);
                rs.setPadding(0, d(3), 0, d(3));
                t.addView(rs);
                ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
                pb.setMax(100);
                pb.setProgress(pct0);
                pb.setProgressTintList(android.content.res.ColorStateList.valueOf(visto ? 0xFF49D17D : Ui.ACC2));
                t.addView(pb, new LinearLayout.LayoutParams(d(tv ? 180 : 120), d(4)));
            } else if (dv0 > 0) {
                TextView rs = Ui.text(this, Repo.clock(dv0), 12, Ui.MUTE, false);
                rs.setPadding(0, d(3), 0, 0);
                t.addView(rs);
            }
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tp.leftMargin = d(12);
            r.addView(t, tp);
            TextView pl = Ui.text(this, "", 16, Ui.MUTE, false);
            pl.setText(Ui.conPlay(this, "", Ui.MUTE, 22));
            r.addView(pl);
            r.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    playEp(s, ep);
                }
            });
            final int gen0 = epsGen;
            final View.OnFocusChangeListener prevFl = r.getOnFocusChangeListener();
            r.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean has) {
                    if (prevFl != null) prevFl.onFocusChange(v, has);
                    // 2.88: en el primer episodio la lista vuelve al inicio (se ven de nuevo «Temporadas» y el encabezado)
                    if (has && idx == epFrom && bodyScroll != null) bodyScroll.smoothScrollTo(0, 0);
                    // al acercarse al final de lo armado se agregan 30 más
                    if (has && !addingEps && idx >= epNext - 6 && epNext < epEnd) {
                        epLimit = epNext + 30;
                        addEpBatch(s, p, epNext, 30, gen0);
                    }
                }
            });
            LinearLayout.LayoutParams rp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = d(8);
            epsBox.addView(r, rp);
            if (s.n == lastS && ep.n == lastE) {
                focusEp = r;
                if (focusWanted) r.requestFocus();
                final View rr = r;
                r.post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (bodyScroll == null || !rr.isAttachedToWindow()) return;
                            android.graphics.Rect rc = new android.graphics.Rect(0, 0, rr.getWidth(), rr.getHeight());
                            bodyScroll.offsetDescendantRectToMyCoords(rr, rc);
                            bodyScroll.scrollTo(0, Math.max(0, rc.top - d(60)));
                        } catch (Throwable ignored) {
                        }
                    }
                });
            }
    }

    /* ---------------- vista previa (teaser) en la ficha de TV ---------------- */

    private android.view.TextureView prevTex;
    private View prevScrim;
    private androidx.media3.exoplayer.ExoPlayer prevPl;
    private boolean prevReintento = false;
    private boolean enPantalla = false; // entre onResume y onPause
    private final Runnable prevRun = new Runnable() {
        @Override
        public void run() {
            startPrev();
        }
    };

    private String prevUrl(boolean ignorarMalo) {
        String u = Repo.str(it, "teaser");
        if (u != null && u.startsWith("http")) return u;
        String sv = Repo.sp(this).getString("teaser_ids", "");
        String ids = "," + sv + ",";
        if (!ignorarMalo && Teaser.malo(this, Repo.id(it))) return null; // iba a tirones en este equipo (2.90: al volver del reproductor se reintenta)
        if (!sv.isEmpty() && !ids.contains("," + Repo.id(it) + ",")) return null; // solo títulos con teaser en R2 (si aún no hay lista, se intenta igual)
        return "https://media.pelipe.online/teasers/" + Repo.id(it) + ".mp4?d=" + (System.currentTimeMillis() / 86400000L);
    }

    private void stopPrev() {
        Repo.MAIN.removeCallbacks(prevRun);
        if (prevPl != null) {
            try {
                prevPl.release();
            } catch (Exception ignored) {
            }
            prevPl = null;
        }
        if (prevTex != null) {
            prevTex.animate().cancel();
            prevTex.setAlpha(0f);
        }
        if (prevScrim != null) {
            prevScrim.animate().cancel();
            prevScrim.setAlpha(1f);
        }
    }

    private void startPrev() {
        if (prevTex == null || prevPl != null || it == null || isFinishing()) return;
        String u = prevUrl(volvi);
        if (u == null) {
            if (!Teaser.malo(this, Repo.id(it))) Teaser.comprobar(this, Repo.id(it), new Runnable() { // 3.13: recién subido y aún fuera de la lista
                @Override
                public void run() {
                    if (enPantalla && prevPl == null && !isFinishing()) startPrev();
                }
            });
            return;
        }
        try {
            android.net.ConnectivityManager cm = (android.net.ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null && cm.isActiveNetworkMetered()) return;
        } catch (Exception ignored) {
        }
        androidx.media3.exoplayer.ExoPlayer p = Teaser.build(this);
        p.setVolume(0f);
        p.setRepeatMode(androidx.media3.common.Player.REPEAT_MODE_OFF);
        Teaser.vigilar(this, p, Repo.id(it), Repo.titulo(it), !volvi, new Runnable() {
            @Override
            public void run() {
                stopPrev();
            }
        });
        p.setVideoTextureView(prevTex);
        p.addListener(new androidx.media3.common.Player.Listener() {
            @Override
            public void onVideoSizeChanged(androidx.media3.common.VideoSize vs) {
                if (prevTex == null || vs.width <= 0 || vs.height <= 0) return;
                float w = prevTex.getWidth(), h = prevTex.getHeight();
                if (w <= 0 || h <= 0) return;
                float a = (float) vs.width / vs.height, b = w / h;
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.setScale(a > b ? a / b : 1f, a > b ? 1f : b / a, w / 2f, h / 2f);
                prevTex.setTransform(m);
            }

            @Override
            public void onRenderedFirstFrame() {
                if (prevTex != null) prevTex.animate().alpha(1f).setDuration(500).start();
                if (prevScrim != null) prevScrim.animate().alpha(0.4f).setDuration(500).start(); // aclara el velo para que el video se vea
            }

            @Override
            public void onPlaybackStateChanged(int st) {
                if (st == androidx.media3.common.Player.STATE_ENDED && prevTex != null) {
                    if (prevScrim != null) prevScrim.animate().alpha(1f).setDuration(450).start();
                    prevTex.animate().alpha(0f).setDuration(450).withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            stopPrev();
                        }
                    }).start();
                }
            }

            @Override
            public void onPlayerError(androidx.media3.common.PlaybackException e) {
                ErrLog.report(DetailActivity.this, "preview", Repo.titulo(it), "", 0, e.getErrorCodeName());
                final boolean reintentar = !prevReintento; // 2.97: un solo reintento si el teaser se corta por un error de red/decodificador
                prevReintento = true;
                Repo.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        stopPrev();
                        if (reintentar && !isFinishing() && !isDestroyed()) Repo.MAIN.postDelayed(prevRun, 1500);
                    }
                });
            }
        });
        p.setMediaItem(androidx.media3.common.MediaItem.fromUri(u));
        p.prepare();
        p.play();
        prevPl = p;
    }

    @Override
    protected void onDestroy() {
        stopPrev();
        super.onDestroy();
    }

    @Override
    protected void onPause() {
        super.onPause();
        enPantalla = false;
        Cuadro.cancelar(); // que no compita con el video
        stopPrev();
        volvi = true;
        Trailer.dismiss();
    }

    /** 2.89: lleva el foco a la temporada elegida (o a la primera pestaña) y sube la ficha para que se vea. */
    private boolean volverATemporadas() {
        View tgt = seasonSel != null && seasonSel.isAttachedToWindow() ? seasonSel : (tabSel != null && tabSel.isAttachedToWindow() ? tabSel : null);
        if (tgt == null) return false;
        tgt.requestFocus();
        try {
            android.graphics.Rect rc = new android.graphics.Rect(0, 0, tgt.getWidth(), tgt.getHeight());
            bodyScroll.offsetDescendantRectToMyCoords(tgt, rc);
            bodyScroll.smoothScrollTo(0, Math.max(0, rc.top - d(90)));
        } catch (Throwable ignored) {
        }
        return true;
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        // 2.88: «derecha» estando sobre un episodio no hace nada (antes saltaba a la fila de temporadas)
        if (tv && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
            View fe = getCurrentFocus();
            if (fe != null && "ep".equals(fe.getTag())) return true;
        }
        // 2.90: en series largas, mantener «arriba» sobre un episodio lejano sube de una vez a la fila de Temporadas («Atrás» vuelve a salir de la ficha)
        if (tv && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_UP) {
            if (e.getAction() == android.view.KeyEvent.ACTION_UP) upSalto = false;
            else if (e.getAction() == android.view.KeyEvent.ACTION_DOWN) {
                if (upSalto) return true; // mientras se sigue sosteniendo, no seguir subiendo desde Temporadas
                View fu = getCurrentFocus();
                if (e.getRepeatCount() >= 5 && fu != null && "ep".equals(fu.getTag()) && bodyScroll != null && bodyScroll.getScrollY() > d(250) && volverATemporadas()) {
                    upSalto = true;
                    return true;
                }
            }
        }
        // 3.06: «derecha» desde la columna izquierda entra a Episodios por donde ibas. 3.07: sin episodio marcado, a la pestaña «Episodios» de arriba (no a Temporadas)
        if (tv && serie && e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && col != null && epsBox != null && epsBox.isShown()) {
            View fd = getCurrentFocus();
            if (fd != null && dentroDe(fd, col)) {
                View nd = fd.focusSearch(View.FOCUS_RIGHT);
                boolean marca = focusEp != null && focusEp.isAttachedToWindow();
                if (nd != null && !dentroDe(nd, col) && (!marca || "ep".equals(nd.getTag()))) {
                    View dest = marca ? focusEp : tabSel != null && tabSel.isAttachedToWindow() ? tabSel : null;
                    if (dest != null) {
                        dest.requestFocus();
                        return true;
                    }
                }
            }
        }
        // 3.10 (TV): lo mismo en películas y con Reparto o Similares abierto: «derecha» entra por la pestaña abierta. «Arriba» en lo más alto de la columna izquierda se queda ahí
        if (tv && col != null && e.getAction() == android.view.KeyEvent.ACTION_DOWN && (e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT || e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_UP)) {
            View fc = getCurrentFocus();
            if (fc != null && dentroDe(fc, col)) {
                boolean der = e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
                View nc = fc.focusSearch(der ? View.FOCUS_RIGHT : View.FOCUS_UP);
                if (nc == null || nc == fc || !dentroDe(nc, col)) {
                    if (!der) {
                        if (col.getParent() instanceof ScrollView) ((ScrollView) col.getParent()).smoothScrollTo(0, 0);
                        return true;
                    }
                    if (tabSel != null && tabSel.isShown() && !(epsBox != null && epsBox.isShown() && focusEp != null && focusEp.isAttachedToWindow())) {
                        tabSel.requestFocus();
                        return true;
                    }
                }
            }
        }
        if (enPanel(e)) return true;
        if (Ui.noSaltarAlMenu(this, e)) return true; // 2.69: abajo/arriba no abren el menú lateral por error
        // 2.72: «abajo» desde corazón / Mis cosas / tráiler va a Idioma (antes saltaba a los episodios)
        if (tv && e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN) {
            View f = getCurrentFocus();
            if (f != null && "ico".equals(f.getTag()) && langBox != null) {
                View tgt = null;
                for (android.view.ViewParent pp = selView == null ? null : selView.getParent(); pp != null; pp = pp.getParent()) if (pp == langBox) tgt = selView;
                if (tgt == null) {
                    java.util.ArrayList<View> fl = new java.util.ArrayList<View>();
                    langBox.addFocusables(fl, View.FOCUS_DOWN);
                    if (!fl.isEmpty()) tgt = fl.get(0);
                }
                if (tgt != null) {
                    tgt.requestFocus();
                    return true;
                }
            }
        }
        // 2.85: «abajo» estando en Idioma se queda ahí (antes saltaba a los episodios); a Episodios se pasa con «derecha»
        if (tv && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN && langBox != null) {
            View f2 = getCurrentFocus();
            for (android.view.ViewParent pp = f2 == null ? null : f2.getParent(); pp != null; pp = pp.getParent()) {
                if (pp == langBox) return true;
            }
        }
        // 2.98: «abajo» desde «Ver ahora» o sus iconos ya no salta a los episodios (columna derecha): si debajo no hay nada mas en la columna izquierda, el foco se queda
        if (tv && e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN && col != null) {
            View f3 = getCurrentFocus();
            if (serie && f3 != null && (f3 == playBtn || "ico".equals(f3.getTag()))) return true; // 2.99
            if (f3 != null && dentroDe(f3, col)) {
                View nx = f3.focusSearch(View.FOCUS_DOWN);
                if (nx == null || !dentroDe(nx, col)) return true;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    /**
     * 3.08 (TV): flechas dentro de la columna derecha. Antes «izquierda» desde las pestañas abría el menú lateral y «arriba»/«abajo» podían irse a la otra columna.
     *  - izquierda, sin nada más a la izquierda: pasa al icono que queda al lado (3.10; en la 3.08 iba a «Ver ahora»);
     *  - derecha, sin nada más en la misma línea: nada (3.13);
     *  - arriba desde el contenido: a la temporada o rango elegido y luego a la pestaña abierta (no a la primera);
     *  - arriba desde las pestañas: nada (3.10);
     *  - abajo sin nada enfocable (Reparto): desplaza el texto, y arriba lo devuelve.
     */
    private boolean enPanel(android.view.KeyEvent e) {
        if (!tv || panel == null || tabsRow == null || bodyScroll == null || e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
        int c = e.getKeyCode();
        boolean izq = c == android.view.KeyEvent.KEYCODE_DPAD_LEFT, arr = c == android.view.KeyEvent.KEYCODE_DPAD_UP, aba = c == android.view.KeyEvent.KEYCODE_DPAD_DOWN;
        boolean der = c == android.view.KeyEvent.KEYCODE_DPAD_RIGHT;
        if (!izq && !arr && !aba && !der) return false;
        View f = getCurrentFocus();
        if (f == null || !dentroDe(f, panel)) return false;
        if (der) { // 3.13: después de lo último de la línea (p. ej. «Similares») no hay nada: no salta a Temporadas ni a los episodios
            View nd = f.focusSearch(View.FOCUS_RIGHT);
            return nd == null || nd == f || !dentroDe(nd, panel) || !mismaLinea(f, nd);
        }
        boolean enTabs = f.getParent() == tabsRow;
        View n = f.focusSearch(izq ? View.FOCUS_LEFT : arr ? View.FOCUS_UP : View.FOCUS_DOWN);
        boolean dentro = n != null && n != f && dentroDe(n, panel);
        if (izq) {
            if (dentro && mismaLinea(f, n)) return false;
            if (e.getRepeatCount() == 0) iconoAlLado(); // manteniéndola, se detiene en el borde
            return true;
        }
        if (arr) {
            if (enTabs) {
                if (bodyScroll.getScrollY() > 0 && !hayFoco(tabBody)) bodyScroll.smoothScrollBy(0, -d(180));
                return true;
            }
            if (dentro && n.getParent() != tabsRow) {
                return alElegido(f, n);
            }
            if (tabSel == null || !tabSel.isAttachedToWindow()) return false;
            bodyScroll.smoothScrollTo(0, 0);
            return tabSel.requestFocus();
        }
        if (dentro) return alElegido(f, n);
        if (enTabs && !hayFoco(tabBody)) bodyScroll.smoothScrollBy(0, d(180));
        return true;
    }

    /** El icono de la columna izquierda más cercano a las pestañas (el último de la fila); sin iconos, «Ver ahora». */
    private void iconoAlLado() {
        for (int i = iconList.size() - 1; i >= 0; i--) if (iconList.get(i).isShown() && iconList.get(i).requestFocus()) return;
        playBtn.requestFocus();
    }

    /** Si n está en la fila de temporadas o de rangos, el foco va al elegido de esa fila y no al que quede más cerca. */
    private boolean alElegido(View f, View n) {
        View el = seasonSel != null && seasonSel.getParent() == n.getParent() ? seasonSel : rangoSel != null && rangoSel.getParent() == n.getParent() ? rangoSel : null;
        return el != null && f.getParent() != el.getParent() && el.requestFocus();
    }

    private static boolean mismaLinea(View a, View b) {
        int[] x = new int[2], y = new int[2];
        a.getLocationOnScreen(x);
        b.getLocationOnScreen(y);
        return x[1] < y[1] + b.getHeight() && y[1] < x[1] + a.getHeight();
    }

    private static boolean hayFoco(View v) {
        java.util.ArrayList<View> fl = new java.util.ArrayList<View>();
        v.addFocusables(fl, View.FOCUS_DOWN);
        return !fl.isEmpty();
    }

    private static boolean dentroDe(View v, View anc) {
        for (android.view.ViewParent pp = v.getParent(); pp != null; pp = pp.getParent()) if (pp == anc) return true;
        return false;
    }

    @Override
    protected void onResume() {
        super.onResume();
        enPantalla = true;
        if (prevTex != null) {
            Repo.MAIN.removeCallbacks(prevRun);
            Repo.MAIN.postDelayed(prevRun, volvi ? 1200 : (serie && seasons != null && !seasons.isEmpty() && seasons.get(0).eps.size() > 100 ? 7000 : 2500)); // 2.90: al volver del reproductor se reanuda pronto
        }
        if (it != null && playBtn != null) {
            updateButtons();
            if (serie) {
                focusWanted = true;
                buildEps();
                if (focusEp != null && focusEp.isAttachedToWindow()) focusEp.requestFocus();
                focusWanted = false;
            }
        }
    }

    @Override
    public void finish() {
        ErrLog.finishTrace(this, "Detalle");
        super.finish();
    }
}

package online.pelipe.tv;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.TreeSet;

/** Rejilla de títulos: Películas, Series, Mi lista y Buscar. */
public class BrowseActivity extends AppCompatActivity {
    private String mode = "peliculas";
    private final List<JSONObject> shown = new ArrayList<JSONObject>();
    private RecyclerView grid;
    private TextView empty;
    private EditText q;
    private String genre = "";
    private String query = "";
    private LinearLayout chips;
    private String snap = "";
    private boolean cargado = false; // ya se mostró la lista una vez
    private int yendoA = -1;         // 3.08 (TV): tarjeta a la que va el cursor mientras se dibuja (-1 = ninguna)

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String m = getIntent().getStringExtra("mode");
        if (m != null) mode = m;
        build();
    }

    private void build() {
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setBackgroundColor(Ui.BG);
        View tb = Ui.topBar(this, mode);
        if (tb != null) shell.addView(tb);

        int mg = Ui.margin(this);
        if (mode.equals("buscar")) {
            q = new EditText(this);
            q.setHint("Buscar películas y series…");
            q.setHintTextColor(Ui.MUTE);
            q.setTextColor(Ui.TX);
            q.setTextSize(17);
            q.setSingleLine(true);
            q.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
            q.setPadding(Ui.dp(this, 20), Ui.dp(this, 12), Ui.dp(this, 20), Ui.dp(this, 12));
            Ui.plain(q);
        float r = Ui.dp(this, 26);
            q.setBackground(Ui.states(Ui.shape(Ui.BG3, Ui.ACC2, Ui.dp(this, 3), r), Ui.shape(Ui.BG3, Ui.LINE, Ui.dp(this, 1), r)));
            // 2.90: campo de búsqueda + botón de micrófono (solo si el equipo tiene reconocimiento de voz)
            LinearLayout qrow = new LinearLayout(this);
            qrow.setOrientation(LinearLayout.HORIZONTAL);
            qrow.setGravity(Gravity.CENTER_VERTICAL);
            qrow.addView(q, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            final android.content.Intent voz = new android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            voz.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            voz.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE, "es-419");
            voz.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Di el título que buscas");
            boolean hayVoz = false;
            try {
                hayVoz = !getPackageManager().queryIntentActivities(voz, 0).isEmpty();
            } catch (Throwable ignored) {
            }
            if (hayVoz) {
                final int ico = Ui.dp(this, 22);
                View mic = new View(this) {
                    @Override
                    protected void onDraw(android.graphics.Canvas c) {
                        float w = getWidth(), h = getHeight(), cx = w / 2f, cy = h / 2f, u = ico / 22f;
                        android.graphics.Paint pt = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
                        pt.setColor(isFocused() ? 0xFF06201D : Ui.ACC2);
                        c.drawRoundRect(new android.graphics.RectF(cx - 4f * u, cy - 9f * u, cx + 4f * u, cy + 3f * u), 4f * u, 4f * u, pt);
                        pt.setStyle(android.graphics.Paint.Style.STROKE);
                        pt.setStrokeWidth(2f * u);
                        pt.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                        c.drawArc(new android.graphics.RectF(cx - 8f * u, cy - 7f * u, cx + 8f * u, cy + 7f * u), 0f, 180f, false, pt);
                        c.drawLine(cx, cy + 7f * u, cx, cy + 10f * u, pt);
                        c.drawLine(cx - 4f * u, cy + 10f * u, cx + 4f * u, cy + 10f * u, pt);
                    }
                };
                mic.setFocusable(true);
                mic.setClickable(true);
                mic.setContentDescription("Buscar por voz");
                float mr = Ui.dp(this, 26);
                mic.setBackground(Ui.states(Ui.shape(Ui.ACC2, Ui.ACC2, Ui.dp(this, 3), mr), Ui.shape(Ui.BG3, Ui.LINE, Ui.dp(this, 1), mr)));
                mic.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                    @Override
                    public void onFocusChange(View v, boolean f) {
                        v.invalidate();
                    }
                });
                mic.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        try {
                            startActivityForResult(voz, 77);
                        } catch (Throwable e) {
                            android.widget.Toast.makeText(BrowseActivity.this, "Este equipo no tiene búsqueda por voz", android.widget.Toast.LENGTH_SHORT).show();
                        }
                    }
                });
                LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(Ui.dp(this, 52), Ui.dp(this, 52));
                mp.leftMargin = Ui.dp(this, 10);
                qrow.addView(mic, mp);
            }
            LinearLayout.LayoutParams qp = Ui.lp(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            qp.setMargins(mg, Ui.dp(this, 6), mg, Ui.dp(this, 6));
            shell.addView(qrow, qp);
            q.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int a, int b2, int c) {
                }

                @Override
                public void onTextChanged(CharSequence s, int a, int b2, int c) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    query = Repo.norm(s.toString()).trim();
                    refresh();
                }
            });
        } else if (mode.equals("peliculas") || mode.equals("series") || mode.equals("lista")) {
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setClipToPadding(false);
            chips = new LinearLayout(this);
            chips.setOrientation(LinearLayout.HORIZONTAL);
            chips.setPadding(mg, Ui.dp(this, 6), mg, Ui.dp(this, 6));
            hs.addView(chips);
            shell.addView(hs);
        }

        FrameLayout body = new FrameLayout(this);
        grid = new RecyclerView(this);
        grid.setClipToPadding(false);
        grid.setClipChildren(false);
        grid.setPadding(mg - Ui.dp(this, 3), Ui.dp(this, 8), mg - Ui.dp(this, 3), Ui.dp(this, 24));
        int cell = Ui.cardW(this) + Ui.dp(this, 14);
        int w = getResources().getDisplayMetrics().widthPixels;
        int span = Math.max(2, (w - 2 * mg) / cell);
        final int extra = Ui.tv(this) ? Ui.dp(this, 290) : 0; // 3.08 (TV): una fila de más ya dibujada arriba y abajo, para que el cursor siempre tenga a dónde ir
        grid.setLayoutManager(new GridLayoutManager(this, span) {
            @Override
            protected void calculateExtraLayoutSpace(RecyclerView.State state, int[] out) {
                super.calculateExtraLayoutSpace(state, out);
                out[0] = Math.max(out[0], extra);
                out[1] = Math.max(out[1], extra);
            }
        });
        grid.setAdapter(new Adapter());
        body.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        empty = Ui.text(this, "", 16, Ui.MUTE, false);
        empty.setGravity(Gravity.CENTER);
        empty.setPadding(mg, mg, mg, mg);
        FrameLayout.LayoutParams ep = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ep.gravity = Gravity.CENTER;
        body.addView(empty, ep);
        shell.addView(body, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(Ui.finish(this, mode, shell));

        Repo.load(this, false, new Repo.Listener() {
            @Override
            public void onData() {
                if (isFinishing()) return;
                // 3.08: el catálogo nuevo puede llegar cuando ya se está navegando: el cursor se queda en el mismo título (antes volvía al principio)
                boolean tv = Ui.tv(BrowseActivity.this), primera = !cargado;
                cargado = true;
                int p = tv ? posFoco() : -1;
                String id = p >= 0 && p < shown.size() ? Repo.id(shown.get(p)) : null;
                View fo = getCurrentFocus();
                boolean enChips = tv && chips != null && fo != null && fo.getParent() == chips;
                buildChips();
                refresh();
                if (!tv) return;
                if (enChips) focoChip();
                else if (id != null && !shown.isEmpty()) {
                    int k = -1;
                    for (int i = 0; i < shown.size() && k < 0; i++) if (id.equals(Repo.id(shown.get(i)))) k = i;
                    irA(k >= 0 ? k : Math.min(p, shown.size() - 1), 0);
                } else if (primera && !mode.equals("buscar")) focusFirst(0);
            }

            @Override
            public void onError(String msg) {
                empty.setText(msg);
            }
        });
    }

    @Override
    protected void onActivityResult(int req, int res, android.content.Intent data) {
        super.onActivityResult(req, res, data);
        if (req != 77 || res != RESULT_OK || data == null || q == null) return;
        java.util.ArrayList<String> r = data.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS);
        if (r == null || r.isEmpty()) return;
        q.setText(r.get(0));
        q.setSelection(q.getText().length());
    }

    /** TV: el cursor va a la primera tarjeta de la lista (al entrar y al pulsar la opción actual del menú). */
    void focusFirst(final int intento) {
        if (isFinishing() || grid == null || shown.isEmpty()) return;
        grid.post(new Runnable() {
            @Override
            public void run() {
                RecyclerView.ViewHolder vh = grid.findViewHolderForAdapterPosition(0);
                View c = vh == null ? null : vh.itemView;
                if (c != null && !c.isFocusable()) {
                    java.util.ArrayList<View> fl = new java.util.ArrayList<View>();
                    c.addFocusables(fl, View.FOCUS_DOWN);
                    c = fl.isEmpty() ? null : fl.get(0);
                }
                if (c != null) {
                    grid.scrollToPosition(0);
                    c.requestFocus();
                } else if (intento < 10) {
                    final int n = intento + 1;
                    grid.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            focusFirst(n);
                        }
                    }, 120);
                }
            }
        });
    }

    private void buildChips() {
        if (chips == null) return;
        chips.removeAllViews();
        if (mode.equals("lista")) { // 2.90: pestañas de Mi lista
            addChip("Todo", "");
            addChip("Siguiendo", "sig");
            addChip("Pendientes", "pen");
            return;
        }
        TreeSet<String> gs = new TreeSet<String>();
        for (JSONObject o : Repo.list(mode.equals("series"))) gs.addAll(Repo.genres(o));
        addChip("🎬 Todos", "");
        for (String g : gs) addChip(Repo.genreEmoji(g) + " " + g, g);
    }

    private void addChip(String label, final String g) {
        TextView c = Ui.chip(this, label, g.equals(genre));
        LinearLayout.LayoutParams p = Ui.lp(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.rightMargin = Ui.dp(this, 8);
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                genre = g;
                buildChips();
                refresh();
                // buildChips recrea los botones: el foco se queda en la categoría elegida (no salta a "Inicio")
                if (chips != null) {
                    View f = chips.findViewWithTag("chip:" + g);
                    if (f != null) f.requestFocus();
                }
            }
        });
        c.setTag("chip:" + g);
        chips.addView(c, p);
    }

    /** 3.05: si deja de escribir y no hay resultados, se anota (anónimo) para las estadísticas. */
    private final Runnable anotar = new Runnable() {
        @Override
        public void run() {
            if (!isFinishing() && shown.isEmpty() && q != null) Vistas.busqueda(BrowseActivity.this, q.getText().toString());
        }
    };

    private void refresh() {
        snap = Repo.snap(this);
        shown.clear();
        if (mode.equals("peliculas") || mode.equals("series")) {
            for (JSONObject o : Repo.list(mode.equals("series"))) {
                if (genre.isEmpty() || Repo.genres(o).contains(genre)) shown.add(o);
            }
            empty.setText(shown.isEmpty() ? "No hay títulos en esta categoría." : "");
        } else if (mode.equals("lista")) {
            JSONObject pg = Repo.progAll(this);
            for (String id : Repo.lista(this)) {
                JSONObject o = Repo.byId(id);
                if (o == null || !Repo.visible(o)) continue;
                boolean sigue = pg.has(id);
                if (genre.equals("sig") && !sigue) continue;
                if (genre.equals("pen") && sigue) continue;
                shown.add(o);
            }
            empty.setText(shown.isEmpty() && !genre.isEmpty() ? "No hay títulos en esta pestaña." : shown.isEmpty() ? "Aún no hay nada en Mis cosas.\nAbre una película o serie y toca el botón «Mis cosas»." : "");
        } else {
            if (query.length() >= 1) {
                for (JSONObject o : Repo.list(null)) {
                    if (Repo.norm(Repo.titulo(o)).contains(query)) shown.add(o);
                    else if (query.length() >= 3 && (" " + Repo.norm(Repo.str(o, "rep"))).contains(" " + query)) shown.add(o); // 3.05: actor o director
                }
                Repo.MAIN.removeCallbacks(anotar);
                if (shown.isEmpty() && query.length() >= 3) Repo.MAIN.postDelayed(anotar, 3000);
                empty.setText(shown.isEmpty() ? "No encontramos \"" + q.getText().toString().trim() + "\"." : "");
            } else {
                empty.setText("Escribe el nombre de una película o serie.");
            }
        }
        if (mode.equals("buscar")) {
            Collections.sort(shown, new Comparator<JSONObject>() {
                @Override
                public int compare(JSONObject a, JSONObject b) {
                    boolean x = Repo.norm(Repo.titulo(a)).contains(query), y = Repo.norm(Repo.titulo(b)).contains(query);
                    if (x != y) return x ? -1 : 1; // primero los que coinciden por título
                    return Repo.titulo(a).compareToIgnoreCase(Repo.titulo(b));
                }
            });
        }
        grid.getAdapter().notifyDataSetChanged();
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        // 3.08 (TV): arriba/abajo en la cuadrícula se calculan por posición. Al bajar rápido el sistema no encontraba la fila siguiente (aún sin dibujar) y saltaba a las categorías
        int kc = e.getKeyCode();
        boolean abajo = kc == android.view.KeyEvent.KEYCODE_DPAD_DOWN, arriba = kc == android.view.KeyEvent.KEYCODE_DPAD_UP;
        if (Ui.tv(this) && grid != null && e.getAction() == android.view.KeyEvent.ACTION_DOWN && (abajo || arriba || kc == android.view.KeyEvent.KEYCODE_DPAD_RIGHT || kc == android.view.KeyEvent.KEYCODE_DPAD_LEFT)) {
            if (yendoA >= 0) return true; // todavía llegando a la tarjeta anterior
            int pos = posFoco();
            if (pos >= 0 && (abajo || arriba)) {
                int n = shown.size(), cols = ((GridLayoutManager) grid.getLayoutManager()).getSpanCount();
                if (abajo) {
                    if (pos + cols < n) mover(pos + cols);
                    else if (pos / cols < (n - 1) / cols) mover(n - 1); // la última fila está incompleta
                    return true;
                }
                if (pos >= cols) {
                    mover(pos - cols);
                    return true;
                }
                if (e.getRepeatCount() > 0) return true; // manteniendo «arriba» se detiene en la primera fila
                if (focoChip()) return true;
            }
        }
        if (Ui.noSaltarAlMenu(this, e)) return true; // abajo/arriba no abren el menú lateral por error
        // TV: «abajo» desde las categorías va a la PRIMERA tarjeta (no a la que quede justo debajo)
        if (Ui.tv(this) && e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_DOWN && chips != null) {
            View f = getCurrentFocus();
            if (f != null && f.getParent() == chips && !shown.isEmpty()) {
                focusFirst(0);
                return true;
            }
        }
        // 2.82 (TV): «derecha» en la última tarjeta de una fila baja a la primera de la siguiente (antes saltaba a las categorías)
        if (Ui.tv(this) && grid != null && e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.getKeyCode() == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) {
            View f = getCurrentFocus();
            View it = f;
            while (it != null && it.getParent() != grid && it.getParent() instanceof View) it = (View) it.getParent();
            if (it != null && it.getParent() == grid && grid.getLayoutManager() instanceof GridLayoutManager) {
                int span = ((GridLayoutManager) grid.getLayoutManager()).getSpanCount();
                final int pos = grid.getChildAdapterPosition(it);
                if (pos >= 0 && (pos % span == span - 1 || pos == shown.size() - 1)) {
                    if (pos + 1 < shown.size()) mover(pos + 1);
                    return true; // al final de todo no hace nada
                }
            }
        }
        return super.dispatchKeyEvent(e);
    }

    /** Posición en la lista de la tarjeta que tiene el cursor, o -1. */
    private int posFoco() {
        View it = getCurrentFocus();
        if (it == null || grid == null || it == grid) return -1;
        while (it != null && it.getParent() != grid) it = it.getParent() instanceof View ? (View) it.getParent() : null;
        return it == null ? -1 : grid.getChildAdapterPosition(it);
    }

    private boolean focoChip() {
        View c = chips == null ? null : chips.findViewWithTag("chip:" + genre);
        return c != null && c.requestFocus();
    }

    /** Lo enfocable de la tarjeta de esa posición, o null si no está dibujada. */
    private View tarjeta(int pos) {
        RecyclerView.ViewHolder vh = grid.findViewHolderForAdapterPosition(pos);
        View c = vh == null ? null : vh.itemView;
        if (c != null && !c.isFocusable()) {
            java.util.ArrayList<View> fl = new java.util.ArrayList<View>();
            c.addFocusables(fl, View.FOCUS_DOWN);
            c = fl.isEmpty() ? null : fl.get(0);
        }
        return c;
    }

    private void mover(int pos) {
        View c = tarjeta(pos);
        if (c == null || !c.requestFocus()) irA(pos, 0);
    }

    /** Lleva el cursor a la tarjeta de esa posición de la lista (con reintentos mientras se dibuja). */
    private void irA(final int pos, final int intento) {
        if (isFinishing() || grid == null) return;
        yendoA = pos;
        grid.scrollToPosition(pos);
        grid.post(new Runnable() {
            @Override
            public void run() {
                View c = tarjeta(pos);
                if (c != null) {
                    yendoA = -1;
                    c.requestFocus();
                } else if (intento >= 10) yendoA = -1;
                else grid.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        irA(pos, intento + 1);
                    }
                }, 80);
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.refreshCuenta(this);
        if (mode.equals("lista") && !snap.equals(Repo.snap(this)) && !Repo.all.isEmpty()) refresh();
    }

    private final class Adapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(ViewGroup parent, int type) {
            FrameLayout f = new FrameLayout(BrowseActivity.this);
            f.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            f.setClipChildren(false);
            return new RecyclerView.ViewHolder(f) {
            };
        }

        @Override
        public void onBindViewHolder(RecyclerView.ViewHolder h, int pos) {
            final JSONObject o = shown.get(pos);
            FrameLayout f = (FrameLayout) h.itemView;
            f.removeAllViews();
            View c = Ui.card(BrowseActivity.this, o, Ui.cardW(BrowseActivity.this), -1, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Ui.open(BrowseActivity.this, o);
                }
            });
            try {
                if (mode.equals("lista") && Repo.isSerie(o)) {
                    int vis = Repo.up(BrowseActivity.this).getInt("vis_" + Repo.id(o), -1);
                    if (vis >= 0 && Repo.epCount(o) > vis) Ui.etiquetaTarjeta(c, "Episodio nuevo");
                }
            } catch (Throwable ignored) {
            }
            f.addView(c, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL));
        }

        @Override
        public int getItemCount() {
            return shown.size();
        }
    }
}

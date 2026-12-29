package online.pelipe.tv;

import android.app.Activity;
import android.view.FocusFinder;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 3.05: final del video. A la derecha de los créditos: «Porque viste X, te puede interesar…» y, en películas, una trivia.
 * Las preguntas salen solas de los datos de TMDB que build.mjs deja en el catálogo («fic» y «rep»). Mismas reglas que la web (cierre.js).
 */
final class Cierre {
    interface Oye {
        void cerrado();

        void gano();

        void abrir(JSONObject o);
    }

    private static final class Preg {
        String q;
        List<String> ops;
        int ok;
    }

    private final Activity a;
    private final FrameLayout raiz;
    private final Oye oye;
    private LinearLayout box, trivia, recs;
    private List<Preg> qs = new ArrayList<Preg>();
    private int n = 0, bien = 0;
    private boolean espera = false;

    private Cierre(Activity a, FrameLayout raiz, Oye oye) {
        this.a = a;
        this.raiz = raiz;
        this.oye = oye;
    }

    /** null si no hay nada que mostrar. */
    static Cierre crear(Activity a, FrameLayout raiz, JSONObject it, Oye oye) {
        if (raiz == null) return null;
        try {
            List<JSONObject> todo = new ArrayList<JSONObject>(Repo.list(null)), r = new ArrayList<JSONObject>();
            for (JSONObject o : Repo.saga(it)) { // lo primero, la que sigue en la saga
                if (o.optJSONObject("saga").optInt("o", 0) > it.optJSONObject("saga").optInt("o", 0)) {
                    r.add(o);
                    break;
                }
            }
            for (JSONObject o : Repo.parecidos(a, it, todo, 6)) if (r.size() < 3 && !r.contains(o)) r.add(o);
            Cierre c = new Cierre(a, raiz, oye);
            if (!Repo.isSerie(it) && !Repo.modoNinos) c.qs = preguntas(it, todo);
            if (c.qs.size() < 2) c.qs.clear();
            if (r.isEmpty() && c.qs.isEmpty()) return null;
            c.pintar(it, r);
            return c;
        } catch (Throwable e) {
            return null;
        }
    }

    private int d(int v) {
        return Ui.dp(a, v);
    }

    private void pintar(JSONObject it, List<JSONObject> l) {
        final boolean tv = Ui.tv(a);
        box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        box.setPadding(d(14), d(12), d(14), d(12));
        box.setBackground(Ui.shape(0xF014141C, 0x552EC4B6, d(1), d(16)));
        box.setClickable(true); // un toque aquí no pausa el video

        LinearLayout cab = new LinearLayout(a);
        cab.setGravity(Gravity.CENTER_VERTICAL);
        TextView p1 = Ui.text(a, l.isEmpty() ? "Trivia" : "Porque viste " + Repo.titulo(it), 12, Ui.MUTE, false);
        p1.setSingleLine(true);
        p1.setEllipsize(android.text.TextUtils.TruncateAt.END);
        cab.addView(p1, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!tv) {
            TextView x = Ui.text(a, "Cerrar", 12, Ui.TX, true);
            x.setPadding(d(12), d(4), 0, d(4));
            x.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    cerrar();
                }
            });
            cab.addView(x);
        }
        box.addView(cab);

        if (!l.isEmpty()) {
            recs = new LinearLayout(a);
            recs.setOrientation(LinearLayout.VERTICAL);
            recs.setClipChildren(false);
            recs.setClipToPadding(false);
            TextView t = Ui.text(a, "Te puede interesar…", 15, Ui.TX, true);
            t.setPadding(0, 0, 0, d(6));
            recs.addView(t);
            LinearLayout f = new LinearLayout(a);
            f.setClipChildren(false);
            f.setClipToPadding(false);
            int w = d(tv ? 84 : 66), h = w * 3 / 2;
            for (final JSONObject o : l) {
                FrameLayout c = new FrameLayout(a);
                c.setPadding(d(2), d(2), d(2), d(2));
                ImageView iv = new ImageView(a);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                iv.setBackgroundColor(Ui.BG3);
                iv.setContentDescription(Repo.titulo(o));
                String img = Repo.poster(o);
                if (img != null && img.startsWith("http")) Glide.with(a).load(Ui.liviana(img, w)).timeout(Ui.ESPERA).override(w, h).centerCrop().into(iv);
                c.addView(iv, new FrameLayout.LayoutParams(w, h));
                foco(c, null);
                c.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        oye.abrir(o);
                    }
                });
                LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                cp.rightMargin = d(8);
                f.addView(c, cp);
            }
            recs.addView(f);
            box.addView(recs);
        }
        if (!qs.isEmpty()) {
            trivia = new LinearLayout(a);
            trivia.setOrientation(LinearLayout.VERTICAL);
            trivia.setClipChildren(false);
            trivia.setClipToPadding(false);
            TextView b = opcion("Trivia: " + qs.size() + " preguntas");
            b.setGravity(Gravity.CENTER);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (recs != null && !Ui.tv(a)) recs.setVisibility(View.GONE); // en el celular no caben las dos cosas
                    n = 0;
                    bien = 0;
                    pregunta();
                }
            });
            trivia.addView(b, ancho(d(10)));
            box.addView(trivia);
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(d(tv ? 312 : 256), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END | Gravity.CENTER_VERTICAL);
        lp.rightMargin = d(tv ? 40 : 20);
        raiz.addView(box, lp);
        box.setAlpha(0f);
        box.setTranslationX(d(30));
        box.animate().alpha(1f).translationX(0f).setDuration(280).start();
        if (tv) box.post(new Runnable() {
            @Override
            public void run() {
                primerFoco();
            }
        });
    }

    private LinearLayout.LayoutParams ancho(int arriba) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.topMargin = arriba;
        return p;
    }

    private void foco(final View v, final Integer fondo) {
        v.setFocusable(true);
        v.setClickable(true);
        final int base = fondo == null ? 0 : fondo;
        v.setBackground(Ui.shape(base, fondo == null ? 0 : Ui.LINE, d(1), d(10)));
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View x, boolean f) {
                Object c = x.getTag();
                int b = c instanceof Integer ? (Integer) c : base;
                x.setBackground(Ui.shape(b, f ? Ui.ACC2 : fondo == null ? 0 : Ui.LINE, d(f ? 2 : 1), d(10)));
            }
        });
    }

    private TextView opcion(String t) {
        TextView v = Ui.text(a, t, 14, Ui.TX, true);
        v.setPadding(d(12), d(9), d(12), d(9));
        v.setMaxLines(2);
        foco(v, 0xFF23232F);
        return v;
    }

    private void primerFoco() {
        if (box == null) return;
        View v = FocusFinder.getInstance().findNextFocus(box, null, View.FOCUS_DOWN);
        if (v != null) v.requestFocus();
    }

    private void pregunta() {
        trivia.removeAllViews();
        espera = false;
        final Preg q = qs.get(n);
        trivia.addView(Ui.text(a, "Pregunta " + (n + 1) + " de " + qs.size(), 12, Ui.MUTE, false), ancho(d(10)));
        TextView tq = Ui.text(a, q.q, 15, Ui.TX, true);
        trivia.addView(tq, ancho(d(2)));
        final TextView res = Ui.text(a, " ", 13, Ui.ACC2, true);
        final List<TextView> vs = new ArrayList<TextView>();
        for (int i = 0; i < q.ops.size(); i++) {
            final int k = i;
            TextView o = opcion(q.ops.get(i));
            o.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (espera) return;
                    espera = true;
                    boolean si = k == q.ok;
                    if (si) bien++;
                    marcar(vs.get(q.ok), 0xFF0F6E56);
                    if (!si) marcar(vs.get(k), 0xFF791F1F);
                    res.setText(si ? "¡Correcto!" : "Era " + q.ops.get(q.ok));
                    Repo.MAIN.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            if (box == null || a.isFinishing()) return;
                            n++;
                            if (n < qs.size()) pregunta();
                            else resultado();
                        }
                    }, 1500);
                }
            });
            vs.add(o);
            trivia.addView(o, ancho(d(6)));
        }
        trivia.addView(res, ancho(d(6)));
        if (Ui.tv(a)) vs.get(0).requestFocus();
    }

    private void marcar(TextView v, int color) {
        v.setTag(color);
        v.setBackground(Ui.shape(color, v.isFocused() ? Ui.ACC2 : Ui.LINE, d(v.isFocused() ? 2 : 1), d(10)));
    }

    private void resultado() {
        trivia.removeAllViews();
        boolean todo = qs.size() == 3 && bien == 3;
        trivia.addView(Ui.text(a, bien + " de " + qs.size() + " aciertos", 16, Ui.TX, true), ancho(d(10)));
        trivia.addView(Ui.text(a, todo ? "¡Perfecto! Suma para tus logros." : "Acierta las 3 y ganas un logro.", 13, Ui.ACC2, false), ancho(d(2)));
        if (recs != null) recs.setVisibility(View.VISIBLE);
        if (Ui.tv(a)) primerFoco();
        if (todo) oye.gano();
    }

    /** El video terminó: se oscurece detrás para que se lea bien. */
    void alFinal() {
        if (box != null && Ui.tv(a) && !box.hasFocus()) primerFoco();
    }

    void quitar() {
        if (box != null && box.getParent() instanceof ViewGroup) ((ViewGroup) box.getParent()).removeView(box);
        box = null;
    }

    private void cerrar() {
        quitar();
        oye.cerrado();
    }

    /** Teclas del control mientras está en pantalla. */
    boolean tecla(KeyEvent e) {
        if (box == null) return false;
        int k = e.getKeyCode();
        if (k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE) {
            cerrar();
            return true;
        }
        int dir = k == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : k == KeyEvent.KEYCODE_DPAD_DOWN ? View.FOCUS_DOWN
                : k == KeyEvent.KEYCODE_DPAD_LEFT ? View.FOCUS_LEFT : k == KeyEvent.KEYCODE_DPAD_RIGHT ? View.FOCUS_RIGHT : 0;
        View f = box.findFocus();
        if (dir != 0) {
            if (f == null) primerFoco();
            else {
                View s = FocusFinder.getInstance().findNextFocus(box, f, dir);
                if (s != null) s.requestFocus();
            }
            return true;
        }
        if (k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER || k == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (e.getRepeatCount() > 0) return true;
            if (f != null) f.performClick();
            else primerFoco();
            return true;
        }
        return false;
    }

    // ---- preguntas ----
    private static List<String> dirs(JSONObject p) {
        List<String> r = new ArrayList<String>();
        JSONObject f = p.optJSONObject("fic");
        JSONArray x = f == null ? null : f.optJSONArray("d");
        for (int i = 0; x != null && i < x.length(); i++) r.add(x.optString(i));
        return r;
    }

    /** [actor, personaje] */
    private static List<String[]> elenco(JSONObject p) {
        List<String[]> r = new ArrayList<String[]>();
        JSONObject f = p.optJSONObject("fic");
        JSONArray x = f == null ? null : f.optJSONArray("c");
        for (int i = 0; x != null && i < x.length(); i++) {
            JSONArray c = x.optJSONArray(i);
            if (c != null && !c.optString(0).isEmpty()) r.add(new String[]{c.optString(0), c.optString(1, "")});
        }
        return r;
    }

    private static boolean actua(JSONObject p, String quien) {
        return ("," + Repo.str(p, "rep").replace(", ", ",") + ",").contains("," + quien + ",");
    }

    private static int anio(JSONObject p) {
        try {
            return Integer.parseInt(Repo.str(p, "anio").trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private static void una(List<Preg> out, String q, String ok, List<String> mal) {
        if (ok == null || ok.isEmpty()) return;
        Set<String> m = new LinkedHashSet<String>();
        for (String x : mal) if (x != null && !x.isEmpty() && !Repo.norm(x).equals(Repo.norm(ok)) && m.size() < 2) m.add(x);
        if (m.size() < 2) return;
        Preg p = new Preg();
        p.q = q;
        p.ops = new ArrayList<String>(m);
        p.ops.add(ok);
        Collections.shuffle(p.ops);
        p.ok = p.ops.indexOf(ok);
        out.add(p);
    }

    static List<Preg> preguntas(JSONObject p, List<JSONObject> cat) {
        List<Preg> out = new ArrayList<Preg>();
        String tit = Repo.titulo(p);
        List<JSONObject> otras = new ArrayList<JSONObject>();
        for (JSONObject o : cat) if (!Repo.isSerie(o) && !Repo.id(o).equals(Repo.id(p))) otras.add(o);
        Collections.shuffle(otras);
        List<String> dd = dirs(p), act = new ArrayList<String>();
        List<String[]> el = elenco(p);
        for (String[] x : el) act.add(x[0]);
        Set<String> mia = new HashSet<String>();
        for (String x : dd) mia.add(Repo.norm(x));
        for (String x : act) mia.add(Repo.norm(x));
        for (String x : Repo.str(p, "rep").split(", ")) mia.add(Repo.norm(x));
        int y = anio(p), hoy = Calendar.getInstance().get(Calendar.YEAR);
        List<String> l = new ArrayList<String>();
        if (!dd.isEmpty()) {
            for (JSONObject o : otras) for (String x : dirs(o)) if (!mia.contains(Repo.norm(x))) l.add(x);
            una(out, "¿Quién dirigió " + tit + "?", dd.get(0), l);
        }
        if (y > 1900) {
            l = new ArrayList<String>();
            for (int k = -3; k <= 3; k++) if (k != 0 && y + k <= hoy) l.add(String.valueOf(y + k));
            Collections.shuffle(l);
            una(out, "¿En qué año se estrenó?", String.valueOf(y), l);
        }
        boolean anim = false; // en animación no se pregunta por actores: quien la ve doblada no los conoce
        for (String g : Repo.genres(p)) if (Repo.norm(g).startsWith("animaci")) anim = true;
        if (!anim) {
            List<String[]> per = new ArrayList<String[]>();
            for (int i = 0; i < el.size() && i < 4; i++) if (!el.get(i)[1].isEmpty()) per.add(el.get(i));
            Collections.shuffle(per);
            if (!per.isEmpty()) {
                l = new ArrayList<String>(act);
                l.remove(per.get(0)[0]);
                Collections.shuffle(l);
                una(out, "¿Quién interpreta a " + per.get(0)[1] + "?", per.get(0)[0], l);
            }
            String fuera = null;
            for (JSONObject o : otras) for (String[] x : elenco(o)) if (fuera == null && !mia.contains(Repo.norm(x[0]))) fuera = x[0];
            l = new ArrayList<String>(act.subList(0, Math.min(5, act.size())));
            Collections.shuffle(l);
            una(out, "¿Quién NO actúa en " + tit + "?", fuera, l);
            List<String> pr = new ArrayList<String>(act.subList(0, Math.min(4, act.size())));
            Collections.shuffle(pr);
            boolean ya = false;
            for (String q : pr) for (JSONObject o : otras) if (!ya && actua(o, q)) {
                ya = true;
                l = new ArrayList<String>();
                for (JSONObject z : otras) if (!Repo.str(z, "rep").isEmpty() && !actua(z, q)) l.add(Repo.titulo(z));
                una(out, "¿En cuál de estas también actúa " + q + "?", Repo.titulo(o), l);
            }
        }
        if (y > 0) {
            String igual = null;
            l = new ArrayList<String>();
            for (JSONObject o : otras) {
                int z = anio(o);
                if (z == y && igual == null) igual = Repo.titulo(o);
                else if (z > 0 && Math.abs(z - y) >= 3) l.add(Repo.titulo(o));
            }
            una(out, "¿Cuál se estrenó el mismo año que " + tit + "?", igual, l);
        }
        Collections.shuffle(out);
        return out.size() > 3 ? new ArrayList<Preg>(out.subList(0, 3)) : out;
    }
}

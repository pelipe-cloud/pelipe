package online.pelipe.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 3.05: calendario de estrenos, por días. Junta los episodios anunciados de las series en emisión de Pelipe
 * con los estrenos de proximos.json (el mismo archivo de «Próximas» en la web). Cada uno con su botón «Avísame».
 */
final class Calendario {
    private Calendario() {
    }

    private static final class Item {
        String fecha, titulo, detalle, poster, id = "", tipo = "";
        JSONObject serie; // no null = episodio de una serie de Pelipe
    }

    private static JSONObject prox; // proximos.json ya leído en esta apertura

    /** Botón para el inicio. */
    static View barra(final Activity a) {
        LinearLayout row = new LinearLayout(a);
        row.setPadding(Ui.margin(a), Ui.dp(a, 8), Ui.margin(a), Ui.dp(a, 8));
        row.setClipChildren(false);
        row.setClipToPadding(false);
        TextView b = Ui.conIcono(Ui.button(a, "Calendario de estrenos", false), R.drawable.ic_nav_calendar, Ui.ACC2, 20);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show(a);
            }
        });
        row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    static void show(final Activity a) {
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(Ui.BG2, 0x552EC4B6, Ui.dp(a, 1), Ui.dp(a, 18)));
        box.setPadding(Ui.dp(a, 18), Ui.dp(a, 16), Ui.dp(a, 18), Ui.dp(a, 12));
        box.addView(Ui.conIcono(Ui.text(a, "Calendario de estrenos", 20, 0xFFFFFFFF, true), R.drawable.ic_nav_calendar, Ui.ACC2, 22));
        TextView sub = Ui.text(a, "«En Pelipe»: episodios de series que ya están aquí. Los demás son estrenos de cine y plataformas.", 12, Ui.MUTE, false);
        sub.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 8));
        box.addView(sub);
        final ScrollView sv = new ScrollView(a);
        final LinearLayout lista = new LinearLayout(a);
        lista.setOrientation(LinearLayout.VERTICAL);
        lista.setClipChildren(false);
        lista.setPadding(0, 0, Ui.dp(a, 6), Ui.dp(a, 8));
        sv.addView(lista);
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        final TextView close = Ui.button(a, "Cerrar", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.gravity = Gravity.CENTER_HORIZONTAL;
        cp.topMargin = Ui.dp(a, 8);
        box.addView(close, cp);

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            android.util.DisplayMetrics m = a.getResources().getDisplayMetrics();
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = Math.min(Ui.dp(a, 720), m.widthPixels - Ui.dp(a, 24));
            lp.height = (int) (m.heightPixels * 0.88f);
            lp.dimAmount = 0.7f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (prox != null) {
            pintar(a, d, lista, prox, close);
            return;
        }
        lista.addView(Ui.text(a, "Cargando…", 14, Ui.MUTE, false));
        close.requestFocus();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                JSONObject r = null;
                try {
                    r = new JSONObject(Repo.http("GET", Repo.SITE + "/proximos.json?t=" + (System.currentTimeMillis() / 3600000), null, 12000));
                } catch (Exception ignored) {
                }
                final JSONObject f = r;
                Repo.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        if (f != null) prox = f;
                        if (d.isShowing() && !a.isFinishing()) pintar(a, d, lista, f == null ? new JSONObject() : f, close);
                    }
                });
            }
        });
    }

    private static void leer(List<Item> out, JSONArray l, String tipo, String nombre, String hoy) {
        if (l == null) return;
        for (int i = 0; i < l.length(); i++) {
            JSONObject x = l.optJSONObject(i);
            if (x == null) continue;
            Item t = new Item();
            t.fecha = Repo.fechaOk(x.optString("fecha", ""));
            t.titulo = x.optString("titulo", "");
            if (t.fecha.isEmpty() || t.titulo.isEmpty() || t.fecha.compareTo(hoy) < 0) continue;
            String g = x.optString("generos", "");
            t.detalle = nombre + (g.isEmpty() ? "" : " · " + g.split(",")[0].trim());
            t.poster = x.optString("poster", "");
            t.id = x.optString("id", "");
            t.tipo = tipo;
            out.add(t);
        }
    }

    private static String dia(String f, String hoy) {
        try {
            java.util.Date dt = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(f);
            String s = new java.text.SimpleDateFormat(f.substring(0, 4).equals(hoy.substring(0, 4)) ? "EEEE d 'de' MMMM" : "EEEE d 'de' MMMM 'de' yyyy", new Locale("es")).format(dt);
            s = s.substring(0, 1).toUpperCase() + s.substring(1);
            return f.equals(hoy) ? "Hoy · " + s : f.equals(Repo.isoDia(1)) ? "Mañana · " + s : s;
        } catch (Exception e) {
            return f;
        }
    }

    private static void pintar(final Activity a, final Dialog d, LinearLayout lista, JSONObject j, View close) {
        String hoy = Repo.isoDia(0);
        List<Item> l = new ArrayList<Item>();
        for (JSONObject s : Repo.list(true)) {
            JSONArray ts = s.optJSONArray("temporadas");
            for (int i = 0; ts != null && i < ts.length(); i++) {
                JSONObject t = ts.optJSONObject(i);
                JSONArray es = t == null ? null : t.optJSONArray("episodios");
                for (int k = 0; es != null && k < es.length(); k++) {
                    JSONObject e = es.optJSONObject(k);
                    if (e == null || !e.optBoolean("espera", false) || !Repo.servers(e).isEmpty()) continue;
                    String f = Repo.fechaOk(Repo.str(e, "estreno"));
                    if (f.isEmpty() || f.compareTo(hoy) < 0) continue;
                    Item x = new Item();
                    x.fecha = f;
                    x.titulo = Repo.titulo(s);
                    String nm = Repo.str(e, "titulo");
                    x.detalle = "T" + t.optInt("n", i + 1) + " · E" + e.optInt("n", k + 1) + (nm.isEmpty() || nm.toLowerCase(Locale.ROOT).startsWith("en espera") ? "" : " · " + nm);
                    x.poster = Repo.poster(s);
                    x.serie = s;
                    l.add(x);
                }
            }
        }
        leer(l, j.optJSONArray("peliculas"), "movie", "Película", hoy);
        leer(l, j.optJSONArray("series"), "tv", "Serie nueva", hoy);
        Collections.sort(l, new Comparator<Item>() {
            @Override
            public int compare(Item x, Item y) {
                int c = x.fecha.compareTo(y.fecha);
                return c != 0 ? c : (x.serie != null ? 0 : 1) - (y.serie != null ? 0 : 1);
            }
        });
        lista.removeAllViews();
        if (l.isEmpty()) {
            lista.addView(Ui.text(a, "Por ahora no hay estrenos con fecha.", 14, Ui.MUTE, false));
            close.requestFocus();
            return;
        }
        String ult = "";
        View primero = null;
        for (final Item x : l) {
            if (!x.fecha.equals(ult)) {
                ult = x.fecha;
                TextView h = Ui.text(a, dia(x.fecha, hoy), 14, Ui.ACC2, true);
                h.setPadding(0, Ui.dp(a, 14), 0, Ui.dp(a, 6));
                lista.addView(h);
            }
            LinearLayout r = new LinearLayout(a);
            r.setOrientation(LinearLayout.HORIZONTAL);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setClipChildren(false);
            r.setPadding(Ui.dp(a, 10), Ui.dp(a, 8), Ui.dp(a, 10), Ui.dp(a, 8));
            r.setBackground(Ui.shape(Ui.BG3, Ui.LINE, Ui.dp(a, 1), Ui.dp(a, 12)));
            ImageView iv = new ImageView(a);
            iv.setBackgroundColor(Ui.BG);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (x.poster != null && x.poster.startsWith("http")) Glide.with(a).load(x.poster).override(Ui.dp(a, 40), Ui.dp(a, 60)).centerCrop().into(iv);
            r.addView(iv, new LinearLayout.LayoutParams(Ui.dp(a, 40), Ui.dp(a, 60)));
            LinearLayout c = new LinearLayout(a);
            c.setOrientation(LinearLayout.VERTICAL);
            TextView t1 = Ui.text(a, x.titulo, 15, Ui.TX, true);
            t1.setMaxLines(2);
            t1.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(t1);
            TextView t2 = Ui.text(a, x.detalle, 12, Ui.MUTE, false);
            t2.setMaxLines(2);
            c.addView(t2);
            if (x.serie != null) c.addView(Ui.text(a, "En Pelipe", 12, Ui.ACC2, true));
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tp.leftMargin = Ui.dp(a, 12);
            tp.rightMargin = Ui.dp(a, 8);
            r.addView(c, tp);
            View b = Pedidos.boton(a, x.serie != null ? "ep:" + Repo.id(x.serie) : "tmdb:" + x.id, new Pedidos.Hacer() {
                @Override
                public void seguir() {
                    if (x.serie != null) Pedidos.seguirSerie(a, x.serie);
                    else Pedidos.add(a, x.id, x.titulo, "", x.fecha.substring(0, 4), x.tipo);
                }
            });
            r.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            if (primero == null) primero = b;
            if (x.serie != null && !Ui.tv(a)) {
                r.setClickable(true);
                r.setFocusable(false);
                r.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        Ui.open(a, x.serie);
                    }
                });
            }
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rp.bottomMargin = Ui.dp(a, 8);
            lista.addView(r, rp);
        }
        if (primero instanceof FrameLayout && ((FrameLayout) primero).getChildCount() > 0) ((FrameLayout) primero).getChildAt(0).requestFocus();
    }
}

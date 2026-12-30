package online.pelipe.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/** 2.68: personalizar el perfil con los premios de los logros: título bajo el apodo, animalitos exclusivos y marco por nivel. */
final class Personalizar {
    private Personalizar() {
    }

    static void show(final Activity a, final Runnable done) {
        final boolean tv = Ui.tv(a);
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(Ui.BG2, 0x552EC4B6, Ui.dp(a, 1), Ui.dp(a, 18)));
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 16), Ui.dp(a, 20), Ui.dp(a, 14));

        box.addView(Ui.text(a, "Personalizar", 20, 0xFFFFFFFF, true));
        String mn = Logros.marcoNombre(a);
        TextView info = Ui.text(a, mn.isEmpty() ? "El marco del animalito se desbloquea al llegar al nivel 4 (Habitual)." : mn + " (por tu nivel: " + Logros.levelName(Logros.levelIdx(a)) + ")", 12, Ui.MUTE, false);
        info.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 8));
        box.addView(info);

        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8));

        // ---- Título ----
        col.addView(Ui.text(a, "Título bajo tu nombre", 14, 0xFF7FE3D9, true));
        List<View> ts = new ArrayList<View>();
        final List<View> tCells = new ArrayList<View>();
        final List<String> tVals = new ArrayList<String>();
        final String cur = Sync.title(a);
        List<String> tit = new ArrayList<String>();
        tit.add("");
        tit.addAll(Logros.titulos(a));
        for (final String t : tit) {
            TextView c = cell(a, t.isEmpty() ? "Sin título" : t, 13, t.equals(cur));
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Sync.setTitle(a, t);
                    marcar(a, tCells, tVals, t); // 2.69: la ventana se queda abierta hasta que la persona decida salir
                    Ui.refreshCuenta(a);
                }
            });
            ts.add(c);
            tCells.add(c);
            tVals.add(t);
        }
        // 2.90: con tantos logros la lista de títulos es larga: se muestran 50 y un botón despliega el resto
        final int tcols = tv ? 4 : 2, lim = 20; // 2.95: «Ver más» desde el 20
        if (ts.size() <= lim) col.addView(grid(a, ts, tcols));
        else {
            final int pos = col.getChildCount();
            // 2.97: siempre se muestran solo los primeros 20; si el titulo elegido esta mas abajo, se agrega al final para que se vea
            final List<View> visibles = new ArrayList<View>(ts.subList(0, lim));
            int ci = tVals.indexOf(cur);
            if (ci >= lim) visibles.add(ts.get(ci));
            col.addView(grid(a, visibles, tcols));
            final TextView mas = Ui.button(a, "Ver más logros (" + (ts.size() - lim) + ")", false);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.gravity = Gravity.CENTER_HORIZONTAL;
            mp.topMargin = Ui.dp(a, 10);
            mp.bottomMargin = Ui.dp(a, 4);
            col.addView(mas, mp);
            final List<View> todas = ts;
            mas.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    col.removeViewAt(pos + 1);
                    col.removeViewAt(pos);
                    for (View c0 : visibles) {
                        if (c0.getParent() instanceof ViewGroup) ((ViewGroup) c0.getParent()).removeView(c0);
                    }
                    col.addView(grid(a, todas, tcols), pos);
                    todas.get(lim).requestFocus();
                }
            });
        }

        // ---- Avatares de cine (3.14) ----
        final String curAv = Sync.avatar(a);
        final List<View> aCells = new ArrayList<View>();
        final List<String> aVals = new ArrayList<String>();
        TextView ch = Ui.text(a, "Avatares de cine", 14, 0xFF7FE3D9, true);
        ch.setPadding(0, Ui.dp(a, 14), 0, 0);
        col.addView(ch);
        TextView cx = Ui.text(a, "Cada uno se gana con un logro. " + (tv ? "Pulsa OK en" : "Toca") + " uno con candado para ver cuál.", 11, Ui.MUTE, false);
        cx.setPadding(0, 0, 0, Ui.dp(a, 4));
        col.addView(cx);
        List<View> cs = new ArrayList<View>();
        for (final String[] e : Cine.L) {
            final boolean ok = Sync.disponible(a, e[0]);
            TextView c = cell(a, "", 11, ok && e[0].equals(curAv));
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(Cine.fijo(a, e[0], 52));
            sb.append("\n");
            if (!ok) sb.append(Ui.soloIcono(a, R.drawable.ic_nav_lock, 11)).append(" ");
            sb.append(e[2]);
            c.setText(sb);
            c.setMaxLines(3);
            if (!ok) c.setAlpha(0.5f);
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ok) {
                        Toast.makeText(a, e[2] + ": se desbloquea con el logro «" + Logros.nameOf(e[3]) + "»", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Sync.setAvatar(a, e[0]);
                    marcar(a, aCells, aVals, e[0]);
                    Ui.refreshCuenta(a);
                }
            });
            cs.add(c);
            aCells.add(c);
            aVals.add(ok ? e[0] : "🔒");
        }
        col.addView(grid(a, cs, tv ? 5 : 3));

        // ---- Animalitos ----
        TextView ah = Ui.text(a, "Animalito", 14, 0xFF7FE3D9, true);
        ah.setPadding(0, Ui.dp(a, 14), 0, 0);
        col.addView(ah);
        TextView ex = Ui.text(a, "Los de la primera fila se consiguen con logros (con candado = aún bloqueado).", 11, Ui.MUTE, false);
        ex.setPadding(0, 0, 0, Ui.dp(a, 4));
        col.addView(ex);
        List<View> as = new ArrayList<View>();
        for (final String[] e : Sync.exclusivos()) {
            final boolean ok = Sync.disponible(a, e[0]);
            TextView c = cell(a, ok ? e[0] : "🔒", 26, ok && e[0].equals(curAv));
            if (!ok) {
                c.setText(Ui.soloIcono(a, R.drawable.ic_nav_lock, 24));
                c.setAlpha(0.6f);
            }
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!ok) {
                        Toast.makeText(a, "Se desbloquea con el logro «" + Logros.nameOf(e[1]) + "»", Toast.LENGTH_LONG).show();
                        return;
                    }
                    Sync.setAvatar(a, e[0]);
                    marcar(a, aCells, aVals, e[0]);
                    Ui.refreshCuenta(a);
                }
            });
            as.add(c);
            aCells.add(c);
            aVals.add(ok ? e[0] : "🔒");
        }
        for (final String e : Sync.normales()) {
            TextView c = cell(a, e, 26, e.equals(curAv));
            c.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Sync.setAvatar(a, e);
                    marcar(a, aCells, aVals, e);
                    Ui.refreshCuenta(a);
                }
            });
            as.add(c);
            aCells.add(c);
            aVals.add(e);
        }
        col.addView(grid(a, as, tv ? 8 : 6));

        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.addView(col);
        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * (tv ? 0.62f : 0.66f));
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxH));

        TextView close = Ui.button(a, "Cerrar", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        clp.topMargin = Ui.dp(a, 8);
        box.addView(close, clp);

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = Math.min(Ui.dp(a, tv ? 720 : 430), a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 24));
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.7f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.setOnDismissListener(new android.content.DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(android.content.DialogInterface di) {
                if (done != null) done.run();
            }
        });
        d.show();
    }

    /** Resalta solo la opción elegida (sin cerrar la ventana). */
    private static void marcar(Activity a, List<View> cells, List<String> vals, String v) {
        for (int i = 0; i < cells.size(); i++) {
            boolean sel = vals.get(i).equals(v);
            TextView t = (TextView) cells.get(i);
            estilo(a, t, sel);
        }
    }

    private static void estilo(Activity a, TextView t, boolean sel) {
        t.setTextColor(sel ? 0xFFFFFFFF : Ui.TX);
        t.setTypeface(null, sel ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        float r = Ui.dp(a, 12);
        t.setBackground(Ui.states(Ui.shape(0xFF30303F, Ui.RING, Ui.dp(a, 3), r), Ui.shape(sel ? 0x332EC4B6 : Ui.BG3, sel ? Ui.ACC2 : Ui.LINE, Ui.dp(a, sel ? 2 : 1), r)));
    }

    private static TextView cell(Activity a, String label, float sp, boolean sel) {
        TextView t = Ui.text(a, label, sp, sel ? 0xFFFFFFFF : Ui.TX, sel);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setPadding(Ui.dp(a, 6), Ui.dp(a, 8), Ui.dp(a, 6), Ui.dp(a, 8));
        t.setFocusable(true);
        t.setClickable(true);
        estilo(a, t, sel);
        Ui.pop(t, 1.04f, 0f);
        return t;
    }

    private static View grid(Activity a, List<View> cells, int cols) {
        LinearLayout g = new LinearLayout(a);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setPadding(0, Ui.dp(a, 6), 0, 0);
        LinearLayout row = null;
        for (int i = 0; i < cells.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = Ui.dp(a, 6);
                g.addView(row, rp);
            }
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i % cols > 0) cp.leftMargin = Ui.dp(a, 6);
            row.addView(cells.get(i), cp);
        }
        int rest = (cols - cells.size() % cols) % cols;
        for (int i = 0; i < rest; i++) {
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, 1, 1f);
            gp.leftMargin = Ui.dp(a, 6);
            row.addView(new View(a), gp);
        }
        return g;
    }
}

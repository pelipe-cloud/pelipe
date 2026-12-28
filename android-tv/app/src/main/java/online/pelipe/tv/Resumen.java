package online.pelipe.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** 3.05: «TU Pelipe 2026». Sale en el inicio del 15 de diciembre al 10 de enero; en el celular se puede compartir como imagen. */
final class Resumen {
    private Resumen() {
    }

    private static final String[] MES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};

    static void boton(final Activity a, LinearLayout content, LinearLayout pedir) {
        if (!Logros.enResumen()) return;
        JSONObject s = Logros.anual(a);
        if (s == null || s.optLong("ms", 0) < 1800000L) return; // menos de media hora: aún no hay qué contar
        TextView b = Ui.conIcono(Ui.button(a, "TU Pelipe " + s.optInt("y"), false), R.drawable.ic_nav_trophy, Ui.ACC2, 20);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show(a);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (Ui.tv(a)) { // 3.06: en la TV, en la misma línea que «¡Solicítala!»
            b.setTag("pedir"); // «arriba» lleva a «Reproducir», igual que el otro botón
            lp.leftMargin = Ui.dp(a, 14);
            pedir.addView(b, lp);
            return;
        }
        LinearLayout row = new LinearLayout(a);
        row.setPadding(Ui.margin(a), Ui.dp(a, 4), Ui.margin(a), Ui.dp(a, 6));
        row.setClipChildren(false);
        row.setClipToPadding(false);
        row.addView(b, lp);
        content.addView(row);
    }

    private static TextView centro(Activity a, String t, float sp, int color, boolean b) {
        TextView v = Ui.text(a, t, sp, color, b);
        v.setGravity(Gravity.CENTER);
        return v;
    }

    private static void dato(Activity a, LinearLayout fila, long n, String uno, String varios) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER);
        c.addView(centro(a, String.valueOf(n), 26, Ui.ACC2, true));
        c.addView(centro(a, n == 1 ? uno : varios, 12, 0xFFD6D6E2, false));
        fila.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    private static void linea(Activity a, LinearLayout box, String k, String v) {
        LinearLayout f = new LinearLayout(a);
        f.setOrientation(LinearLayout.HORIZONTAL);
        f.setPadding(0, Ui.dp(a, 5), 0, Ui.dp(a, 5));
        f.addView(Ui.text(a, k, 14, Ui.MUTE, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        f.addView(Ui.text(a, v, 14, 0xFFFFFFFF, true));
        box.addView(f);
    }

    static void show(final Activity a) {
        final JSONObject s = Logros.anual(a);
        if (s == null) return;
        final boolean tv = Ui.tv(a);
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        LinearLayout out = new LinearLayout(a);
        out.setOrientation(LinearLayout.VERTICAL);
        out.setClipChildren(false);

        final LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF2A1420, 0xFF12121A, 0xFF0C2624});
        g.setCornerRadius(Ui.dp(a, 18));
        box.setBackground(g);
        box.setPadding(Ui.dp(a, 24), Ui.dp(a, 18), Ui.dp(a, 24), Ui.dp(a, 16));
        box.addView(centro(a, "PELIPE.ONLINE", 14, 0xFFFF5A36, true));
        String nick = Sync.nick(a);
        box.addView(centro(a, (nick == null || nick.isEmpty() ? "Este" : nick + ", este") + " fue tu " + s.optInt("y"), 17, Ui.TX, true));
        box.addView(centro(a, Logros.horas(s.optLong("ms", 0)), tv ? 46 : 52, 0xFFFFFFFF, true));
        box.addView(centro(a, "frente a la pantalla", 13, Ui.MUTE, false));
        LinearLayout f1 = new LinearLayout(a);
        f1.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 10));
        dato(a, f1, s.optLong("mv", 0), "película", "películas");
        dato(a, f1, s.optLong("ep", 0), "episodio", "episodios");
        dato(a, f1, s.optLong("dias", 0), "día", "días");
        dato(a, f1, s.optLong("racha", 0), "día seguido", "días seguidos");
        box.addView(f1);
        if (!s.optString("genero", "").isEmpty()) linea(a, box, "Tu género", s.optString("genero"));
        if (s.optInt("mes", -1) >= 0) linea(a, box, "Tu mes", MES[s.optInt("mes")]);
        if (s.optLong("max", 0) >= 3600000L) linea(a, box, "Tu maratón", Logros.horas(s.optLong("max", 0)) + " en un día");
        linea(a, box, "Tu nivel", Logros.levelName(Logros.levelIdx(a)));
        if (s.optInt("medallas", 0) > 0) linea(a, box, "Logros", s.optInt("medallas") + (s.optInt("medallas") == 1 ? " desbloqueado" : " desbloqueados"));
        out.addView(box);

        LinearLayout bs = new LinearLayout(a);
        bs.setGravity(Gravity.CENTER);
        bs.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 6));
        bs.setClipChildren(false);
        bs.setClipToPadding(false);
        TextView close = Ui.button(a, "Cerrar", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        if (!tv) {
            TextView sh = Ui.button(a, "Compartir", true);
            sh.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    compartir(a, box, s.optInt("y"));
                }
            });
            LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            sp.rightMargin = Ui.dp(a, 10);
            bs.addView(sh, sp);
        }
        bs.addView(close, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        out.addView(bs);

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(out);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = Math.min(Ui.dp(a, tv ? 520 : 420), a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 24));
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.75f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        close.requestFocus();
    }

    private static void compartir(Activity a, View box, int y) {
        try {
            float k = Math.max(1f, 1080f / box.getWidth());
            Bitmap b = Bitmap.createBitmap(Math.round(box.getWidth() * k), Math.round(box.getHeight() * k), Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(b);
            c.drawColor(0xFF0B0B10);
            c.scale(k, k);
            box.draw(c);
            File dir = new File(a.getCacheDir(), "compartir");
            dir.mkdirs();
            File f = new File(dir, "mi-" + y + "-en-pelipe.png");
            FileOutputStream o = new FileOutputStream(f);
            b.compress(Bitmap.CompressFormat.PNG, 100, o);
            o.close();
            Uri u = FileProvider.getUriForFile(a, a.getPackageName() + ".fp", f);
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("image/png");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.putExtra(Intent.EXTRA_TEXT, "Mi " + y + " en Pelipe.online");
            i.setClipData(android.content.ClipData.newRawUri("", u));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            a.startActivity(Intent.createChooser(i, "Compartir"));
        } catch (Throwable e) {
            Toast.makeText(a, "No se pudo crear la imagen.", Toast.LENGTH_SHORT).show();
        }
    }
}

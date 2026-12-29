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
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;

/** 3.05: «TU Pelipe 2026». Sale en el inicio del 15 de diciembre al 2 de enero; en el celular se puede compartir como imagen. */
final class Resumen {
    private Resumen() {
    }

    private static final String[] MES = {"Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre"};

    static void boton(final Activity a, LinearLayout content, LinearLayout pedir) {
        if (!Logros.enResumen()) return;
        JSONObject s = Logros.anual(a);
        if (s == null || s.optLong("ms", 0) < 1800000L) return; // menos de media hora: aún no hay qué contar
        final boolean tv = Ui.tv(a);
        TextView b = Ui.conIcono(Ui.button(a, "TU Pelipe " + s.optInt("y"), false), R.drawable.ic_nav_trophy, ORO, 20);
        b.setTextColor(0xFFFFE9B8);
        int pi = b.getPaddingLeft(), pt = b.getPaddingTop();
        b.setBackground(Ui.states(dorado(a, 0xFF4A3D22, 0xFF2E2718, 3f), dorado(a, 0xFF2A2418, 0xFF1D1A16, 1.5f)));
        b.setPadding(pi, pt, pi, pt);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show(a);
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (tv) { // 3.06: en la TV, en la misma línea que «¡Solicítala!»
            b.setTag("pedir"); // «arriba» lleva a «Reproducir», igual que el otro botón
            lp.leftMargin = Ui.dp(a, 14);
            pedir.addView(b, lp);
            return;
        }
        // 3.07 (celular): los dos botones en la misma línea, mitad y mitad y a dos renglones para que quepan
        View q = pedir.getChildAt(0);
        if (q instanceof TextView) mitad(a, (TextView) q, "¿No la encuentras?", "¡Solicítala!", Ui.ACC2);
        mitad(a, b, "TU Pelipe " + s.optInt("y"), "Mira tu resumen", ORO);
        if (q != null) q.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        bp.leftMargin = Ui.dp(a, 10);
        pedir.setBaselineAligned(false);
        pedir.addView(b, bp);
    }

    private static final int ORO = 0xFFFFD36B;

    /** Fondo oscuro con borde dorado en degradado. */
    private static android.graphics.drawable.Drawable dorado(Activity a, int c1, int c2, float borde) {
        float r = Ui.dp(a, 24);
        int w = Math.max(1, Ui.dp(a, borde));
        GradientDrawable aro = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFFFFF0B8, 0xFFE0A93A, 0xFFFFDF8C, 0xFFB87F1E});
        aro.setCornerRadius(r);
        GradientDrawable in = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{c1 | 0xFF000000, c2 | 0xFF000000});
        in.setCornerRadius(r - w);
        android.graphics.drawable.LayerDrawable l = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{aro, in});
        l.setLayerInset(1, w, w, w, w);
        return l;
    }

    private static void mitad(Activity a, TextView t, String uno, String dos, int color) {
        android.text.SpannableString x = new android.text.SpannableString(uno + "\n" + dos);
        int i = uno.length() + 1;
        x.setSpan(new android.text.style.ForegroundColorSpan(color), i, x.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        x.setSpan(new android.text.style.RelativeSizeSpan(0.88f), i, x.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setSingleLine(false);
        t.setMaxLines(2);
        t.setTextSize(13);
        t.setText(x);
        t.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
    }

    /** Un cono de confeti en la esquina, apuntando hacia adentro. */
    private static void esquina(Activity a, FrameLayout f, int lado, float giro) {
        ImageView v = new ImageView(a);
        v.setImageResource(R.drawable.ic_fiesta);
        v.setRotation(giro);
        int s = Ui.dp(a, 34), m = Ui.dp(a, 9);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(s, s, lado);
        p.setMargins(m, m, m, m);
        f.addView(v, p);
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
        g.setStroke(Ui.dp(a, 1.5f), 0xFFD9A441);
        box.setBackground(g);
        box.setPadding(Ui.dp(a, 24), Ui.dp(a, 18), Ui.dp(a, 24), Ui.dp(a, 42)); // abajo queda sitio para los conos de las esquinas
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
        final FrameLayout tarjeta = new FrameLayout(a);
        tarjeta.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        esquina(a, tarjeta, Gravity.TOP | Gravity.LEFT, 90);
        esquina(a, tarjeta, Gravity.TOP | Gravity.RIGHT, 180);
        esquina(a, tarjeta, Gravity.BOTTOM | Gravity.LEFT, 0);
        esquina(a, tarjeta, Gravity.BOTTOM | Gravity.RIGHT, 270);
        final ConfetiView lluvia = new ConfetiView(a);
        tarjeta.addView(lluvia, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        out.addView(tarjeta);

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
                    lluvia.setVisibility(View.INVISIBLE); // la imagen sale limpia, con los conos de las esquinas
                    compartir(a, tarjeta, s.optInt("y"));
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
            lp.gravity = Gravity.CENTER;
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

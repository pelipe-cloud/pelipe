package online.pelipe.tv;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Pantalla de entrada. 3.23: el logo completo; la P guiña sin parar mientras carga la app, sobre un difuminado turquesa suave. */
final class Splash {
    private Splash() {
    }

    static View view(final Context c, String msg) {
        FrameLayout root = new FrameLayout(c);
        GradientDrawable bg = new GradientDrawable();
        bg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        bg.setGradientRadius(Ui.dp(c, 460));
        bg.setGradientCenter(0.5f, 0.5f);
        bg.setColors(new int[]{0xFF10403C, 0xFF0B1A1D, 0xFF0B0B10});
        root.setBackground(bg);

        final boolean xm = Xmas.on();
        // 3.23: el logo completo; las medidas van en dp (no en sp) para que quepa aunque el teléfono tenga la letra grande
        int alto = Ui.dp(c, Ui.tv(c) ? 84 : 70);
        final LinearLayout p = new LinearLayout(c);
        p.setOrientation(LinearLayout.HORIZONTAL);
        p.setGravity(Gravity.CENTER_VERTICAL);
        p.addView(new LogoP(c).xmas().autoWink(1250, 2200), new LinearLayout.LayoutParams(Math.round(alto * 236f / 288f), xm ? Math.round(alto * 304f / 288f) : alto));
        TextView el = Ui.text(c, "ELIPE", 29, Ui.ACC, true);
        el.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, alto * 0.853f);
        el.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        el.setSingleLine(true);
        el.setPadding(Ui.dp(c, 2), 0, 0, 0);
        p.addView(el);
        root.addView(p, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        p.setAlpha(0f);
        p.setScaleX(0.6f);
        p.setScaleY(0.6f);

        // Solo si hay algo distinto de «Cargando…» que decir
        if (msg != null && !msg.isEmpty() && !msg.startsWith("Cargando")) {
            TextView m = Ui.text(c, msg, 13, Ui.MUTE, false);
            m.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
            mp.bottomMargin = Ui.dp(c, 48);
            root.addView(m, mp);
        }

        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                p.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay(120).setDuration(600).setInterpolator(new OvershootInterpolator(1.4f)).start();
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                p.animate().cancel();
            }
        });
        if (xm) root.addView(Xmas.snowAll(c), new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return root;
    }
}

package online.pelipe.tv;

import android.app.Activity;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import java.util.Calendar;
import java.util.Random;

/** Navidad: luces y nieve sobre el logo de la barra superior. 3.18: apagado desde el 31 de diciembre de 2026; vuelve solo cada año del 20 de noviembre al 31 de diciembre. */
final class Xmas {
    private Xmas() {
    }

    static boolean on() {
        Calendar c = Calendar.getInstance();
        int m = c.get(Calendar.MONTH) + 1, d = c.get(Calendar.DAY_OF_MONTH);
        return c.get(Calendar.YEAR) > 2026 && ((m == 11 && d >= 20) || m == 12);
    }

    /** Envuelve el logo con el cable de luces y la nieve (solo dentro del área del logo). */
    static View wrap(Context a, LinearLayout logoBox) {
        Wrap fl = new Wrap(a);
        fl.setClipChildren(false);
        fl.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        logoBox.setPadding(0, Ui.dp(a, 13), 0, 0);
        fl.addView(logoBox, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        fl.ov = new Overlay(a);
        fl.addView(fl.ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return fl;
    }

    /** Se ajusta al logo y luego le da ese mismo tamaño exacto a las luces/nieve (un solo hijo match_parent no se vuelve a medir solo). */
    static final class Wrap extends FrameLayout {
        View ov;

        Wrap(Context c) {
            super(c);
        }

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, h);
            if (ov != null) {
                ov.measure(View.MeasureSpec.makeMeasureSpec(getMeasuredWidth(), View.MeasureSpec.EXACTLY),
                        View.MeasureSpec.makeMeasureSpec(getMeasuredHeight(), View.MeasureSpec.EXACTLY));
            }
        }
    }

    /** Nieve sobre toda la pantalla (pantalla de carga). */
    static View snowAll(Context c) {
        return new Overlay(c, 2);
    }

    /** Nieve del panel del menú (2.55): cada copo es una vista pequeña que cae con animación del propio sistema
     *  (RenderThread). No se redibuja nada por cuadro ni se usa el hilo principal, así que no da tirones ni con la ficha cargando imágenes.
     *  Puede pausarse (en la ficha, solo corre con el menú abierto). */
    static Flakes snowRail(Context c) {
        return new Flakes(c, 22);
    }

    /** 2.66: nieve que cae un poco sobre el banner del home (solo allí). El menú la oculta mientras está abierto. */
    static Flakes homeSnow = null;

    static Flakes snowHome(Context c) {
        return new Flakes(c, 30);
    }

    static final class Flakes extends FrameLayout {
        private static final float DX = 14f; // deriva lateral máxima (dp) durante la caída
        private final View[] fl;
        private final float[] fx, fv, fph, fdx;
        private final int[] fsz;
        private final Runnable[] again;
        private final android.os.Handler hd = new android.os.Handler(android.os.Looper.getMainLooper());
        private final float dp;
        private boolean anim = true;
        private boolean[] fromStart;

        Flakes(Context c, int n) {
            super(c);
            dp = c.getResources().getDisplayMetrics().density;
            fl = new View[n];
            fx = new float[n];
            fv = new float[n];
            fph = new float[n];
            fdx = new float[n];
            fsz = new int[n];
            again = new Runnable[n];
            fromStart = new boolean[n];
            setFocusable(false);
            setClickable(false);
            setWillNotDraw(true);
            for (int i = 0; i < n; i++) {
                final int k = i;
                Random r = new Random(7919L * (i + 1)); // mismas "semillas" de siempre: la nieve se ve igual
                fx[i] = r.nextFloat();
                fph[i] = r.nextFloat();
                fv[i] = (0.25f + r.nextFloat() * 0.5f) * dp / 45f; // px por ms (igual que antes)
                fdx[i] = (r.nextBoolean() ? 1 : -1) * (4f + r.nextFloat() * (DX - 4f)) * dp;
                fsz[i] = Math.max(2, Math.round((0.8f + r.nextFloat() * 1.1f) * dp * 2f));
                View v = new View(c);
                android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(0xE1FFFFFF);
                v.setBackground(g);
                v.setFocusable(false);
                v.setClickable(false);
                fl[i] = v;
                again[i] = new Runnable() {
                    @Override
                    public void run() {
                        fall(k);
                    }
                };
                addView(v, new FrameLayout.LayoutParams(fsz[i], fsz[i]));
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            for (int i = 0; i < fl.length; i++) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) fl[i].getLayoutParams();
                int x = Math.round(fx[i] * Math.max(0, w - fsz[i]));
                if (lp.leftMargin != x) {
                    lp.leftMargin = x;
                    fl[i].setLayoutParams(lp);
                }
            }
            if (h != oh) restart(); // el alto cambia solo al crear la pantalla
        }

        /** Un copo cae de arriba a abajo en una sola animación lineal (corre en el RenderThread). Al llegar abajo vuelve a empezar. */
        private void fall(int i) {
            hd.removeCallbacks(again[i]);
            int h = getHeight();
            if (!anim || h <= 0 || !isAttachedToWindow()) return;
            View v = fl[i];
            float from, to = h + fsz[i];
            if (!fromStart[i]) { // primera pasada: cada copo parte de una altura distinta
                from = fph[i] * h;
                fromStart[i] = true;
            } else {
                from = -fsz[i];
            }
            long dur = (long) Math.max(1000f, (to - from) / fv[i]);
            v.animate().cancel();
            v.setTranslationY(from);
            v.setTranslationX(0f);
            v.animate().translationY(to).translationX(fdx[i] * (to - from) / (h + fsz[i])).setDuration(dur).setInterpolator(new android.view.animation.LinearInterpolator()).start();
            hd.postDelayed(again[i], dur + 50);
        }

        private void stopAll() {
            for (int i = 0; i < fl.length; i++) {
                hd.removeCallbacks(again[i]);
                fl[i].animate().cancel();
            }
        }

        private void restart() {
            stopAll();
            java.util.Arrays.fill(fromStart, false);
            if (anim) for (int i = 0; i < fl.length; i++) fall(i);
        }

        /** Anima o deja la nieve quieta: la ficha solo la anima con el menú abierto. */
        void setAnim(boolean b) {
            if (anim == b) return;
            anim = b;
            if (b) {
                java.util.Arrays.fill(fromStart, false);
                for (int i = 0; i < fl.length; i++) fall(i);
            } else {
                stopAll();
            }
        }

        @Override
        protected void onVisibilityChanged(View changed, int vis) {
            super.onVisibilityChanged(changed, vis);
            if (changed != this) return;
            if (vis != View.VISIBLE) stopAll();
            else if (anim && getHeight() > 0 && isAttachedToWindow()) restart();
        }

        @Override
        protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (anim && getHeight() > 0) restart();
        }

        @Override
        protected void onDetachedFromWindow() {
            stopAll();
            super.onDetachedFromWindow();
        }

        /** Con la app en segundo plano (u otra pantalla encima) la nieve se detiene. */
        @Override
        protected void onWindowVisibilityChanged(int vis) {
            super.onWindowVisibilityChanged(vis);
            if (vis != View.VISIBLE) stopAll();
            else if (anim && getHeight() > 0) restart();
        }
    }

    static final class Overlay extends View {
        private boolean anim = true;
        private static final int[] COL = {0xFFFF3B3B, 0xFF3BD15F, 0xFFFFD23B, 0xFF3B9BFF, 0xFFFF8A3D};
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path wire = new Path();
        private final float[] fx, fy, fr, fv, fa;
        private final boolean soloNieve;
        private final float dp;

        Overlay(Context c) {
            this(c, 0);
        }

        Overlay(Context c, int modo) {
            super(c);
            soloNieve = modo == 2 || modo == 3;
            int n = modo == 3 ? 28 : soloNieve ? 44 : 18;
            fx = new float[n];
            fy = new float[n];
            fr = new float[n];
            fv = new float[n];
            fa = new float[n];
            dp = c.getResources().getDisplayMetrics().density;
            // Copos con valores fijos (misma "semilla" siempre) y posición según el reloj global:
            // así la nieve y las luces siguen su curso aunque cambies de pestaña/pantalla.
            for (int i = 0; i < n; i++) {
                Random r = new Random(7919L * (i + 1));
                fx[i] = r.nextFloat();
                fy[i] = r.nextFloat();
                fr[i] = (0.8f + r.nextFloat() * 1.1f) * dp;
                fv[i] = (0.25f + r.nextFloat() * 0.5f) * dp / 45f; // px por ms
                fa[i] = r.nextFloat() * 6f;
            }
            setFocusable(false);
            setClickable(false);
        }

        /** Anima o deja la nieve quieta (sin redibujar): la ficha pausa la animación mientras el menú está cerrado. */
        void setAnim(boolean b) {
            anim = b;
            if (b) postInvalidateOnAnimation();
        }

        /** Mide 0 si el padre se ajusta al contenido: así el overlay NO agranda al logo (se ajusta a su tamaño). */
        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            setMeasuredDimension(resolveSize(0, wSpec), resolveSize(0, hSpec));
        }

        @Override
        protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (!soloNieve) luces(cv, w);
            // nieve
            nieve(cv, h);
            if (anim && isAttachedToWindow()) postInvalidateDelayed(soloNieve ? 66 : 45);
        }

        private void luces(Canvas cv, int w) {
            // cable
            float y0 = 3 * dp, sag = 8 * dp;
            wire.reset();
            wire.moveTo(0, y0);
            wire.quadTo(w / 2f, y0 + sag * 2f, w, y0);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * dp);
            p.setColor(0xFF1F4A2C);
            cv.drawPath(wire, p);
            p.setStyle(Paint.Style.FILL);
            // bombillos que parpadean
            int n = Math.max(5, Math.round(w / (14 * dp)));
            double t = System.currentTimeMillis() / 1000.0;
            for (int i = 0; i <= n; i++) {
                float k = i / (float) n;
                float x = k * w;
                float y = (1 - k) * (1 - k) * y0 + 2 * (1 - k) * k * (y0 + sag * 2f) + k * k * y0;
                float al = (float) (0.65 + 0.35 * Math.sin(t * 3.4 + i * 1.7));
                int c = COL[i % 5];
                p.setColor(c);
                p.setAlpha((int) (60 * al));
                cv.drawCircle(x, y + 4.5f * dp, 4.6f * dp, p);
                p.setColor(c);
                p.setAlpha((int) (255 * al));
                cv.drawOval(x - 1.8f * dp, y + 2f * dp, x + 1.8f * dp, y + 6.6f * dp, p);
            }
        }

        private void nieve(Canvas cv, int h) {
            p.setColor(0xFFFFFFFF);
            p.setAlpha(225);
            long t = System.currentTimeMillis();
            float span = h + 6 * dp;
            int w = getWidth();
            for (int i = 0; i < fx.length; i++) {
                float y = (fy[i] * span + (t % 3600000L) * fv[i]) % span - 3 * dp;
                float xx = fx[i] * w + (float) Math.sin(fa[i] + t * 0.00065) * 5 * dp;
                cv.drawCircle(xx, y, fr[i], p);
            }
        }
    }
}

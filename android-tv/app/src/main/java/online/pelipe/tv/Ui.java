package online.pelipe.tv;

import android.app.Activity;
import android.app.UiModeManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.os.Build;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.bumptech.glide.Glide;

import org.json.JSONObject;

import java.util.List;

/** Piezas de interfaz hechas en código: botones, tarjetas, filas y barra superior. Todo se maneja con el control remoto. */
final class Ui {
    static final int BG = 0xFF0B0B10, BG2 = 0xFF14141C, BG3 = 0xFF1D1D28, LINE = 0xFF2A2A38,
            TX = 0xFFF2F2F7, MUTE = 0xFF9A9AB0, ACC = 0xFFFF5A36, ACC2 = 0xFF2EC4B6, RING = 0xFF2EC4B6; // 2.66: naranja = principal (logo, Reproducir, progreso); turquesa = secundario (foco, seleccion, etiquetas)

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    /** 2.84 (TV): etiqueta flotante pequeña junto a un botón mientras tiene el foco. El texto se pide al mostrarla (puede cambiar). */
    interface Txt { String get(); }

    private static android.widget.PopupWindow tipPop;

    static void tipCerrar() {
        try {
            if (tipPop != null) tipPop.dismiss();
        } catch (Throwable ignored) {
        }
        tipPop = null;
    }

    static void tip(final View v, final boolean arriba, final Txt txt) {
        final View.OnFocusChangeListener prev = v.getOnFocusChangeListener();
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(final View x, boolean has) {
                if (prev != null) prev.onFocusChange(x, has);
                tipCerrar();
                if (!has || !tv(x.getContext())) return;
                x.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            if (!x.isFocused() || !x.isShown() || !x.isAttachedToWindow()) return;
                            String t = txt.get();
                            if (t == null || t.isEmpty()) return;
                            tipCerrar();
                            Context c = x.getContext();
                            TextView tv = text(c, t, 14, 0xFFFFFFFF, true);
                            tv.setPadding(dp(c, 12), dp(c, 6), dp(c, 12), dp(c, 6));
                            tv.setBackground(shape(0xEE20202C, LINE, dp(c, 1), dp(c, 10)));
                            android.widget.PopupWindow pw = new android.widget.PopupWindow(tv, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false);
                            pw.setTouchable(false);
                            pw.setOutsideTouchable(false);
                            tv.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
                            int tw = tv.getMeasuredWidth(), th = tv.getMeasuredHeight();
                            int xo = (x.getWidth() - tw) / 2;
                            int yo = arriba ? -(x.getHeight() + th + dp(c, 8)) : dp(c, 8);
                            pw.showAsDropDown(x, xo, yo);
                            tipPop = pw;
                        } catch (Throwable ignored) {
                        }
                    }
                }, 120);
            }
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View x) {
            }

            @Override
            public void onViewDetachedFromWindow(View x) {
                tipCerrar();
            }
        });
    }

    static boolean tv(Context c) {
        UiModeManager m = (UiModeManager) c.getSystemService(Context.UI_MODE_SERVICE);
        boolean t = m != null && m.getCurrentModeType() == Configuration.UI_MODE_TYPE_TELEVISION;
        return t || !c.getPackageManager().hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN);
    }

    /** Margen lateral: más grande en TV (zona segura de la pantalla). */
    static int margin(Context c) {
        return dp(c, tv(c) ? 48 : 16);
    }

    static int cardW(Context c) {
        return dp(c, tv(c) ? 150 : 112);
    }

    static GradientDrawable shape(int fill, int stroke, int strokeW, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        if (strokeW > 0) g.setStroke(strokeW, stroke);
        return g;
    }

    /** Relleno con degradado (menos plano): c1 → c2 en la dirección dada. */
    static GradientDrawable grad(int c1, int c2, GradientDrawable.Orientation o, int stroke, int strokeW, float radiusPx) {
        GradientDrawable g = new GradientDrawable(o, new int[]{c1, c2});
        g.setCornerRadius(radiusPx);
        if (strokeW > 0) g.setStroke(strokeW, stroke);
        return g;
    }

    static StateListDrawable states(Drawable focused, Drawable normal) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, focused);
        s.addState(new int[]{android.R.attr.state_pressed}, focused);
        s.addState(new int[]{}, normal);
        return s;
    }

    /** Quita el recuadro blanco que Android dibuja por defecto sobre lo enfocado (se veía como un borde al lado). */
    static void plain(View v) {
        if (Build.VERSION.SDK_INT >= 26) v.setDefaultFocusHighlightEnabled(false);
    }

    static TextView text(Context c, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    /** Hace que la vista crezca un poco al recibir el foco del control remoto. */
    /** Entrada suave tipo Netflix: sube 22 dp y aparece, escalonado por posición. */
    static void rise(View v, int i) {
        v.setAlpha(0f);
        v.setTranslationY(dp(v.getContext(), 16));
        v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i, 7) * 45L).setDuration(280)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
    }

    /** Entrada de una fila del inicio: se desliza desde la derecha y aparece. */
    static void slideIn(View v, int i) {
        v.setAlpha(0f);
        v.setTranslationX(dp(v.getContext(), 28));
        v.animate().alpha(1f).translationX(0f).setStartDelay(Math.min(i, 7) * 45L).setDuration(290)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
    }

    /** 2.67: al crecer con el foco, ningún contenedor padre debe recortar el aro (se veía cortado en episodios, avatar y chips). */
    static String selKey = "inicio";

    /** Quita emojis (en TV los títulos y categorías van minimalistas). */
    static String sinEmoji(String t) {
        if (t == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i);
            i += Character.charCount(cp);
            boolean emo = (cp >= 0x1F000 && !(cp >= 0x1F1E6 && cp <= 0x1F1FF)) || (cp >= 0x2600 && cp <= 0x27BF) || (cp >= 0x2B00 && cp <= 0x2BFF) || cp == 0x200D || cp == 0xFE0F || cp == 0x20E3 || cp == 0x2122 || (cp >= 0x2300 && cp <= 0x23FF);
            if (!emo) sb.appendCodePoint(cp);
        }
        return sb.toString().replaceAll("\\s+", " ").trim();
    }

    /** 3.10: espera máxima por imagen (ms). Lo normal de Glide son 2,5 s: con el internet ocupado se rendía y la tarjeta quedaba vacía. */
    static final int ESPERA = 15000;

    /** 3.10: las portadas y fondos de TMDB se piden en un tamaño cercano al de la tarjeta (w = ancho en píxeles), no en el grande. */
    static String liviana(String url, int w) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(https://image\\.tmdb\\.org/t/p/)(w(\\d+)|original)(/.+)$").matcher(url == null ? "" : url);
        if (!m.matches()) return url;
        int hoy = m.group(3) == null ? 9999 : Integer.parseInt(m.group(3));
        for (int t : new int[]{185, 342, 500, 780}) if (t * 1.12f >= w) return t < hoy ? m.group(1) + "w" + t + m.group(4) : url;
        return url;
    }

    /**
     * 2.70 (TV): manejo de las flechas para que el menú lateral solo se abra con «izquierda»:
     *  - izquierda desde el contenido: va directo a la opción actual del menú (sin «rastro» saltando por las demás);
     *  - arriba/abajo: si el sistema elegiría una opción del menú, se busca la vista más cercana del contenido (antes los dos primeros
     *    títulos de una fila no podían subir y a veces se abría el menú sin querer).
     */
    static boolean noSaltarAlMenu(final Activity a, android.view.KeyEvent e) {
        return noSaltarAlMenu0(a, e);
    }

    private static boolean noSaltarAlMenu0(Activity a, android.view.KeyEvent e) {
        if (e == null || !tv(a) || e.getAction() != android.view.KeyEvent.ACTION_DOWN) return false;
        int c = e.getKeyCode();
        if (c == android.view.KeyEvent.KEYCODE_DPAD_RIGHT && a instanceof MainActivity) {
            // 2.82: al final de una fila del inicio «derecha» no hace nada (que no salte a otra fila)
            View fr = a.getCurrentFocus();
            if (fr != null && !esTab(fr) && filaDe(fr) != null) {
                View nr = fr.focusSearch(View.FOCUS_RIGHT);
                if (nr == null || filaDe(nr) != filaDe(fr)) return true;
                return false;
            }
            // 3.13: portada → «¡Solicítala!» → «TU Pelipe» → primera tarjeta de la fila de abajo, siempre en ese orden
            View hp = fr == null || esTab(fr) ? null : fr.getRootView().findViewWithTag("heroplay");
            boolean portada = hp != null && fr.getParent() == hp.getParent(), pide = fr != null && "pedir".equals(fr.getTag());
            if (!portada && !pide) { // p. ej. «Calendario de estrenos»: a su derecha no hay nada
                View nx = fr == null || esTab(fr) ? null : fr.focusSearch(View.FOCUS_RIGHT);
                return fr != null && !esTab(fr) && (nx == null || nx.getParent() != fr.getParent());
            }
            ViewGroup linea = (ViewGroup) fr.getParent();
            for (int i = linea.indexOfChild(fr) + 1; i < linea.getChildCount(); i++) {
                View sg = linea.getChildAt(i);
                if (sg.isShown() && sg.isFocusable()) {
                    sg.requestFocus();
                    return true;
                }
            }
            if (e.getRepeatCount() > 0) return true; // manteniéndola, se detiene al final de cada línea
            View ped = portada ? fr.getRootView().findViewWithTag("pedir") : null;
            if (ped != null && ped.isShown() && ped.requestFocus()) return true;
            ((MainActivity) a).primeraTarjeta(null);
            return true;
        }
        boolean up = c == android.view.KeyEvent.KEYCODE_DPAD_UP, down = c == android.view.KeyEvent.KEYCODE_DPAD_DOWN, left = c == android.view.KeyEvent.KEYCODE_DPAD_LEFT;
        if (!up && !down && !left) return false;
        View f = a.getCurrentFocus();
        if (f == null || esTab(f)) return false;
        if (left && "pedir".equals(f.getTag())) { // 3.07: de «TU Pelipe» a «¡Solicítala!» y de ahí siempre a «Inicio» en el menú
            ViewGroup pr = f.getParent() instanceof ViewGroup ? (ViewGroup) f.getParent() : null;
            View ant = pr == null || pr.indexOfChild(f) < 1 ? null : pr.getChildAt(pr.indexOfChild(f) - 1);
            if (ant != null && ant.isShown() && ant.requestFocus()) return true;
            if (irAlMenu(a, f)) return true;
        }
        if ((up || down) && filaVertical(f, down)) return true;
        // 2.78: «arriba» desde «¿No encuentras…?» va a «Reproducir» de la portada (no a «Ver tráiler»)
        if (up && "pedir".equals(f.getTag())) {
            View hp = f.getRootView().findViewWithTag("heroplay");
            if (hp != null && hp.isShown() && hp.requestFocus()) return true;
        }
        // 2.76: viniendo de fuera de una fila (portada, «¿No encuentras…?», etc.) siempre se entra a la PRIMERA tarjeta de la fila
        if ((up || down) && filaDe(f) == null) {
            View n0 = f.focusSearch(up ? View.FOCUS_UP : View.FOCUS_DOWN);
            ViewGroup in0 = n0 == null ? null : filaDe(n0);
            if (in0 != null) {
                View first = primeroFoco(in0);
                if (first != null) {
                    if (in0.getParent() instanceof HorizontalScrollView) ((HorizontalScrollView) in0.getParent()).scrollTo(0, 0);
                    first.requestFocus();
                    final View fst = first;
                    fst.postDelayed(new Runnable() {
                        @Override
                        public void run() {
                            View cur = fst.getRootView().findFocus();
                            ViewGroup mismaFila = cur == null ? null : filaDe(cur);
                            if (cur != fst && mismaFila != null && mismaFila == filaDe(fst)) {
                                if (mismaFila.getParent() instanceof HorizontalScrollView) ((HorizontalScrollView) mismaFila.getParent()).scrollTo(0, 0);
                                fst.requestFocus();
                            }
                        }
                    }, 120);
                    return true;
                }
            }
        }
        View n = f.focusSearch(up ? View.FOCUS_UP : down ? View.FOCUS_DOWN : View.FOCUS_LEFT);
        if (!esTab(n) && !(left && n == null)) return false; // 2.77: sin nada a la izquierda también se abre el menú
        if (left) {
            return irAlMenu(a, f);
        }
        View alt = vecino(f, up);
        if (alt != null) alt.requestFocus();
        return true;
    }

    /** Pone el foco en la opción del menú de la pantalla actual. selKey es global y al volver de otra sección quedaba con la anterior: en el inicio manda «inicio». */
    private static boolean irAlMenu(Activity a, View f) {
        View cur = f.getRootView().findViewWithTag("tab:" + (a instanceof MainActivity ? "inicio" : selKey));
        if (cur == null) return false;
        cur.setFocusable(true);
        return cur.requestFocus();
    }

    /**
     * 2.73: arriba/abajo entre filas de tarjetas siempre cae en la PRIMERA tarjeta de la fila vecina (antes caía en la 2.ª o 3.ª según
     * lo desplazada que estuviera) y la fila que se deja vuelve a su inicio, para que todo quede alineado.
     */
    /** La primera vista enfocable de una fila (la tarjeta enfocable va dentro de un contenedor, por eso se busca entre los descendientes). */
    private static View primeroFoco(ViewGroup in) {
        for (int k = 0; k < in.getChildCount(); k++) {
            View ch = in.getChildAt(k);
            if (ch.getVisibility() != View.VISIBLE) continue;
            if (ch.isFocusable()) return ch;
            java.util.ArrayList<View> fl = new java.util.ArrayList<View>();
            ch.addFocusables(fl, View.FOCUS_DOWN);
            for (View v : fl) if (v.isFocusable() && v.isShown()) return v;
        }
        return null;
    }

    /** El contenedor de tarjetas de una fila (LinearLayout dentro de un HorizontalScrollView) al que pertenece la vista, o null. */
    private static ViewGroup filaDe(View v) {
        View c = v;
        while (c != null && c.getParent() instanceof View) {
            View pr = (View) c.getParent();
            if (pr instanceof LinearLayout && pr.getParent() instanceof HorizontalScrollView) return (ViewGroup) pr;
            c = pr;
        }
        return null;
    }

    private static void old2(final HorizontalScrollView h) {
        h.post(new Runnable() {
            @Override
            public void run() {
                h.smoothScrollTo(0, 0);
            }
        });
    }

    private static boolean filaVertical(View f, boolean down) {
        View c = f;
        while (c != null && c.getParent() instanceof View) {
            View pr = (View) c.getParent();
            if (pr instanceof LinearLayout && pr.getParent() instanceof HorizontalScrollView) break;
            c = pr;
        }
        if (c == null || !(c.getParent() instanceof LinearLayout) || !(c.getParent().getParent() instanceof HorizontalScrollView)) return false;
        HorizontalScrollView hs = (HorizontalScrollView) c.getParent().getParent();
        if (!(hs.getParent() instanceof LinearLayout)) return false;
        View box = (View) hs.getParent();
        if (!(box.getParent() instanceof LinearLayout)) return false;
        LinearLayout content = (LinearLayout) box.getParent();
        int i = content.indexOfChild(box) + (down ? 1 : -1);
        if (i < 0 || i >= content.getChildCount()) return false;
        View nx = content.getChildAt(i);
        if (!(nx instanceof LinearLayout) || ((LinearLayout) nx).getChildCount() < 2 || !(((LinearLayout) nx).getChildAt(1) instanceof HorizontalScrollView)) {
            // 2.77: lo que sigue no es una fila (portada, «¿No encuentras…?»): se va al primer elemento enfocable de ese bloque, en orden
            for (int j = i; j >= 0 && j < content.getChildCount(); j += (down ? 1 : -1)) {
                View b = content.getChildAt(j);
                if (b.getVisibility() != View.VISIBLE) continue;
                if (b instanceof LinearLayout && ((LinearLayout) b).getChildCount() >= 2 && ((LinearLayout) b).getChildAt(1) instanceof HorizontalScrollView) return false;
                java.util.ArrayList<View> fl = new java.util.ArrayList<View>();
                b.addFocusables(fl, View.FOCUS_DOWN);
                for (View cand : fl) {
                    if (cand.isShown() && cand.isFocusable() && !esTab(cand)) {
                        old2(hs);
                        cand.requestFocus();
                        return true;
                    }
                }
            }
            return false;
        }
        HorizontalScrollView hs2 = (HorizontalScrollView) ((LinearLayout) nx).getChildAt(1);
        if (hs2.getChildCount() == 0 || !(hs2.getChildAt(0) instanceof ViewGroup)) return false;
        ViewGroup in2 = (ViewGroup) hs2.getChildAt(0);
        View tgt = primeroFoco(in2);
        if (tgt == null) return false;
        hs2.scrollTo(0, 0);
        tgt.requestFocus();
        final HorizontalScrollView old = hs;
        old.post(new Runnable() {
            @Override
            public void run() {
                old.smoothScrollTo(0, 0);
            }
        });
        return true;
    }

    /** La vista enfocable más cercana por encima (o por debajo) de f, sin contar el menú. */
    private static View vecino(View f, boolean up) {
        java.util.ArrayList<View> l = new java.util.ArrayList<View>();
        f.getRootView().addFocusables(l, up ? View.FOCUS_UP : View.FOCUS_DOWN);
        int[] a = new int[2];
        f.getLocationOnScreen(a);
        int fl = a[0], ft = a[1], fr = a[0] + f.getWidth(), fb = a[1] + f.getHeight(), fcy = (ft + fb) / 2;
        View best = null;
        long bs = Long.MAX_VALUE;
        for (View v : l) {
            if (v == f || esTab(v) || !v.isShown() || v.getWidth() == 0) continue;
            int[] b = new int[2];
            v.getLocationOnScreen(b);
            int vl = b[0], vt = b[1], vr = b[0] + v.getWidth(), vb = b[1] + v.getHeight(), vcy = (vt + vb) / 2;
            if (up ? !(vcy < fcy && vb <= fcy) : !(vcy > fcy && vt >= fcy)) continue;
            long gap = up ? Math.max(0, ft - vb) : Math.max(0, vt - fb);
            long dx = vr < fl ? fl - vr : vl > fr ? vl - fr : 0;
            long sc = gap + dx * 3;
            if (sc < bs) {
                bs = sc;
                best = v;
            }
        }
        return best;
    }

    private static boolean isTabView(View v) {
        return esTab(v);
    }

    static boolean esTab(View v) {
        return v != null && v.getTag() instanceof String && ((String) v.getTag()).startsWith("tab:");
    }

    static void unclip(View v) {
        for (android.view.ViewParent p = v.getParent(); p instanceof ViewGroup; p = p.getParent()) {
            ViewGroup g = (ViewGroup) p;
            // El recorte por relleno (padding) era lo que cortaba el aro.
            // Al llegar a un contenedor con scroll se PARA: lo que hay por encima debe seguir recortando al scroll en su borde
            // (si no, al desplazar el contenido se dibuja encima de la barra superior y de los títulos).
            boolean scroll = g instanceof android.widget.ScrollView || g instanceof android.widget.HorizontalScrollView
                    || g instanceof android.widget.AbsListView || g.getClass().getName().contains("RecyclerView");
            if (scroll) {
                if (g.getClipToPadding()) g.setClipToPadding(false);
                break;
            }
            if (g.getClipToPadding()) g.setClipToPadding(false);
            // Si un hijo directo de este contenedor es una lista con scroll, NO se le quita el recorte:
            // es el que impide que la lista se dibuje encima de la barra superior / encabezado al desplazar.
            if (g.getClipChildren() && !tieneScroll(g)) g.setClipChildren(false);
        }
    }

    private static boolean esScroll(View v) {
        return v instanceof android.widget.ScrollView || v instanceof android.widget.HorizontalScrollView
                || v instanceof android.widget.AbsListView || v.getClass().getName().contains("RecyclerView");
    }

    private static boolean tieneScroll(ViewGroup g) {
        for (int i = 0; i < g.getChildCount(); i++) if (esScroll(g.getChildAt(i))) return true;
        return false;
    }

    static void pop(View v, final float scale, final float lift) {
        plain(v);
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View x) {
                unclip(x);
            }

            @Override
            public void onViewDetachedFromWindow(View x) {
            }
        });
        if (v.isAttachedToWindow()) unclip(v);
        v.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View x, boolean f) {
                if (f) unclip(x);
                // Rebote suave al enfocar (con el control remoto) y al soltar
                x.animate().scaleX(f ? scale : 1f).scaleY(f ? scale : 1f).translationZ(f ? lift : 0f).setDuration(f ? 150 : 100)
                        .setInterpolator(f ? new android.view.animation.OvershootInterpolator(0.7f) : new android.view.animation.DecelerateInterpolator()).start();
            }
        });
        // Al tocar (celular) se hunde un poco y vuelve con rebote
        final float rest = scale;
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View x, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    x.animate().scaleX(0.94f).scaleY(0.94f).setDuration(80).start();
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    float s = x.isFocused() ? rest : 1f;
                    x.animate().scaleX(s).scaleY(s).setDuration(220).setInterpolator(new android.view.animation.OvershootInterpolator(1.6f)).start();
                }
                return false;
            }
        });
    }

    /** Animación breve del botón "me gusta": rebote con giro al marcarlo, encogida suave al quitarlo. */
    static void likePop(final View v, boolean liked) {
        final float rest = v.isFocused() ? 1.07f : 1f;
        v.animate().cancel();
        if (liked) {
            v.setRotation(0f);
            v.animate().scaleX(1.35f).scaleY(1.35f).rotation(-16f).setDuration(110)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator())
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            v.animate().scaleX(rest).scaleY(rest).rotation(0f).setDuration(320)
                                    .setInterpolator(new android.view.animation.OvershootInterpolator(2.4f)).start();
                        }
                    }).start();
        } else {
            v.animate().scaleX(0.82f).scaleY(0.82f).setDuration(90)
                    .withEndAction(new Runnable() {
                        @Override
                        public void run() {
                            v.animate().scaleX(rest).scaleY(rest).setDuration(220)
                                    .setInterpolator(new android.view.animation.OvershootInterpolator(2f)).start();
                        }
                    }).start();
        }
    }

    static TextView button(Context c, String label, boolean primary) {
        TextView t = text(c, sinEmoji(label), 16, primary ? 0xFFFFFFFF : TX, true);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(c, 22), dp(c, 12), dp(c, 22), dp(c, 12));
        t.setFocusable(true);
        t.setClickable(true);
        float r = dp(c, 24);
        GradientDrawable.Orientation lr = GradientDrawable.Orientation.LEFT_RIGHT, tb = GradientDrawable.Orientation.TOP_BOTTOM;
        // 2.99: el boton principal usa la misma base que «Leer todo» (ya no es naranja); solo el texto en blanco y negrita lo distingue
        Drawable normal = grad(0xFF272736, BG3, tb, LINE, dp(c, 1), r);
        Drawable focus = grad(0xFF3C3C52, 0xFF2A2A3A, tb, RING, dp(c, 3), r);
        t.setBackground(states(focus, normal));
        t.setElevation(dp(c, 3));
        pop(t, 1.05f, dp(c, 6));
        return t;
    }

    // ---- 3.05: iconos de línea, los mismos del menú izquierdo, en lugar de emojis ----
    private static Drawable icono(Context c, int res, int color, int dps) {
        Drawable d = androidx.appcompat.content.res.AppCompatResources.getDrawable(c, res);
        if (d == null) return null;
        d = androidx.core.graphics.drawable.DrawableCompat.wrap(d).mutate();
        androidx.core.graphics.drawable.DrawableCompat.setTint(d, color);
        d.setBounds(0, 0, dp(c, dps), dp(c, dps));
        return d;
    }

    /** Pone un icono a la izquierda del texto. */
    static TextView conIcono(TextView t, int res, int color, int dps) {
        Drawable d = icono(t.getContext(), res, color, dps);
        t.setCompoundDrawables(d, null, null, null);
        t.setCompoundDrawablePadding(dp(t.getContext(), 8));
        return t;
    }

    /** Texto que solo es un icono (para los botones redondos, que son TextView). */
    static CharSequence soloIcono(Context c, int res, int dps) {
        Drawable d = icono(c, res, TX, dps);
        if (d == null) return "";
        android.text.SpannableString s = new android.text.SpannableString("i");
        s.setSpan(new android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_BOTTOM), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    /** 3.06: el triángulo de reproducir dibujado, seguido del texto. El carácter «▶» algunos celulares lo cambian por un emoji de color. */
    static CharSequence conPlay(Context c, String label, int color, int dps) {
        final Drawable d = icono(c, R.drawable.ic_pl_play, color, dps);
        if (d == null) return label;
        android.text.SpannableString s = new android.text.SpannableString("\u00A0" + (label.isEmpty() ? "" : "  " + label));
        s.setSpan(new android.text.style.ReplacementSpan() {
            @Override
            public int getSize(android.graphics.Paint p, CharSequence t, int a, int b, android.graphics.Paint.FontMetricsInt fm) {
                if (fm != null) p.getFontMetricsInt(fm);
                return d.getBounds().width();
            }

            @Override
            public void draw(android.graphics.Canvas cv, CharSequence t, int a, int b, float x, int top, int y, int bottom, android.graphics.Paint p) {
                android.graphics.Paint.FontMetricsInt fm = p.getFontMetricsInt();
                cv.save();
                cv.translate(x, y + (fm.ascent + fm.descent) / 2f - d.getBounds().height() / 2f); // centrado con las letras
                d.draw(cv);
                cv.restore();
            }
        }, 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }

    /** Icono junto al título de una fila hecha con row(). */
    static View filaConIcono(View fila, int res) {
        if (fila instanceof ViewGroup && ((ViewGroup) fila).getChildAt(0) instanceof TextView) conIcono((TextView) ((ViewGroup) fila).getChildAt(0), res, ACC2, 20);
        return fila;
    }

    /** Botón redondo con solo un ícono (estilo Netflix): "me gusta". active = ya marcado. */
    static TextView roundButton(Context c, String icon, boolean active) {
        TextView t = text(c, icon, 20, TX, true);
        t.setIncludeFontPadding(false);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        int d = dp(c, 48);
        t.setMinWidth(d);
        t.setMinHeight(d);
        t.setPadding(0, 0, 0, 0);
        t.setFocusable(true);
        t.setClickable(true);
        styleRound(t, active);
        pop(t, 1.07f, 0f);
        return t;
    }

    static void styleRound(TextView t, boolean active) {
        Context c = t.getContext();
        float r = dp(c, 24);
        Drawable normal = active ? shape(0xFF1B7F78, 0, 0, r) : shape(BG3, LINE, dp(c, 1), r);
        Drawable focus = shape(active ? 0xFF1B7F78 : 0xFF30303F, RING, dp(c, 3), r);
        t.setBackground(states(focus, normal));
    }

    /** Botón pequeño tipo "chip" (idioma, temporada, género). */
    static TextView chip(Context c, String label, boolean selected) {
        label = sinEmoji(label); // 3.05: sin emojis tampoco en el celular
        TextView t = text(c, label, 14, selected ? 0xFFFFFFFF : TX, selected);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));
        t.setFocusable(true);
        t.setClickable(true);
        float r = dp(c, 20);
        GradientDrawable.Orientation lr = GradientDrawable.Orientation.LEFT_RIGHT, tb = GradientDrawable.Orientation.TOP_BOTTOM;
        Drawable normal = selected ? grad(0xFF1B7F78, 0xFF23A89D, lr, 0, 0, r) : grad(0xFF272736, BG3, tb, LINE, dp(c, 1), r);
        Drawable focus = selected ? grad(0xFF1B7F78, 0xFF23A89D, lr, 0xFFFFFFFF, dp(c, 3), r) : grad(0xFF3C3C52, 0xFF2A2A3A, tb, RING, dp(c, 3), r);
        t.setBackground(states(focus, normal));
        pop(t, 1.03f, dp(c, 4));
        return t;
    }

    static LinearLayout.LayoutParams lp(int w, int h) {
        return new LinearLayout.LayoutParams(w, h);
    }

    /* ---------------- barra superior ---------------- */

    private static final String[][] NAV = {{"inicio", "🏠", "Inicio"}, {"peliculas", "🎬", "Películas"}, {"series", "📺", "Series"}, {"lista", "🔖", "Mis cosas"}, {"buscar", "🔍", "Buscar"}};

    private static int navIcon(String key) {
        if (key.equals("lista")) return R.drawable.ic_nav_bookmark;
        if (key.equals("buscar")) return R.drawable.ic_nav_search;
        if (key.equals("inicio")) return R.drawable.ic_nav_home;
        if (key.equals("peliculas")) return R.drawable.ic_nav_movie;
        if (key.equals("series")) return R.drawable.ic_nav_tv;
        if (key.equals("logros")) return R.drawable.ic_nav_trophy;
        return R.drawable.ic_nav_settings;
    }

    /** 2.67: iconos del menú que cambian de color al enfocarlos */
    /** Acción de una opción del menú (inicio, películas, series, lista, buscar, cuenta). */
    static void go(Activity a, String sel, String key) {
        if (key.equals("perfil")) {
            Perfiles.elegir(a, false, false, Perfiles.reiniciar(a));
            return;
        }
        if (key.equals("cuenta")) {
            Cuenta.show(a);
            return;
        }
        if (key.equals("logros")) {
            Logros.show(a);
            return;
        }
        if (key.equals(sel) && !(a instanceof DetailActivity)) {
            // 2.70: tocar la opción en la que ya estás cierra el menú y deja el cursor en el contenido (antes no pasaba nada)
            if (railClose != null) railClose.run();
            if (a instanceof MainActivity && key.equals("inicio")) { ((MainActivity) a).irArriba(); return; } // 2.84: Inicio sube al banner y deja el cursor en «Reproducir»
            if (a instanceof BrowseActivity && !key.equals("buscar")) ((BrowseActivity) a).focusFirst(0);
            else enfocarContenido(a);
            return;
        }
        Intent i;
        if (key.equals("inicio")) {
            i = new Intent(a, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        } else {
            i = new Intent(a, BrowseActivity.class);
            i.putExtra("mode", key);
        }
        if (tv(a) && railClose != null) railClose.run(); // 2.69: el menú se cierra antes de cambiar de pantalla (no queda abierto «detrás»)
        a.startActivity(i);
        a.overridePendingTransition(R.anim.nav_in, R.anim.nav_out);
        if (a instanceof DetailActivity && key.equals("inicio")) a.finish(); // 2.69: desde una ficha, Inicio cierra la ficha
        if (a instanceof BrowseActivity) {
            a.finish();
            a.overridePendingTransition(R.anim.nav_in, R.anim.nav_out);
        }
    }

    /** Cursor al primer elemento del contenido (arriba a la izquierda), fuera del menú. */
    static void enfocarContenido(Activity a) {
        View root = a.getWindow().getDecorView();
        java.util.ArrayList<View> l = new java.util.ArrayList<View>();
        root.addFocusables(l, View.FOCUS_DOWN);
        View best = null;
        long bs = Long.MAX_VALUE;
        for (View v : l) {
            if (esTab(v) || !v.isShown() || v.getWidth() == 0) continue;
            int[] b = new int[2];
            v.getLocationOnScreen(b);
            if (b[1] < 0) continue;
            long sc = (long) b[1] * 10000 + b[0];
            if (sc < bs) {
                bs = sc;
                best = v;
            }
        }
        if (best != null) best.requestFocus();
    }

    /**
     * 3.25: la P y «ELIPE» apoyadas en la misma línea, con espacio parejo entre todas las letras (antes la P colgaba por debajo). lh = alto de la P en píxeles; prop = tamaño de la letra respecto
     * a ese alto. La letra va en píxeles, no en sp: así el logo no se desarma si el teléfono tiene la letra grande.
     */
    static LinearLayout nombre(Context c, LogoP mark, int lh, float prop, TextView[] textOut) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.TOP); // con TOP, LinearLayout alinea por la línea base (la de LogoP es su borde de abajo)
        box.setBaselineAligned(true);
        // En Navidad la vista es un poco más alta para que quepa el gorrito de nieve de la P
        box.addView(mark, new LinearLayout.LayoutParams(Math.round(lh * 236f / 288f), Xmas.on() ? Math.round(lh * 304f / 288f) : lh));
        TextView t = text(c, "ELIPE", 20, ACC2, true);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, lh * prop);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.leftMargin = Math.round(lh * 0.031f); // con el margen propio de la E queda el mismo espacio que entre las demás letras
        p.bottomMargin = -t.getPaint().getFontMetricsInt().descent; // el espacio vacío bajo la letra no cuenta: el logo queda centrado donde va
        box.addView(t, p);
        if (textOut != null) textOut[0] = t;
        return box;
    }

    /** Logo "P" con su play + "ELIPE" (con luces y nieve en Navidad). Devuelve la vista y el texto "ELIPE" por si se oculta. */
    private static View logoView(Activity a, int lh, float textSp, TextView[] textOut) {
        final boolean xm = Xmas.on();
        LinearLayout logoBox = nombre(a, new LogoP(a).autoWink().xmas(), lh, textSp / 34f, textOut);
        return xm ? Xmas.wrap(a, logoBox) : logoBox;
    }

    /** Texto corto de la cuenta para el menú: el apodo, o la inicial del correo. */
    static CharSequence cuentaInicial(Context c) {
        String n = Sync.nick(c);
        if (!n.isEmpty()) return n.length() > 12 ? n.substring(0, 12) : n;
        String w = Sync.who(c).trim();
        return w.isEmpty() ? "" : w.substring(0, w.offsetByCodePoints(0, 1)).toUpperCase();
    }

    /** Nombre del perfil activo y, debajo y más pequeño, el título elegido (solo el principal). */
    static CharSequence perfilLabel(Context c) {
        String n = Perfiles.nombre(c, Perfiles.activo(c));
        String t = Perfiles.activo(c) == 0 ? Sync.title(c) : "";
        // 2.99 (estilo Netflix): bajo el nombre (y el titulo, si hay) sale «Cambiar perfil» en pequeno; OK sobre el animalito o ahi mismo cambia de perfil
        android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(n);
        if (!t.isEmpty()) {
            int s1 = sb.length() + 1;
            sb.append("\n").append(t);
            sb.setSpan(new android.text.style.RelativeSizeSpan(0.68f), s1, sb.length(), 0);
            sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF7FE3D9), s1, sb.length(), 0);
            sb.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL), s1, sb.length(), 0);
        }
        int s2 = sb.length() + 1;
        sb.append("\n").append("Cambiar perfil");
        sb.setSpan(new android.text.style.RelativeSizeSpan(0.62f), s2, sb.length(), 0);
        sb.setSpan(new android.text.style.ForegroundColorSpan(MUTE), s2, sb.length(), 0);
        sb.setSpan(new android.text.style.StyleSpan(Typeface.NORMAL), s2, sb.length(), 0);
        return sb;
    }

    /** Marco redondo del animalito según el nivel (o transparente). */
    static Drawable marcoAvatar(Context c) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        int m = Logros.marco(c);
        g.setColor(0);
        if (m != 0) g.setStroke(dp(c, 3), m);
        return g;
    }

    /** Refresca el animalito/inicial de Cuenta en el menú (celular y TV). */
    static void refreshCuenta(Activity a) {
        View root = a.getWindow().getDecorView();
        View ic = root.findViewWithTag("cuenta:icon");
        if (ic instanceof AvatarView) {
            ((AvatarView) ic).setEmoji(Sync.linked(a) ? Sync.avatar(a) : "👤");
            ((AvatarView) ic).play();
        } else if (ic instanceof TextView) ((TextView) ic).setText(Sync.linked(a) ? Sync.avatar(a) : "👤");
        View pi = root.findViewWithTag("perfil:icon");
        if (pi instanceof AvatarView) ((AvatarView) pi).setEmoji(Perfiles.emoji(a, Perfiles.activo(a)));
        View pl = root.findViewWithTag("perfil:label");
        if (pl instanceof TextView) ((TextView) pl).setText(perfilLabel(a));
        if (pi instanceof AvatarView && Perfiles.activo(a) == 0) pi.setBackground(marcoAvatar(a));
        View lb = root.findViewWithTag("cuenta:label");
        if (lb instanceof TextView) {
            CharSequence in = cuentaInicial(a);
            ((TextView) lb).setText(Sync.linked(a) && in.length() > 0 ? "Cuenta · " + in : "Cuenta");
        }
    }

    /** Celular: barra superior con el logo, la lupa y la cuenta. TV: no hay barra (el menú es lateral, ver finish). */
    static View topBar(final Activity a, final String sel) {
        if (tv(a)) return null;
        LinearLayout bar = new LinearLayout(a);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        if (a instanceof DetailActivity) bar.setBackgroundColor(BG); // 3.19: en las demás se ve el fondo turquesa
        bar.setPadding(margin(a), dp(a, 8), margin(a) - dp(a, 8), dp(a, 8)); // los iconos ya no llevan círculo: quedan alineados con el margen
        bar.addView(logoView(a, dp(a, 34), 29, null));
        View sp = new View(a);
        bar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        int sz = dp(a, 40);
        final AvatarView c = new AvatarView(a, 40, 20).autoPlay(900, 4000);
        c.setEmoji(Sync.linked(a) ? Sync.avatar(a) : "👤");
        c.setTag("cuenta:icon");
        c.setContentDescription("Cuenta");
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                c.play();
                Cuenta.show(a);
            }
        });
        // 2.59: el trofeo de Logros va fuera de Cuenta, a su lado
        TextView tro = text(a, "", 20, TX, false);
        tro.setText(soloIcono(a, R.drawable.ic_nav_trophy, 24));
        tro.setGravity(Gravity.CENTER);
        tro.setContentDescription("Logros");
        tro.setClickable(true);
        tro.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Logros.show(a);
            }
        });
        bar.addView(tro, new LinearLayout.LayoutParams(sz, sz));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(sz, sz);
        cp.leftMargin = dp(a, 4);
        bar.addView(c, cp);
        return bar;
    }

    /** Celular: barra de navegación inferior. */
    private static View bottomBar(final Activity a, final String sel) {
        LinearLayout bb = new LinearLayout(a);
        bb.setOrientation(LinearLayout.HORIZONTAL);
        bb.setBackgroundColor(0xFF14141F);
        bb.setPadding(dp(a, 4), dp(a, 6), dp(a, 4), dp(a, 8));
        for (final String[] it : NAV) {
            boolean on = it[0].equals(sel);
            LinearLayout col = new LinearLayout(a);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER);
            col.setClickable(true);
            col.setTag("tab:" + it[0]);
            android.widget.ImageView ic = new android.widget.ImageView(a); // 3.05: los mismos iconos de línea del menú de la TV
            ic.setImageResource(navIcon(it[0]));
            ic.setColorFilter(on ? ACC2 : 0xFFC9C9D6);
            TextView lb = text(a, it[2], 10.5f, on ? ACC2 : MUTE, on);
            lb.setGravity(Gravity.CENTER);
            lb.setSingleLine(true);
            col.addView(ic, new LinearLayout.LayoutParams(dp(a, 23), dp(a, 23)));
            col.addView(lb);
            col.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    go(a, sel, it[0]);
                }
            });
            bb.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        return bb;
    }

    private static Runnable railOpen = null;
    static Runnable railClose = null;

    /** TV: abre (expande) el menú lateral; se usa al volver el foco a una opción. */
    static void railOpen() {
        if (railOpen != null) railOpen.run();
    }

    /**
     * Arma la pantalla final con el menú: celular = barra inferior; TV = menú lateral (columna de íconos
     * que se abre con los nombres al ponerse encima). shell es la columna con el contenido.
     */
    /** 3.19: turquesa muy oscuro del fondo. */
    static final int TURQ = 0xFF0B1D20; // 3.21: más opaco

    /** 3.19: fondo fijo (inicio, películas, series y buscar): turquesa suave que se difumina hacia abajo. Es el fondo de la ventana: una sola capa, no se redibuja por partes ni depende del cursor. */
    private static void fondoFijo(Activity a) {
        // parejo arriba, donde está el banner, para que al desplazarse no se note el borde
        a.getWindow().setBackgroundDrawable(fondo());
    }

    static GradientDrawable fondo() {
        return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{TURQ, TURQ, TURQ, TURQ, 0xFF0B1418, BG});
    }

    static View finish(final Activity a, final String sel, LinearLayout shell) {
        selKey = sel;
        if (!(a instanceof DetailActivity)) {
            fondoFijo(a);
            shell.setBackground(null);
        }
        if (!tv(a)) {
            shell.addView(bottomBar(a, sel));
            return shell;
        }
        final int wc = dp(a, 78), wx = dp(a, 250);
        final FrameLayout root = new FrameLayout(a);
        if (a instanceof DetailActivity) root.setBackgroundColor(BG);
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        sp.leftMargin = wc;
        root.addView(shell, sp);

        final LinearLayout rail = new LinearLayout(a);
        rail.setOrientation(LinearLayout.VERTICAL);
        // 2.70: el menú se difumina hacia el contenido (como HBO Max), sin línea de división ni sombra dura
        rail.setBackground(new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFF11111B, 0xEE11111B, 0xAA11111B, 0x5511111B, 0x0011111B}));
        rail.setOutlineProvider(null);
        rail.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 14));
        rail.setClipChildren(false);
        rail.setClipToPadding(false);
        rail.setElevation(dp(a, 14));
        rail.setFocusable(false);

        final TextView[] logoText = new TextView[1];
        LinearLayout.LayoutParams lgp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lgp.bottomMargin = dp(a, 34);
        lgp.gravity = Gravity.CENTER_HORIZONTAL;
        final View lgv = logoView(a, dp(a, 34), 26, logoText);
        // 2.66: el logo ya no va en el menú (queda el de la pantalla de carga)
        logoText[0].setVisibility(View.GONE);

        final java.util.List<TextView> labels = new java.util.ArrayList<TextView>();
        final float r = dp(a, 14);
        final java.util.List<View> railItems = new java.util.ArrayList<View>();
        // 2.66 (estilo HBO Max): perfil arriba, «Mis cosas» (= Mi lista), navegación, Logros y Ajustes (cuenta) abajo
        String[][] items = {{"perfil", "", "Perfil"}, {"lista", "🔖", "Mis cosas"}, {"buscar", "🔍", "Buscar"}, {"inicio", "🏠", "Inicio"},
                {"peliculas", "🎬", "Películas"}, {"series", "📺", "Series"}, {"logros", "🏆", "Logros"}, {"cuenta", "⚙️", "Ajustes"}};
        for (int n = 0; n < items.length; n++) {
            final String key = items[n][0];
            final boolean perfil = key.equals("perfil");
            boolean on = key.equals(sel);
            LinearLayout item = new LinearLayout(a);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            item.setPadding(dp(a, perfil ? 2 : 4), dp(a, 8), dp(a, perfil ? 2 : 6), dp(a, 8)); // 2.69: más holgura para que el marco del avatar no se corte
            item.setFocusable(true);
            item.setClickable(true);
            item.setTag("tab:" + key);
            plain(item);
            android.graphics.drawable.Drawable selBg = shape(0, 0, 0, r);
            if (on) {
                GradientDrawable soft = shape(0x24FFFFFF, 0, 0, r);
                if (Build.VERSION.SDK_INT >= 23) {
                    android.graphics.drawable.LayerDrawable ld = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{soft, shape(ACC2, 0, 0, dp(a, 2))});
                    ld.setLayerGravity(1, Gravity.START | Gravity.CENTER_VERTICAL);
                    ld.setLayerWidth(1, dp(a, 3));
                    ld.setLayerHeight(1, dp(a, 22));
                    selBg = ld; // sombreado suave + raya blanca a la izquierda (opción actual)
                } else selBg = soft;
            }
            item.setBackground(states(grad(0xFF3C3C52, 0xFF2A2A3A, GradientDrawable.Orientation.TOP_BOTTOM, 0, 0, r), selBg)); // 2.89: sin borde, solo sombreado
            View ic;
            if (perfil) {
                AvatarView av = new AvatarView(a, perfil ? 46 : 36, perfil ? 28 : 22).autoPlay(800, 4000);
                av.setEmoji(Perfiles.emoji(a, Perfiles.activo(a)));
                av.setTag("perfil:icon");
                if (Perfiles.activo(a) == 0) av.setBackground(marcoAvatar(a));
                av.setFocusable(false);
                av.setClickable(false);
                ic = av;
            } else {
                // 2.67: iconos de línea, pequeños y sobrios (en vez de emojis de colores)
                android.widget.ImageView t0 = new android.widget.ImageView(a);
                t0.setImageResource(navIcon(key));
                t0.setColorFilter(on ? ACC2 : 0xFFC9C9D6);
                t0.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                t0.setPadding(dp(a, 11), dp(a, 8), dp(a, 11), dp(a, 8));
                ic = t0;
            }
            item.addView(ic, new LinearLayout.LayoutParams(dp(a, perfil ? 50 : 40), dp(a, perfil ? 46 : 34)));
            CharSequence lbl = perfil ? perfilLabel(a) : items[n][2];
            TextView lb = text(a, "", perfil ? 17 : 12.5f, on ? ACC2 : TX, on || perfil);
            lb.setText(lbl);
            if (perfil) lb.setMaxLines(3);
            else lb.setSingleLine(true);
            lb.setVisibility(View.GONE);
            if (perfil) lb.setTag("perfil:label");
            LinearLayout.LayoutParams lbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lbp.leftMargin = dp(a, 6);
            item.addView(lb, lbp);
            labels.add(lb);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    go(a, sel, key);
                }
            });
            LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ip.topMargin = dp(a, 4);
            if (key.equals("cuenta")) {
                View fill = new View(a);
                rail.addView(fill, new LinearLayout.LayoutParams(1, 0, 1f));
            }
            if (key.equals("buscar")) {
                View sep = new View(a);
                sep.setBackgroundColor(0x1FFFFFFF);
                LinearLayout.LayoutParams sepp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 1));
                sepp.topMargin = dp(a, 8);
                sepp.bottomMargin = dp(a, 4);
                rail.addView(sep, sepp);
            }
            rail.addView(item, ip);
            railItems.add(item);
        }
        // El foco vertical se queda dentro del menú (no se escapa al contenido al bajar a Cuenta)
        for (int n = 0; n < railItems.size(); n++) railItems.get(n).setId(View.generateViewId());
        for (int n = 0; n < railItems.size(); n++) {
            railItems.get(n).setNextFocusDownId(railItems.get(Math.min(n + 1, railItems.size() - 1)).getId());
            railItems.get(n).setNextFocusUpId(railItems.get(Math.max(n - 1, 0)).getId());
        }
        // 2.66: al entrar al menú, el contenido se oscurece (más hacia la izquierda), como en HBO Max
        final View dim = new View(a);
        dim.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{0xF2000000, 0xB3000000, 0x66000000, 0x59000000}));
        dim.setAlpha(0f);
        dim.setFocusable(false);
        dim.setClickable(false);
        dim.setElevation(dp(a, 8));
        root.addView(dim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(rail, new FrameLayout.LayoutParams(wc, ViewGroup.LayoutParams.MATCH_PARENT));
        // Navidad: nieve cayendo por todo el panel del menú (solo en la TV)
        final View[] railSnow = {null};
        // En la ficha (película/serie) la nieve solo se anima con el menú abierto: así no da lag al desplazarse
        final boolean pausaNieve = a instanceof DetailActivity;
        // 2.61: las luces/nieve del logo también se pausan en la ficha (redibujaban en el hilo principal y daban tirones al cargar sinopsis y episodios)
        final Xmas.Overlay logoOv = (lgv instanceof Xmas.Wrap && ((Xmas.Wrap) lgv).ov instanceof Xmas.Overlay) ? (Xmas.Overlay) ((Xmas.Wrap) lgv).ov : null;
        if (pausaNieve && logoOv != null) logoOv.setAnim(false);
        final boolean nieveMenu = false; // 2.66: sin nieve en el menú; ahora cae sobre el banner del home
        if (nieveMenu && Xmas.on()) {
            final Xmas.Flakes ov = Xmas.snowRail(a);
            if (pausaNieve) ov.setAnim(false);
            railSnow[0] = ov;
            railSnow[0].setElevation(dp(a, 15));
            root.addView(railSnow[0], new FrameLayout.LayoutParams(wc, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        final boolean[] open = {false};
        final Runnable setOpen = new Runnable() {
            @Override
            public void run() {
                if (open[0]) return;
                open[0] = true;
                if (Xmas.homeSnow != null) Xmas.homeSnow.setVisibility(View.INVISIBLE);
                dim.animate().alpha(1f).setDuration(240).start();
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rail.getLayoutParams();
                lp.width = wx;
                rail.setLayoutParams(lp);
                if (railSnow[0] != null) {
                    ViewGroup.LayoutParams sl = railSnow[0].getLayoutParams();
                    sl.width = wx;
                    railSnow[0].setLayoutParams(sl);
                    if (pausaNieve) ((Xmas.Flakes) railSnow[0]).setAnim(true);
                }
                if (pausaNieve && logoOv != null) logoOv.setAnim(true);
                if (logoText[0] != null) logoText[0].setVisibility(View.VISIBLE);
                lgv.animate().scaleX(1.25f).scaleY(1.25f).setDuration(160).start();
                for (TextView t : labels) {
                    t.setVisibility(View.VISIBLE);
                    t.setAlpha(0f);
                    t.animate().alpha(1f).setDuration(160).start();
                }
            }
        };
        final Runnable setClosed = new Runnable() {
            @Override
            public void run() {
                if (!open[0]) return;
                open[0] = false;
                if (Xmas.homeSnow != null) Xmas.homeSnow.setVisibility(View.VISIBLE);
                dim.animate().alpha(0f).setDuration(200).start();
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) rail.getLayoutParams();
                lp.width = wc;
                rail.setLayoutParams(lp);
                if (railSnow[0] != null) {
                    ViewGroup.LayoutParams sl = railSnow[0].getLayoutParams();
                    sl.width = wc;
                    railSnow[0].setLayoutParams(sl);
                    if (pausaNieve) ((Xmas.Flakes) railSnow[0]).setAnim(false);
                }
                if (pausaNieve && logoOv != null) logoOv.setAnim(false);
                if (logoText[0] != null) logoText[0].setVisibility(View.GONE);
                lgv.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                for (TextView t : labels) t.setVisibility(View.GONE);
            }
        };
        railOpen = setOpen;
        railClose = setClosed;

        final android.view.ViewTreeObserver.OnGlobalFocusChangeListener gl = new android.view.ViewTreeObserver.OnGlobalFocusChangeListener() {
            private boolean isTab(View v) {
                return v != null && v.getTag() instanceof String && ((String) v.getTag()).startsWith("tab:");
            }

            @Override
            public void onGlobalFocusChanged(View old, final View nw) {
                boolean oldTab = isTab(old), newTab = isTab(nw);
                // 2.73: con el cursor fuera del menú solo la opción actual es enfocable: así «izquierda» cae directo en ella (sin pasar por las demás)
                for (View ri : railItems) {
                    Object tg = ri.getTag();
                    ri.setFocusable(newTab || (tg instanceof String && ((String) tg).equals("tab:" + sel)));
                }
                if (!newTab) {
                    if (oldTab) setClosed.run();
                    return;
                }
                String k = ((String) nw.getTag()).substring(4);
                boolean fromContent = old != null && !oldTab && old.isAttachedToWindow();
                if (fromContent && !k.equals(sel)) {
                    // Al entrar al menú desde el contenido siempre se cae en la opción actual (no abre otra por error)
                    final View cur = root.findViewWithTag("tab:" + sel);
                    if (cur != null) root.post(new Runnable() {
                        @Override
                        public void run() {
                            cur.requestFocus();
                        }
                    });
                    return;
                }
                if (fromContent || oldTab) setOpen.run();
            }
        };
        root.post(new Runnable() {
            @Override
            public void run() {
                View fcur = root.findFocus();
                if (!isTabView(fcur)) {
                    for (View ri : railItems) {
                        Object tg = ri.getTag();
                        ri.setFocusable(tg instanceof String && ((String) tg).equals("tab:" + sel));
                    }
                }
            }
        });
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
                v.getViewTreeObserver().addOnGlobalFocusChangeListener(gl);
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                v.getViewTreeObserver().removeOnGlobalFocusChangeListener(gl);
            }
        });

        // Al llegar desde otra opción del menú el foco queda en la actual (y el menú abierto)
        if (a.getIntent() != null && a.getIntent().getBooleanExtra("tabnav", false)) {
            root.post(new Runnable() {
                @Override
                public void run() {
                    View cur = root.findViewWithTag("tab:" + sel);
                    if (cur != null) {
                        cur.requestFocus();
                        setOpen.run();
                    }
                }
            });
        }
        return root;
    }

    /* ---------------- tarjeta de póster ---------------- */

    /** pct: progreso 0-100 (barra naranja abajo) o -1 si no aplica. */
    static View card(Activity a, JSONObject o, int w, int pct, View.OnClickListener click) {
        return card(a, o, w, pct, click, null);
    }

    /** 2.90: etiqueta turquesa abajo a la izquierda del póster (por ejemplo «Siguiente · T1 · E5»). */
    static View etiquetaTarjeta(View card, String txt) {
        return etiquetaTarjeta(card, txt, false);
    }

    /** 3.28: la misma etiqueta en el azul de «SERIE» («Parte 2» en las sagas). */
    static View etiquetaAzul(View card, String txt) {
        return etiquetaTarjeta(card, txt, false, 0xFF2E5BFF, 0xFFFFFFFF);
    }

    /** 3.26: limpia = solo las letras en blanco, sin fondo (los minutos en «Continuar viendo»; desde 3.27, también episodio y fecha en «Series en emisión»). */
    static View etiquetaTarjeta(View card, String txt, boolean limpia) {
        return etiquetaTarjeta(card, txt, limpia, ACC2, 0xFF06201D);
    }

    private static View etiquetaTarjeta(View card, String txt, boolean limpia, int fondo, int letra) {
        if (!(card instanceof ViewGroup)) return card;
        View f = ((ViewGroup) card).getChildAt(0);
        if (!(f instanceof FrameLayout)) return card;
        Context c = card.getContext();
        TextView b = text(c, txt, limpia ? 11 : 10, limpia ? 0xFFFFFFFF : letra, true);
        if (limpia) {
            b.setPadding(dp(c, 3), dp(c, 2), dp(c, 6), dp(c, 2));
            b.setShadowLayer(dp(c, 4), 0, dp(c, 1), 0xFF000000); // se lee también sobre imágenes claras
        } else {
            b.setPadding(dp(c, 7), dp(c, 2), dp(c, 7), dp(c, 2));
            b.setBackground(shape(fondo, 0, 0, dp(c, 8)));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.START);
        lp.setMargins(dp(c, 6), 0, 0, dp(c, 12));
        ((FrameLayout) f).addView(b, lp);
        return card;
    }

    /** onRemove != null: celular = botón ✕ en la esquina; TV = mantener OK pulsado pregunta si quitarlo. */
    static View card(final Activity a, JSONObject o, int w, int pct, View.OnClickListener click, final Runnable onRemove) {
        return card(a, o, w, pct, click, onRemove, null, false);
    }

    /** 2.97: tarjeta horizontal (16:9) con imagen de donde quedaste (still del episodio o fondo) y barra de progreso; img puede ser null. */
    static View card(final Activity a, JSONObject o, int w, int pct, View.OnClickListener click, final Runnable onRemove, String img, boolean ancha) {
        int pad = dp(a, 3);
        int h = ancha ? Math.round(w * 9f / 16f) : Math.round(w * 1.5f);
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false);
        col.setClipToPadding(false);

        FrameLayout frame = new FrameLayout(a);
        frame.setPadding(pad, pad, pad, pad);
        frame.setTag("c:" + Repo.id(o)); // 3.13: para volver a esta tarjeta cuando se rehace el inicio
        frame.setFocusable(true);
        frame.setClickable(true);
        float r = dp(a, 8);
        frame.setBackground(states(shape(0, RING, dp(a, 3), r), shape(0, 0, 0, r)));
        frame.setOnClickListener(click);
        pop(frame, 1.05f, dp(a, 8));
        if (tv(a)) {
            // TV: vista previa flotante al quedarse sobre el cartel
            final View.OnFocusChangeListener base = frame.getOnFocusChangeListener();
            final Activity act = a;
            final JSONObject item = o;
            final boolean rem = onRemove != null;
            final boolean clip = rem && ancha; // 2.98: «Continuar viendo»: tras unos segundos suena un fragmento del teaser dentro de la tarjeta
            frame.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View x, boolean f) {
                    if (base != null) base.onFocusChange(x, f);
                    Preview.focus(act, x, item, f, rem);
                    if (clip && x instanceof FrameLayout) CardClip.focus(act, (FrameLayout) x, item, f);
                }
            });
        }

        final float rad = dp(a, 6);
        ImageView iv = new ImageView(a);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackgroundColor(BG3);
        iv.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline out) {
                out.setRoundRect(0, 0, v.getWidth(), v.getHeight(), rad);
            }
        });
        iv.setClipToOutline(true);
        frame.addView(iv, new FrameLayout.LayoutParams(w, h));
        String url;
        if (ancha) {
            url = img != null && !img.isEmpty() ? img : Repo.fondo(o);
            if (url.isEmpty()) url = Repo.poster(o);
        } else {
            url = Repo.poster(o);
            if (url.isEmpty()) url = Repo.fondo(o);
        }
        if (!url.isEmpty()) {
            // 3.10: archivo del tamaño justo para la tarjeta; si falla o tarda, se reintenta con el original
            Glide.with(a).load(liviana(url, w)).timeout(ESPERA).error(Glide.with(a).load(url).timeout(ESPERA).override(w, h).centerCrop()).override(w, h).centerCrop().into(iv);
        } else {
            TextView t = text(a, Repo.titulo(o), 13, TX, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(a, 8), 0, dp(a, 8), 0);
            frame.addView(t, new FrameLayout.LayoutParams(w, h));
        }

        LinearLayout badges = new LinearLayout(a);
        badges.setOrientation(LinearLayout.HORIZONTAL);
        badges.addView(badge(a, "HD", ACC));
        if (Repo.isSerie(o)) {
            View sp = new View(a);
            badges.addView(sp, new LinearLayout.LayoutParams(dp(a, 4), 1));
            boolean aire = Repo.enEmision(o); // 3.05: serie al aire; 3.26: en el mismo azul de «SERIE»
            TextView bs = badge(a, aire ? "EN EMISIÓN" : "SERIE", 0xFF2E5BFF);
            badges.addView(bs);
        }
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.setMargins(dp(a, 6), dp(a, 6), 0, 0);
        frame.addView(badges, bp);

        if (pct >= 0) {
            ProgressBar pb = new ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            pb.setMax(100);
            pb.setProgress(Math.max(3, Math.min(100, pct)));
            pb.setProgressTintList(android.content.res.ColorStateList.valueOf(ACC2));
            pb.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0x99000000));
            FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(w, dp(a, 4));
            pp.gravity = Gravity.BOTTOM;
            frame.addView(pb, pp);
        }
        final View colF = col;
        if (onRemove != null) {
            final Runnable go = new Runnable() {
                @Override
                public void run() {
                    colF.setVisibility(View.GONE);
                    onRemove.run();
                }
            };
            if (tv(a)) {
                frame.setLongClickable(true);
                frame.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        Preview.hide();
                        new android.app.AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                                .setTitle("Quitar de «Continuar viendo»")
                                .setMessage("Ya no aparecerá en esa lista (puedes volver a verla cuando quieras).")
                                .setPositiveButton("Quitar", new android.content.DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d, int i) {
                                        go.run();
                                    }
                                })
                                .setNegativeButton("Cancelar", null)
                                .show();
                        return true;
                    }
                });
            } else {
                TextView x = text(a, "✕", 13, 0xFFFFFFFF, true);
                x.setGravity(Gravity.CENTER);
                x.setBackground(shape(0xCC000000, 0x66FFFFFF, dp(a, 1), dp(a, 13)));
                x.setContentDescription("Quitar de Continuar viendo");
                x.setClickable(true);
                x.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        go.run();
                    }
                });
                FrameLayout.LayoutParams xp = new FrameLayout.LayoutParams(dp(a, 26), dp(a, 26));
                xp.gravity = Gravity.TOP | Gravity.END;
                xp.setMargins(0, dp(a, 6), dp(a, 6), 0);
                frame.addView(x, xp);
            }
        }
        col.addView(frame, new LinearLayout.LayoutParams(w + 2 * pad, h + 2 * pad));

        TextView title = text(a, Repo.titulo(o), tv(a) ? 14 : 12, TX, false);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setPadding(pad, dp(a, 4), pad, 0);
        col.addView(title, new LinearLayout.LayoutParams(w + 2 * pad, ViewGroup.LayoutParams.WRAP_CONTENT));

        col.setLayoutParams(new LinearLayout.LayoutParams(w + 2 * pad, ViewGroup.LayoutParams.WRAP_CONTENT));
        return col;
    }

    static TextView badge(Context c, String s, int color) {
        TextView t = text(c, s, 10, 0xFFFFFFFF, true);
        t.setPadding(dp(c, 5), dp(c, 1), dp(c, 5), dp(c, 1));
        t.setBackground(shape(color, 0, 0, dp(c, 4)));
        return t;
    }

    /** Fila horizontal con título: "Recién agregadas", etc. */
    static View row(Activity a, String title, List<View> cards) {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        box.setTag("fila:" + sinEmoji(title));
        TextView h = text(a, sinEmoji(title), tv(a) ? 20 : 17, TX, true);
        h.setPadding(margin(a), dp(a, 14), margin(a), dp(a, 4));
        box.addView(h);
        HorizontalScrollView hs = tv(a) ? new Fila(a) : new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setClipToPadding(false);
        hs.setClipChildren(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout in = new LinearLayout(a);
        in.setOrientation(LinearLayout.HORIZONTAL);
        in.setClipChildren(false);
        in.setClipToPadding(false);
        in.setPadding(tv(a) ? 0 : margin(a) - dp(a, 3), dp(a, 8), margin(a), dp(a, 12));
        for (View v : cards) {
            ((LinearLayout.LayoutParams) v.getLayoutParams()).rightMargin = dp(a, 8);
            in.addView(v);
        }
        hs.addView(in);
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        if (tv(a)) hp.leftMargin = margin(a) - dp(a, 3); // 3.05: la fila empieza (y se corta) en la línea del título
        box.addView(hs, hp);
        return box;
    }

    /** 3.14: línea de pastillas (temporadas, rangos): la que tiene el cursor queda completa, sin la flecha de «hay más» encima. */
    static final class Linea extends HorizontalScrollView {
        Linea(Context c) {
            super(c);
        }

        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
            android.graphics.Rect m = new android.graphics.Rect(r);
            m.left -= dp(getContext(), 40);
            m.right += dp(getContext(), 40);
            return super.computeScrollDeltaToGetChildRectOnScreen(m);
        }
    }

    /**
     * 3.05 (TV): fila que al moverse a la derecha corta las portadas en la línea del título, en vez de dejarlas pasar hacia el menú.
     * Solo recorta por la izquierda: arriba y abajo la tarjeta con foco sigue creciendo libre.
     */
    static final class Fila extends HorizontalScrollView {
        Fila(Context c) {
            super(c);
        }

        /** 3.14: deja libre a la derecha el margen de la pantalla: en «Saga», dentro del panel de la ficha, la última portada quedaba cortada por el borde. */
        @Override
        protected int computeScrollDeltaToGetChildRectOnScreen(android.graphics.Rect r) {
            android.graphics.Rect m = new android.graphics.Rect(r);
            m.right += margin(getContext());
            return super.computeScrollDeltaToGetChildRectOnScreen(m);
        }

        @Override
        public void requestChildFocus(View child, View focused) {
            super.requestChildFocus(child, focused);
            invalidate();
        }

        @Override
        protected void onScrollChanged(int l, int t, int ol, int ot) {
            super.onScrollChanged(l, t, ol, ot);
            invalidate();
        }

        @Override
        protected void dispatchDraw(android.graphics.Canvas c) {
            int x = getScrollX(), extra = 0, big = dp(getContext(), 400);
            View f = findFocus();
            if (x <= 0) extra = dp(getContext(), 14); // al inicio: sitio para el aro y el crecimiento de la primera tarjeta
            else if (f != null && f != this) { // la tarjeta con foco pegada a la línea no pierde su borde
                android.graphics.Rect r = new android.graphics.Rect(0, 0, f.getWidth(), f.getHeight());
                try {
                    offsetDescendantRectToMyCoords(f, r);
                    if (r.left - x < dp(getContext(), 14)) extra = dp(getContext(), 7);
                } catch (Throwable ignored) {
                }
            }
            int n = c.save();
            c.clipRect(x - extra, -big, x + getWidth() + big, getHeight() + big);
            super.dispatchDraw(c);
            c.restoreToCount(n);
        }
    }

    /** Logo "P" pequeño y semitransparente arriba a la derecha del video, como la marca de un canal de TV. */
    static View watermark(FrameLayout root) {
        Context c = root.getContext();
        int w = dp(c, tv(c) ? 30 : 22);
        LogoP lg = new LogoP(c).autoWink(15000, 120000); // guiña a los 15 s y luego cada 2 minutos
        lg.setAlpha(0.6f);
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, Math.round(w * 288f / 236f));
        p.gravity = Gravity.TOP | Gravity.END;
        p.setMargins(0, dp(c, tv(c) ? 24 : 12), dp(c, tv(c) ? 40 : 16), 0);
        root.addView(lg, p);
        return lg;
    }

    static void immersive(Activity a) {
        a.getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    static void open(Activity a, JSONObject o) {
        open(a, o, 0, 0);
    }

    /** 3.05: s, e > 0 = la ficha se abre ubicada en ese episodio. */
    static void open(Activity a, JSONObject o, int s, int e) {
        try { // 2.90: recuerda cuántos episodios había al abrir la serie (para la etiqueta «Episodio nuevo» en Mi lista)
            if (Repo.isSerie(o)) Repo.up(a).edit().putInt("vis_" + Repo.id(o), Repo.epCount(o)).apply();
        } catch (Throwable ignored) {
        }
        Intent i = new Intent(a, DetailActivity.class);
        i.putExtra("id", Repo.id(o));
        if (s > 0 && e > 0) i.putExtra("s", s).putExtra("e", e);
        a.startActivity(i);
    }

    static int color(String hex) {
        return Color.parseColor(hex);
    }
}

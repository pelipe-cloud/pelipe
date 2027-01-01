package online.pelipe.tv;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.airbnb.lottie.LottieAnimationView;
import com.airbnb.lottie.LottieComposition;
import com.airbnb.lottie.LottieCompositionFactory;
import com.airbnb.lottie.LottieListener;

/**
 * Animalito de la cuenta. Se mueve siempre: el emoji animado de Google (Noto, Lottie) en bucle continuo y, además,
 * un saltito con rebote cada cierto tiempo. Si no hay internet queda el emoji normal con el saltito.
 */
final class AvatarView extends FrameLayout {
    private final TextView tv;
    private final LottieAnimationView lv;
    private final FrameLayout dentro; // 3.13: lo que salta y gira es esto; el marco es el fondo de la vista y no se mueve
    private String current = "";
    private boolean ready = false;
    private long pendingUntil = 0;
    private final int ls, lleno, fijoDp;

    AvatarView(Context c, int sizeDp) {
        this(c, sizeDp, 44);
    }

    AvatarView(Context c, int sizeDp, float textSp) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        setClipChildren(false);
        dentro = new FrameLayout(c);
        dentro.setClipChildren(false);
        addView(dentro, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        tv = new TextView(c);
        tv.setTextSize(textSp);
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        dentro.addView(tv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
        lv = new LottieAnimationView(c);
        lv.setVisibility(View.GONE);
        lv.setRenderMode(com.airbnb.lottie.RenderMode.HARDWARE);
        lv.setRepeatCount(com.airbnb.lottie.LottieDrawable.INFINITE);
        ls = Math.round(sizeDp * d * 0.72f);
        lleno = Math.round((sizeDp - 6) * d); // los de cine llenan el círculo hasta el marco
        fijoDp = sizeDp - 6;
        dentro.addView(lv, new LayoutParams(ls, ls, Gravity.CENTER));
        lv.addAnimatorListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                lv.setVisibility(View.GONE);
                tv.setVisibility(View.VISIBLE);
            }

            @Override
            public void onAnimationCancel(Animator a) {
                lv.setVisibility(View.GONE);
                tv.setVisibility(View.VISIBLE);
            }
        });
        setFocusable(true);
        setClickable(true);
    }

    private static String hex(String e) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < e.length(); ) {
            int cp = e.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0xFE0F) continue;
            if (sb.length() > 0) sb.append('_');
            sb.append(Integer.toHexString(cp));
        }
        return sb.toString();
    }

    /** Cambia el emoji y precarga su animación (si existe). */
    void setEmoji(final String e) {
        current = e;
        ready = false;
        stopIdle();
        if ("👤".equals(e)) tv.setText(Ui.soloIcono(getContext(), R.drawable.ic_nav_person, 24)); // 3.05: sin sesión, icono de línea
        else if (Cine.es(e)) tv.setText(Cine.fijo(getContext(), e, fijoDp)); // 3.14: avatar de cine
        else tv.setText(e);
        tv.setVisibility(View.VISIBLE);
        lv.setVisibility(View.GONE);
        if ("👤".equals(e)) return; // sin sesión: no hay animación que bajar
        if (isAttachedToWindow()) startIdle(); // mientras llega la animación de Google, ya se mece
        final String h = hex(e);
        final boolean cine = Cine.es(e);
        android.view.ViewGroup.LayoutParams p = lv.getLayoutParams();
        p.width = p.height = cine ? lleno : ls;
        lv.setLayoutParams(p);
        lv.setClipToOutline(cine); // el dibujo es más grande que el círculo: se recorta redondo
        lv.setOutlineProvider(cine ? REDONDO : android.view.ViewOutlineProvider.BACKGROUND);
        try {
            (cine ? LottieCompositionFactory.fromAsset(getContext().getApplicationContext(), Cine.json(e)) : LottieCompositionFactory.fromUrl(getContext().getApplicationContext(),
                    "https://fonts.gstatic.com/s/e/notoemoji/latest/" + h + "/lottie.json", "noto_" + h))
                    .addListener(new LottieListener<LottieComposition>() {
                        @Override
                        public void onResult(LottieComposition c) {
                            if (!e.equals(current)) return;
                            lv.setComposition(c);
                            ready = true;
                            pendingUntil = 0;
                            if (isAttachedToWindow()) startLottie();
                        }
                    })
                    .addFailureListener(new LottieListener<Throwable>() {
                        @Override
                        public void onResult(Throwable t) {
                            ready = false;
                            if (isAttachedToWindow()) startIdle();
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private static final android.view.ViewOutlineProvider REDONDO = new android.view.ViewOutlineProvider() {
        @Override
        public void getOutline(View v, android.graphics.Outline o) {
            o.setOval(0, 0, v.getWidth(), v.getHeight());
        }
    };

    private android.animation.ValueAnimator idle;

    /** Sin animación de Google para este animalito (o sin internet): se mece suavemente sin parar. */
    private void startIdle() {
        if (ready || "👤".equals(current) || Cine.es(current) || (idle != null && idle.isRunning())) return;
        idle = android.animation.ValueAnimator.ofFloat(0f, 1f);
        idle.setDuration(1100);
        idle.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        idle.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        idle.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        idle.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(android.animation.ValueAnimator va) {
                float f = (Float) va.getAnimatedValue();
                tv.setRotation(-9f + 18f * f);
                float s = 1f + 0.09f * (f < 0.5f ? f : 1f - f) * 2f;
                tv.setScaleX(s);
                tv.setScaleY(s);
            }
        });
        idle.start();
    }

    private void stopIdle() {
        if (idle != null) {
            idle.cancel();
            idle = null;
        }
        tv.setRotation(0f);
        tv.setScaleX(1f);
        tv.setScaleY(1f);
    }

    private long autoFirst = 0, autoEvery = 0;
    private final Runnable autoRun = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || autoEvery <= 0) return;
            if (!"👤".equals(current)) {
                if (ready && !lv.isAnimating()) startLottie();
                bounce();
            }
            postDelayed(this, autoEvery);
        }
    };

    /** Se mueve solo: la primera vez a los firstMs y luego cada everyMs (mientras la pantalla esté abierta). */
    AvatarView autoPlay(long firstMs, long everyMs) {
        autoFirst = firstMs;
        autoEvery = everyMs;
        return this;
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (ready) startLottie();
        else startIdle(); // al volver a la pantalla el bucle se retoma (nunca queda quieto ni invisible)
        if (autoEvery > 0) {
            removeCallbacks(autoRun);
            postDelayed(autoRun, autoFirst);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(autoRun);
        stopIdle();
        super.onDetachedFromWindow();
    }

    /** Saltito con rebote + (si se pudo descargar) el emoji animado de Google. */
    void play() {
        bounce();
        if (ready && !lv.isAnimating()) startLottie();
    }

    private void bounce() {
        dentro.setScaleX(0.55f);
        dentro.setScaleY(0.55f);
        dentro.setRotation(-16f);
        dentro.animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(520).setInterpolator(new OvershootInterpolator(3.2f)).start();
    }

    private void startLottie() {
        stopIdle();
        try {
            tv.setVisibility(View.INVISIBLE);
            lv.setVisibility(View.VISIBLE);
            lv.setProgress(0f);
            lv.playAnimation();
        } catch (Throwable t) {
            tv.setVisibility(View.VISIBLE);
            lv.setVisibility(View.GONE);
        }
    }
}

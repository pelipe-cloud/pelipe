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
 * Animalito de la cuenta. Siempre hace un saltito con rebote (animación propia) y, si el emoji animado de
 * Google (Noto, Lottie) se pudo descargar, se reproduce una vez encima. Si no hay internet queda el emoji normal.
 */
final class AvatarView extends FrameLayout {
    private final TextView tv;
    private final LottieAnimationView lv;
    private String current = "";
    private boolean ready = false;
    private long pendingUntil = 0;

    AvatarView(Context c, int sizeDp) {
        this(c, sizeDp, 44);
    }

    AvatarView(Context c, int sizeDp, float textSp) {
        super(c);
        float d = c.getResources().getDisplayMetrics().density;
        tv = new TextView(c);
        tv.setTextSize(textSp);
        tv.setGravity(Gravity.CENTER);
        tv.setIncludeFontPadding(false);
        addView(tv, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT, Gravity.CENTER));
        lv = new LottieAnimationView(c);
        lv.setVisibility(View.GONE);
        lv.setRepeatCount(0);
        int ls = Math.round(sizeDp * d * 0.72f);
        addView(lv, new LayoutParams(ls, ls, Gravity.CENTER));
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
        tv.setText(e);
        tv.setVisibility(View.VISIBLE);
        lv.setVisibility(View.GONE);
        if ("👤".equals(e)) return; // sin sesión: no hay animación que bajar
        final String h = hex(e);
        try {
            LottieCompositionFactory.fromUrl(getContext().getApplicationContext(),
                    "https://fonts.gstatic.com/s/e/notoemoji/latest/" + h + "/lottie.json", "noto_" + h)
                    .addListener(new LottieListener<LottieComposition>() {
                        @Override
                        public void onResult(LottieComposition c) {
                            if (!e.equals(current)) return;
                            lv.setComposition(c);
                            ready = true;
                            if (System.currentTimeMillis() < pendingUntil) {
                                pendingUntil = 0;
                                startLottie();
                            }
                        }
                    })
                    .addFailureListener(new LottieListener<Throwable>() {
                        @Override
                        public void onResult(Throwable t) {
                            ready = false;
                        }
                    });
        } catch (Throwable ignored) {
        }
    }

    private long autoFirst = 0, autoEvery = 0;
    private final Runnable autoRun = new Runnable() {
        @Override
        public void run() {
            if (!isAttachedToWindow() || autoEvery <= 0) return;
            if (!"👤".equals(current)) play();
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
        if (autoEvery > 0) {
            removeCallbacks(autoRun);
            postDelayed(autoRun, autoFirst);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        removeCallbacks(autoRun);
        super.onDetachedFromWindow();
    }

    /** Saltito con rebote + (si se pudo descargar) el emoji animado de Google. */
    void play() {
        setScaleX(0.55f);
        setScaleY(0.55f);
        setRotation(-16f);
        animate().scaleX(1f).scaleY(1f).rotation(0f).setDuration(520).setInterpolator(new OvershootInterpolator(3.2f)).start();
        if (ready) startLottie();
        else pendingUntil = System.currentTimeMillis() + 2500; // si la descarga termina pronto, se reproduce al llegar
    }

    private void startLottie() {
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

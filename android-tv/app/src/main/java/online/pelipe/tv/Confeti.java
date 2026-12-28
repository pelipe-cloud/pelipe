package online.pelipe.tv;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.util.Random;

/** 2.68: lluvia breve de confeti (al subir de nivel o desbloquear un logro). */
final class Confeti {
    private Confeti() {
    }

    private static final int[] COL = {0xFFFF5A36, 0xFF2EC4B6, 0xFFFFC83D, 0xFFFFFFFF, 0xFFC77DFF, 0xFF5BC0FF};

    static void lanzar(Activity a) {
        try {
            final ViewGroup content = (ViewGroup) a.findViewById(android.R.id.content);
            if (content == null || a.isFinishing()) return;
            final FrameLayout ov = new FrameLayout(a);
            ov.setClickable(false);
            ov.setFocusable(false);
            ov.setElevation(Ui.dp(a, 40));
            content.addView(ov, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            int w = content.getWidth() > 0 ? content.getWidth() : a.getResources().getDisplayMetrics().widthPixels;
            int h = content.getHeight() > 0 ? content.getHeight() : a.getResources().getDisplayMetrics().heightPixels;
            Random r = new Random();
            for (int i = 0; i < 44; i++) {
                View v = new View(a);
                int sz = Ui.dp(a, 6 + r.nextInt(6));
                v.setBackgroundColor(COL[r.nextInt(COL.length)]);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(sz, Math.round(sz * (0.5f + r.nextFloat())));
                lp.leftMargin = r.nextInt(Math.max(1, w));
                lp.topMargin = -Ui.dp(a, 30);
                ov.addView(v, lp);
                v.animate().translationY(h + Ui.dp(a, 60)).translationXBy((r.nextFloat() - 0.5f) * Ui.dp(a, 160))
                        .rotation(r.nextInt(720) - 360).setStartDelay(r.nextInt(700)).setDuration(1700 + r.nextInt(1400))
                        .setInterpolator(new android.view.animation.AccelerateInterpolator(0.8f)).start();
            }
            ov.postDelayed(new Runnable() {
                @Override
                public void run() {
                    try {
                        content.removeView(ov);
                    } catch (Exception ignored) {
                    }
                }
            }, 3600);
        } catch (Exception ignored) {
        }
    }
}

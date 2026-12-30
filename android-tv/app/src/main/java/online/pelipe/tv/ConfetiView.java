package online.pelipe.tv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

import java.util.Random;

/** 3.07: confeti corto (unos 4 s) que cae solo dentro de la tarjeta de «TU Pelipe». No recibe foco ni toques. */
final class ConfetiView extends View {
    private static final int N = 56;
    private static final long DURA = 4200;
    private static final int[] COL = {0xFFFFD36B, 0xFFFF5A36, 0xFF2EC4B6, 0xFFFFFFFF, 0xFFC77DFF, 0xFF7FE3D9};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float[] x = new float[N], ini = new float[N], vel = new float[N], mece = new float[N], giro = new float[N], ancho = new float[N];
    private final Path borde = new Path();
    private final RectF rc = new RectF();
    private final float dp;
    private long t0 = 0;

    ConfetiView(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        setFocusable(false);
        setClickable(false);
        Random r = new Random();
        for (int i = 0; i < N; i++) {
            x[i] = r.nextFloat();
            ini[i] = r.nextFloat() * 1300f;                // cuándo empieza a caer (ms)
            vel[i] = 0.42f + r.nextFloat() * 0.35f;        // altos de la tarjeta por segundo
            mece[i] = r.nextFloat() * 6.28f;
            giro[i] = (r.nextFloat() - 0.5f) * 0.7f;       // grados por ms
            ancho[i] = (4f + r.nextFloat() * 4f) * dp;
        }
    }

    /** 3.13: no pide tamaño propio. Una View normal se queda con todo el alto disponible: estiraba la ventana mientras caía el confeti y al terminar se encogía. */
    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getMode(w) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(w) : 0,
                MeasureSpec.getMode(h) == MeasureSpec.EXACTLY ? MeasureSpec.getSize(h) : 0);
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        borde.reset();
        rc.set(0, 0, w, h);
        borde.addRoundRect(rc, 18 * dp, 18 * dp, Path.Direction.CW);
    }

    @Override
    protected void onDraw(Canvas cv) {
        long now = android.os.SystemClock.uptimeMillis();
        if (t0 == 0) t0 = now;
        long t = now - t0;
        if (t >= DURA) {
            setVisibility(INVISIBLE); // no GONE: así la ventana no se vuelve a medir
            return;
        }
        float fin = Math.min(1f, (DURA - t) / 900f); // se desvanece al final
        int w = getWidth(), h = getHeight();
        cv.save();
        cv.clipPath(borde);
        for (int i = 0; i < N; i++) {
            float d = t - ini[i];
            if (d < 0) continue;
            float y = -12 * dp + d / 1000f * vel[i] * h;
            if (y > h + 12 * dp) continue;
            float px = x[i] * w + (float) Math.sin(mece[i] + d / 380f) * 9 * dp;
            paint.setColor(COL[i % COL.length]);
            paint.setAlpha((int) (235 * fin));
            cv.save();
            cv.translate(px, y);
            cv.rotate(giro[i] * d);
            cv.drawRect(-ancho[i] / 2, -ancho[i] / 4, ancho[i] / 2, ancho[i] / 4, paint);
            cv.restore();
        }
        cv.restore();
        postInvalidateOnAnimation();
    }
}

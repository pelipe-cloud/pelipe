package online.pelipe.tv;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import com.bumptech.glide.Glide;
import com.bumptech.glide.request.target.CustomTarget;
import com.bumptech.glide.request.transition.Transition;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * 3.17: fondo difuminado con los colores del título donde está el cursor (en el celular, el del banner). La portada se lee a 64x36, se
 * desenfoca y se oscurece fuera del hilo principal; en pantalla es una sola imagen pequeña estirada, así que casi no cuesta.
 */
final class Ambiente extends Drawable {
    private static final int W = 64, H = 36, AW = 192, AH = 108;
    private static final float FUERZA = 0.42f; // «Suave» en la vista previa
    private static final long CAMBIO = 800;
    private static final Map<Activity, Ambiente> DE = new WeakHashMap<Activity, Ambiente>();

    private final Paint pa = new Paint(Paint.FILTER_BITMAP_FLAG);
    private Bitmap antes, ahora;
    private long desde = 0;
    private String url = "";
    private Runnable pend;

    private Ambiente() {
    }

    /** El fondo de esta pantalla (se pone con setBackground). */
    static Ambiente nuevo(Activity a) {
        Ambiente x = new Ambiente();
        DE.put(a, x);
        return x;
    }

    /** Cambia a los colores de esa imagen. Espera un momento: al pasar rápido por varias tarjetas no cambia en cada una. */
    static void poner(final Activity a, final String u) {
        final Ambiente x = DE.get(a);
        if (x == null || u == null || u.isEmpty()) return;
        if (x.pend != null) Repo.MAIN.removeCallbacks(x.pend);
        x.pend = null;
        if (u.equals(x.url)) return;
        x.pend = new Runnable() {
            @Override
            public void run() {
                x.pend = null;
                if (a.isFinishing() || a.isDestroyed()) return;
                x.url = u;
                x.cargar(a, u);
            }
        };
        Repo.MAIN.postDelayed(x.pend, x.ahora == null ? 0 : 320);
    }

    private void cargar(Activity a, final String u) {
        Glide.with(a).asBitmap().load(u).timeout(Ui.ESPERA).override(W, H).centerCrop().into(new CustomTarget<Bitmap>(W, H) {
            @Override
            public void onResourceReady(Bitmap b, Transition<? super Bitmap> t) {
                if (!u.equals(url) || b.getWidth() < 2 || b.getHeight() < 2) return;
                final int w = b.getWidth(), h = b.getHeight();
                final int[] px = new int[w * h]; // copia: la imagen es de Glide y puede reutilizarla
                b.getPixels(px, 0, w, 0, 0, w, h);
                Repo.IO.execute(new Runnable() {
                    @Override
                    public void run() {
                        final int[] out = mezcla(px, w, h);
                        Repo.MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                if (!u.equals(url)) return;
                                antes = ahora;
                                ahora = Bitmap.createBitmap(out, AW, AH, Bitmap.Config.ARGB_8888);
                                desde = SystemClock.uptimeMillis();
                                invalidateSelf();
                            }
                        });
                    }
                });
            }

            @Override
            public void onLoadFailed(Drawable e) {
                if (u.equals(url)) url = ""; // se queda el fondo que había; otro intento la próxima vez
            }

            @Override
            public void onLoadCleared(Drawable p) {
            }
        });
    }

    /** Desenfoca, da un poco de color y mezcla con el fondo oscuro de la app; más oscuro hacia abajo para que se lea bien. */
    static int[] mezcla(int[] px, int w, int h) {
        float[][] c = new float[3][w * h];
        for (int i = 0; i < px.length; i++) {
            c[0][i] = (px[i] >> 16) & 255;
            c[1][i] = (px[i] >> 8) & 255;
            c[2][i] = px[i] & 255;
        }
        for (int k = 0; k < 3; k++) for (int v = 0; v < 3; v++) c[k] = borra(borra(c[k], w, h, 6, true), w, h, 6, false);
        int[] base = {11, 11, 16}, out = new int[AW * AH];
        float[] q = new float[3];
        java.util.Random az = new java.util.Random(7);
        for (int y = 0; y < AH; y++) {
            float fy = y * (h - 1f) / (AH - 1), ty = y / (AH - 1f);
            int y0 = Math.min(h - 2, (int) fy);
            float dy = fy - y0;
            float velo = ty < 0.6f ? 0.10f + 0.32f * ty / 0.6f : 0.42f + 0.30f * (ty - 0.6f) / 0.4f;
            for (int x = 0; x < AW; x++) {
                float fx = x * (w - 1f) / (AW - 1);
                int x0 = Math.min(w - 2, (int) fx), i = y0 * w + x0;
                float dx = fx - x0;
                for (int k = 0; k < 3; k++) q[k] = (c[k][i] * (1 - dx) + c[k][i + 1] * dx) * (1 - dy) + (c[k][i + w] * (1 - dx) + c[k][i + w + 1] * dx) * dy;
                float l = q[0] * 0.3f + q[1] * 0.59f + q[2] * 0.11f, f = FUERZA * (1 - velo);
                if (l > 125) f *= 125 / l; // una portada clara no aclara la pantalla
                float ruido = az.nextFloat() - 0.5f; // evita que se vean franjas
                int p = 0xFF;
                for (int k = 0; k < 3; k++) {
                    float s = Math.max(0, Math.min(255, l + (q[k] - l) * 1.25f));
                    p = p << 8 | Math.max(0, Math.min(255, Math.round(base[k] + (s - base[k]) * f + ruido)));
                }
                out[y * AW + x] = p;
            }
        }
        return out;
    }

    private static float[] borra(float[] a, int w, int h, int r, boolean hor) {
        float[] o = new float[a.length];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            float s = 0;
            for (int d = -r; d <= r; d++) s += hor ? a[y * w + Math.max(0, Math.min(w - 1, x + d))] : a[Math.max(0, Math.min(h - 1, y + d)) * w + x];
            o[y * w + x] = s / (2 * r + 1);
        }
        return o;
    }

    @Override
    public void draw(Canvas cv) {
        float t = ahora == null ? 1f : Math.min(1f, (SystemClock.uptimeMillis() - desde) / (float) CAMBIO);
        if (t >= 1f) antes = null;
        if (t < 1f || ahora == null) {
            if (antes == null) cv.drawColor(Ui.BG);
            else {
                pa.setAlpha(255);
                cv.drawBitmap(antes, null, getBounds(), pa);
            }
        }
        if (ahora != null) {
            pa.setAlpha(Math.round(255 * t * t * (3 - 2 * t)));
            cv.drawBitmap(ahora, null, getBounds(), pa);
        }
        if (t < 1f) invalidateSelf();
    }

    @Override
    public void setAlpha(int a) {
    }

    @Override
    public void setColorFilter(ColorFilter f) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}

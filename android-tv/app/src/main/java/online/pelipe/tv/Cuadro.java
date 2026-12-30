package online.pelipe.tv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 3.13: miniatura de un episodio cuando TMDB no tiene foto. Sale del propio video: la hoja «video-thumbs-0.jpg» que ya está en R2 para
 * adelantar/atrasar trae 100 cuadros de 192x108 (uno cada 10 s); se elige el más vistoso, se le quitan las barras negras y se guarda en el equipo.
 */
final class Cuadro {
    private Cuadro() {
    }

    interface Listo {
        void ok(File f);
    }

    private static final ExecutorService HILO = Executors.newSingleThreadExecutor(); // de una en una: no compite con las portadas
    private static volatile int turno = 0;

    /** Dirección de las hojas del primer enlace directo del episodio, o null. */
    static String base(List<Repo.Srv> srv) {
        for (Repo.Srv v : srv) {
            String b = v.direct ? PlayerActivity.thumbBaseOf(v.url) : null;
            if (b != null) return b;
        }
        return null;
    }

    private static File archivo(Context c, String base) {
        return new File(new File(c.getCacheDir(), "cuadros"), java.util.UUID.nameUUIDFromBytes(base.getBytes()).toString() + ".jpg");
    }

    /** El archivo ya hecho, o null. */
    static File guardado(Context c, String base) {
        File f = archivo(c, base);
        return f.length() > 0 ? f : null;
    }

    /** Lo pendiente se olvida (al salir de la ficha o al reproducir); al volver se pide otra vez. */
    static void cancelar() {
        turno++;
    }

    static void pedir(Context c0, final String base, final Listo cb) {
        final Context c = c0.getApplicationContext();
        final int t = turno;
        HILO.execute(new Runnable() {
            @Override
            public void run() {
                if (t != turno) return;
                final File f = archivo(c, base);
                try {
                    if (f.exists() && f.length() == 0 && System.currentTimeMillis() - f.lastModified() < 86400000L) return; // ese video no tiene hoja: se mira otra vez mañana
                    if (f.length() == 0) hacer(base, f);
                } catch (Throwable e) {
                    return; // sin internet: queda el número
                }
                if (f.length() == 0) return;
                Repo.MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.ok(f);
                    }
                });
            }
        });
    }

    private static void hacer(String base, File f) throws Exception {
        f.getParentFile().mkdirs();
        HttpURLConnection h = (HttpURLConnection) new URL(base + "0.jpg").openConnection();
        byte[] b;
        try {
            h.setConnectTimeout(Ui.ESPERA);
            h.setReadTimeout(Ui.ESPERA);
            h.setRequestProperty("User-Agent", "PelipeApp/2");
            int cod = h.getResponseCode();
            if (cod == 404) {
                new FileOutputStream(f).close(); // vacío = no tiene
                f.setLastModified(System.currentTimeMillis());
                return;
            }
            if (cod != 200) return;
            InputStream in = h.getInputStream();
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            byte[] x = new byte[16384];
            for (int n; (n = in.read(x)) > 0; ) {
                o.write(x, 0, n);
                if (o.size() > 6000000) return;
            }
            b = o.toByteArray();
        } finally {
            h.disconnect();
        }
        BitmapFactory.Options op = new BitmapFactory.Options();
        op.inPreferredConfig = Bitmap.Config.RGB_565; // la mitad de memoria
        Bitmap hoja = BitmapFactory.decodeByteArray(b, 0, b.length, op);
        if (hoja == null) return;
        int cols = Math.max(1, Math.round(hoja.getWidth() / 192f)), filas = Math.max(1, Math.round(hoja.getHeight() / 108f));
        int w = hoja.getWidth() / cols, a = hoja.getHeight() / filas;
        int[] px = new int[w * a];
        int fin = cols * filas - 1;
        while (fin > 0) { // las casillas del final de un video corto son negras
            leer(hoja, px, fin, cols, w, a);
            if (nota(px, w, a) > 0) break;
            fin--;
        }
        int mejor = -1;
        double top = 0;
        int ini = Math.round(fin * 0.2f), hasta = Math.max(ini, Math.round(fin * 0.8f)), paso = Math.max(1, (hasta - ini) / 16);
        for (int i = ini; i <= hasta; i += paso) {
            leer(hoja, px, i, cols, w, a);
            double n = nota(px, w, a);
            if (n > top) {
                top = n;
                mejor = i;
            }
        }
        if (mejor < 0) return;
        leer(hoja, px, mejor, cols, w, a);
        int[] r = marco(px, w, a);
        Bitmap s = Bitmap.createBitmap(px, r[1] * w + r[0], w, r[2] - r[0], r[3] - r[1], Bitmap.Config.ARGB_8888);
        hoja.recycle();
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream o = new FileOutputStream(tmp);
        try {
            s.compress(Bitmap.CompressFormat.JPEG, 90, o);
        } finally {
            o.close();
        }
        f.delete();
        tmp.renameTo(f);
    }

    private static void leer(Bitmap hoja, int[] px, int i, int cols, int w, int a) {
        hoja.getPixels(px, 0, w, (i % cols) * w, (i / cols) * a, w, a);
    }

    private static int luz(int c) {
        return (((c >> 16) & 255) * 77 + ((c >> 8) & 255) * 151 + (c & 255) * 28) >> 8;
    }

    /** Qué tan vistoso es un cuadro: contraste + detalle + color. 0 = negro o de un solo tono. */
    static double nota(int[] px, int w, int a) {
        double sum = 0, sum2 = 0, det = 0, col = 0;
        int n = 0;
        for (int y = 2; y < a - 2; y += 2) {
            for (int x = w / 8; x < w - w / 8; x += 2) { // sin los lados, donde un 4:3 trae barras
                int c = px[y * w + x], l = luz(c), r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                sum += l;
                sum2 += (double) l * l;
                det += Math.abs(l - luz(px[y * w + x + 1]));
                col += Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
                n++;
            }
        }
        double m = sum / n, dv = Math.sqrt(Math.max(0, sum2 / n - m * m));
        if (m < 12 || dv < 6) return 0;
        double v = dv + det / n * 2 + col / n * 0.35;
        if (m < 45) v *= m / 45; // muy oscuro
        if (m > 205) v *= 0.6; // casi blanco
        return v;
    }

    /** {izquierda, arriba, derecha, abajo} sin las barras negras. */
    static int[] marco(int[] px, int w, int a) {
        int iz = 0, de = w, ar = 0, ab = a, mx = w / 6, my = a / 6;
        while (iz < mx && negra(px, w, iz, 0, 0, 1, a)) iz++;
        while (w - de < mx && negra(px, w, de - 1, 0, 0, 1, a)) de--;
        while (ar < my && negra(px, w, iz, ar, 1, 0, de - iz)) ar++;
        while (a - ab < my && negra(px, w, iz, ab - 1, 1, 0, de - iz)) ab--;
        if (iz > 0) iz++; // el borde de la barra queda borroso
        if (de < w) de--;
        if (ar > 0) ar++;
        if (ab < a) ab--;
        return new int[]{iz, ar, de, ab};
    }

    private static boolean negra(int[] px, int w, int x, int y, int dx, int dy, int n) {
        int s = 0;
        for (int i = 0; i < n; i++) s += luz(px[(y + dy * i) * w + x + dx * i]);
        return s < 14 * n;
    }
}

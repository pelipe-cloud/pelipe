package online.pelipe.tv;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.net.Uri;
import android.os.Build;

import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

/**
 * "Seguir mirando" en la pantalla de inicio de Google TV / Android TV (2.60).
 * Cada película o serie en curso se publica como una tarjeta (póster, barra de progreso y «Reanudar»); al elegirla se abre su ficha.
 * Todo va en segundo plano y dentro de try/catch: si el sistema no lo permite, la app sigue igual y simplemente no se muestra la fila.
 */
@android.annotation.TargetApi(26)
final class WatchNext {
    private WatchNext() {
    }

    private static final Map<String, Long> LAST = new HashMap<String, Long>();
    private static boolean diag = false, insDiag = false;

    private static boolean on(Context c) {
        return Build.VERSION.SDK_INT >= 26 && c.getPackageManager().hasSystemFeature("android.software.leanback");
    }

    /** Publica o actualiza la tarjeta. t y d en segundos (d = duración; 0 si aún no se empezó, p. ej. «siguiente episodio»). */
    static void update(final Context c0, final String id, final long t, final long d, final int s, final int e) {
        if (id == null || !on(c0)) return;
        if (Perfiles.activo(c0) != 0) {
            // 2.71: solo el perfil principal publica en Google TV; se avisa una vez para saber si ese es el motivo
            if (!diag) {
                diag = true;
                ErrLog.report(c0.getApplicationContext(), "watchnext", id, "", 0, "no se publica: hay un perfil extra activo (solo el principal publica «Seguir mirando»)");
            }
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST.get(id);
        if (last != null && now - last < 30000) return; // como mucho una vez cada 30 s por título
        LAST.put(id, now);
        final Context c = c0.getApplicationContext();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    JSONObject it = Repo.byId(id);
                    if (it == null) return;
                    if (t < 60 && s <= 0) return; // una película que apenas empezó no se publica
                    // 2.69: diagnóstico (una vez por sesión) para ver en #/errores por qué no sale «Seguir mirando»
                    if (!diag) {
                        diag = true;
                        boolean perm = Build.VERSION.SDK_INT < 23 || c.checkSelfPermission("com.android.providers.tv.permission.WRITE_EPG_DATA") == android.content.pm.PackageManager.PERMISSION_GRANTED;
                        ErrLog.report(c, "watchnext", Repo.titulo(it), "", 0, "intento de publicar · permiso WRITE_EPG_DATA " + (perm ? "SÍ" : "NO concedido") + " · Android " + Build.VERSION.SDK_INT);
                    }
                    String title = Repo.titulo(it);
                    if (s > 0) title += "  ·  T" + s + " E" + e;
                    // 2.74: vuelve al contenido exacto de la 2.70 (con el que el sistema sí aceptaba la tarjeta); los campos añadidos en 2.71/2.72
                    // (descripción, episodio, duración siempre) coinciden con los cierres de la app al salir del reproductor
                    ContentValues v = new ContentValues();
                    v.put(TvContract.WatchNextPrograms.COLUMN_TYPE, TvContract.WatchNextPrograms.TYPE_MOVIE);
                    v.put(TvContract.WatchNextPrograms.COLUMN_WATCH_NEXT_TYPE, TvContract.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE);
                    v.put(TvContract.WatchNextPrograms.COLUMN_LAST_ENGAGEMENT_TIME_UTC_MILLIS, System.currentTimeMillis());
                    v.put(TvContract.WatchNextPrograms.COLUMN_TITLE, title);
                    String img = Repo.poster(it);
                    if (img != null && img.startsWith("http")) {
                        v.put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_URI, img);
                        v.put(TvContract.WatchNextPrograms.COLUMN_POSTER_ART_ASPECT_RATIO, TvContract.WatchNextPrograms.ASPECT_RATIO_2_3);
                    }
                    if (d > 0) {
                        v.put(TvContract.WatchNextPrograms.COLUMN_DURATION_MILLIS, (int) Math.min(Integer.MAX_VALUE, d * 1000L));
                        v.put(TvContract.WatchNextPrograms.COLUMN_LAST_PLAYBACK_POSITION_MILLIS, (int) Math.min(Integer.MAX_VALUE, t * 1000L));
                    }
                    v.put(TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID, id);
                    Intent open = new Intent(c, MainActivity.class).setAction("online.pelipe.tv.OPEN").putExtra("open_id", id);
                    v.put(TvContract.WatchNextPrograms.COLUMN_INTENT_URI, open.toUri(Intent.URI_INTENT_SCHEME));
                    if (!insDiag) ErrLog.report(c, "watchnext", Repo.titulo(it), "paso1", 0, "preparado, voy a buscar tarjetas anteriores");
                    // tarjetas anteriores de este título (por la misma vía de consulta que ya funcionaba): se borran una por una y se publica una sola
                    java.util.ArrayList<Long> viejas = findAll(c, id);
                    for (Long row : viejas) {
                        try {
                            c.getContentResolver().delete(ContentUris.withAppendedId(TvContract.WatchNextPrograms.CONTENT_URI, row), null, null);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (!insDiag) ErrLog.report(c, "watchnext", Repo.titulo(it), "paso2", 0, "borradas " + viejas.size() + ", voy a insertar");
                    ErrLog.trail(c, "watchnext antes de insert");
                    android.net.Uri u = c.getContentResolver().insert(TvContract.WatchNextPrograms.CONTENT_URI, v);
                    ErrLog.trail(c, "watchnext insertado");
                    if (!insDiag) {
                        insDiag = true;
                        ErrLog.report(c, "watchnext", Repo.titulo(it), "paso3", 0, u == null ? "insert devolvió null (el sistema lo rechazó)" : "insertado OK: " + u);
                    }
                } catch (Throwable ex) {
                    ErrLog.report(c, "watchnext", "", "", 0, ex.toString());
                }
            }
        });
    }

    /** Quita la tarjeta (terminó la película o se quitó de «Continuar viendo»). */
    static void remove(Context c0, final String id) {
        if (id == null || !on(c0) || Perfiles.activo(c0) != 0) return;
        LAST.remove(id);
        final Context c = c0.getApplicationContext();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    long row = find(c, id);
                    if (row >= 0) c.getContentResolver().delete(ContentUris.withAppendedId(TvContract.WatchNextPrograms.CONTENT_URI, row), null, null);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private static java.util.ArrayList<Long> findAll(Context c, String id) {
        java.util.ArrayList<Long> out = new java.util.ArrayList<Long>();
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI,
                    new String[]{TvContract.WatchNextPrograms._ID, TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID}, null, null, null);
            while (cur != null && cur.moveToNext()) {
                if (id.equals(cur.getString(1))) out.add(cur.getLong(0));
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return out;
    }

    private static long find(Context c, String id) {
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(TvContract.WatchNextPrograms.CONTENT_URI,
                    new String[]{TvContract.WatchNextPrograms._ID, TvContract.WatchNextPrograms.COLUMN_INTERNAL_PROVIDER_ID}, null, null, null);
            while (cur != null && cur.moveToNext()) {
                if (id.equals(cur.getString(1))) return cur.getLong(0);
            }
        } catch (Throwable ignored) {
        } finally {
            if (cur != null) cur.close();
        }
        return -1;
    }
}

package online.pelipe.tv;

import android.content.Context;

import org.json.JSONObject;

import java.util.Calendar;

/**
 * 2.92: estadísticas de visualización para el administrador. Anónimo: solo título, hora y minutos vistos (sin cuenta ni nombre).
 * Se envía una vez por sesión de reproducción con al menos 3 minutos vistos, a la colección «vistas». No se envía en perfil infantil.
 */
final class Vistas {
    private Vistas() {
    }

    static void enviar(Context c0, final JSONObject it, final long msVistos, final boolean serie) {
        try {
            if (it == null || msVistos < 180000L || Repo.modoNinos) return;
            final Context c = c0.getApplicationContext();
            final String id = Repo.id(it), titulo = Repo.titulo(it);
            if (id.isEmpty()) return;
            Repo.IO.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        String tk = Likes.token(c);
                        if (tk == null) return;
                        Calendar cal = Calendar.getInstance();
                        JSONObject o = new JSONObject();
                        o.put("peli", id);
                        o.put("titulo", titulo);
                        o.put("tipo", serie ? "serie" : "pelicula");
                        o.put("min", (int) (msVistos / 60000L));
                        o.put("hora", cal.get(Calendar.HOUR_OF_DAY));
                        o.put("dia", cal.get(Calendar.DAY_OF_WEEK) - 1);
                        o.put("equipo", Ui.tv(c) ? "TV" : "Celular");
                        o.put("t", System.currentTimeMillis());
                        JSONObject body = new JSONObject().put("fields", Sync.toFs(o).getJSONObject("mapValue").getJSONObject("fields"));
                        Repo.http("POST", "https://firestore.googleapis.com/v1/projects/" + Repo.fbProject + "/databases/(default)/documents/vistas", body.toString(), 10000, tk);
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static final java.util.Set<String> BUSCADAS = new java.util.HashSet<String>();

    /** 3.05: búsqueda sin resultados. Una vez por texto en cada apertura; nunca en el perfil infantil. */
    static void busqueda(Context c0, String txt) {
        final String b = txt == null ? "" : txt.trim();
        if (b.length() < 3 || b.length() > 60 || Repo.modoNinos || BUSCADAS.size() > 14 || !BUSCADAS.add(Repo.norm(b))) return;
        final Context c = c0.getApplicationContext();
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    String tk = Likes.token(c);
                    if (tk == null) return;
                    JSONObject o = new JSONObject().put("busca", b).put("equipo", Ui.tv(c) ? "TV" : "Celular").put("t", System.currentTimeMillis());
                    JSONObject body = new JSONObject().put("fields", Sync.toFs(o).getJSONObject("mapValue").getJSONObject("fields"));
                    Repo.http("POST", "https://firestore.googleapis.com/v1/projects/" + Repo.fbProject + "/databases/(default)/documents/vistas", body.toString(), 10000, tk);
                } catch (Throwable ignored) {
                }
            }
        });
    }
}

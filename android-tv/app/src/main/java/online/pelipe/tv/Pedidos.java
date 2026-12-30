package online.pelipe.tv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Solicitudes de películas / series y aviso «Ya está lo que pediste».
 * Se guardan en este equipo (prefs "pedidos2") y, con la cuenta vinculada, también en users/{uid}.pedidos
 * (mismo formato que la web: k, id, titulo, ot, anio, tipo, t, v). El aviso solo existe cuando algo pedido ya está en el catálogo.
 */
final class Pedidos {
    private Pedidos() {
    }

    private static final String PREF = "pedidos2";

    static String norm(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase();
        return n.replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static JSONArray read(Context c) {
        try {
            return new JSONArray(Repo.sp(c).getString(PREF, "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private static void write(Context c, JSONArray a) {
        try {
            JSONArray out = new JSONArray();
            int from = Math.max(0, a.length() - 40);
            for (int i = from; i < a.length(); i++) out.put(a.get(i));
            Repo.sp(c).edit().putString(PREF, out.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private static void subir(Context c) {
        Repo.sp(c).edit().putBoolean("pedidos_dirty", true).apply();
        Sync.touch(c, 2500);
    }

    /** Guarda una solicitud recién enviada. id = id de TMDB ("" si fue texto libre). */
    static void add(Context c, String id, String titulo, String ot, String anio, String tipo) {
        if (titulo == null || titulo.trim().isEmpty()) return;
        try {
            String k = (id != null && !id.isEmpty()) ? "tmdb:" + id : "txt:" + norm(titulo);
            JSONArray a = read(c), out = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (!k.equals(a.getJSONObject(i).optString("k", ""))) out.put(a.get(i));
            JSONObject x = new JSONObject();
            x.put("k", k);
            x.put("id", id == null ? "" : id);
            x.put("titulo", titulo);
            x.put("ot", ot == null ? "" : ot);
            x.put("anio", anio == null ? "" : anio);
            x.put("tipo", tipo == null ? "" : tipo);
            x.put("t", System.currentTimeMillis());
            x.put("v", 0);
            out.put(x);
            write(c, out);
            subir(c);
        } catch (Exception ignored) {
        }
    }

    // ---- 3.05: «Avísame». Un estreno se guarda como solicitud (k = tmdb:<id>); una serie en emisión como k = ep:<id de la serie>,
    // con los episodios que ya había en "anio" y sin título (mismo formato que la web). v = 1: ya no quiere avisos.
    private static boolean esEp(JSONObject x) {
        return x.optString("k", "").startsWith("ep:");
    }

    private static int num(JSONObject x) {
        try {
            return Integer.parseInt(x.optString("anio", "0"));
        } catch (Exception e) {
            return 0;
        }
    }

    private static JSONObject buscar(JSONArray a, String k) {
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && k.equals(x.optString("k", ""))) return x;
        }
        return null;
    }

    static boolean sigue(Context c, String k) {
        JSONObject x = buscar(read(c), k);
        return x != null && x.optInt("v", 0) == 0;
    }

    static void seguirSerie(Context c, JSONObject serie) {
        try {
            String k = "ep:" + Repo.id(serie);
            JSONArray a = read(c), out = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (!k.equals(a.getJSONObject(i).optString("k", ""))) out.put(a.get(i));
            out.put(new JSONObject().put("k", k).put("id", "").put("titulo", "").put("ot", "").put("anio", String.valueOf(Repo.epCount(serie)))
                    .put("tipo", "ep").put("t", System.currentTimeMillis()).put("v", 0));
            write(c, out);
            subir(c);
        } catch (Exception ignored) {
        }
    }

    static void dejar(Context c, String k) {
        try {
            JSONArray a = read(c);
            JSONObject x = buscar(a, k);
            if (x == null) return;
            x.put("v", 1).put("t", System.currentTimeMillis());
            write(c, a);
            subir(c);
        } catch (Exception ignored) {
        }
    }

    /** {temporada, episodio} del primer episodio nuevo de una serie que sigue, o null si no hay. */
    static int[] epNuevo(Context c, JSONObject p) {
        if (!Repo.isSerie(p)) return null;
        JSONObject x = buscar(read(c), "ep:" + Repo.id(p));
        if (x == null || x.optInt("v", 0) != 0) return null;
        int n = 0, base = num(x);
        for (Repo.Season s : Repo.seasons(p)) for (Repo.Ep e : s.eps) if (n++ == base) return new int[]{s.n, e.n};
        return null;
    }

    /** Clave del aviso: cambia con cada episodio nuevo, para que se vuelva a anunciar. */
    static String clave(Context c, JSONObject p) {
        return Repo.id(p) + (epNuevo(c, p) != null ? "#" + Repo.epCount(p) : "");
    }

    private static boolean coincide(JSONObject x, JSONObject p) {
        if (esEp(x)) return false;
        String tm = Repo.str(p, "tmdb"), xid = x.optString("id", "");
        if (!xid.isEmpty() && !tm.isEmpty() && xid.equals(tm)) return true;
        String t = norm(Repo.titulo(p));
        if (t.isEmpty()) return false;
        boolean mismo = t.equals(norm(x.optString("titulo", "")));
        String ot = norm(x.optString("ot", ""));
        if (!mismo && !ot.isEmpty() && t.equals(ot)) mismo = true;
        if (!mismo) return false;
        String ya = x.optString("anio", ""), pa = Repo.str(p, "anio");
        if (ya.matches("\\d{4}") && pa.matches("\\d{4}") && Math.abs(Integer.parseInt(ya) - Integer.parseInt(pa)) > 1) return false;
        return true;
    }

    /** Títulos del catálogo que se pidieron y todavía no se han visto. */
    static List<JSONObject> pendientes(Context c, List<JSONObject> catalogo) {
        List<JSONObject> out = new ArrayList<JSONObject>();
        JSONArray a = read(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x == null || x.optInt("v", 0) != 0) continue;
            for (JSONObject p : catalogo) {
                boolean si = esEp(x) ? x.optString("k").equals("ep:" + Repo.id(p)) && Repo.epCount(p) > num(x) : coincide(x, p);
                if (si && Repo.visible(p)) {
                    if (!out.contains(p)) out.add(p);
                    break;
                }
            }
        }
        return out;
    }

    /** Abrir un título del catálogo (por el camino que sea) marca como visto el aviso de esa solicitud. */
    static void vistoPorItem(Context c, JSONObject p) {
        try {
            JSONArray a = read(c);
            boolean ch = false;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x != null && x.optInt("v", 0) == 0 && x.optString("k").equals("ep:" + Repo.id(p)) && Repo.epCount(p) > num(x)) {
                    x.put("anio", String.valueOf(Repo.epCount(p))).put("t", System.currentTimeMillis());
                    ch = true;
                } else if (x != null && x.optInt("v", 0) == 0 && coincide(x, p)) {
                    x.put("v", 1);
                    ch = true;
                }
            }
            if (ch) {
                write(c, a);
                subir(c);
            }
        } catch (Exception ignored) {
        }
    }

    interface Hacer {
        void seguir();
    }

    /** Botón «Avísame» con la campana del menú; al tocarlo cambia a «Te avisaremos». */
    static android.view.View boton(final android.app.Activity a, final String k, final Hacer h) {
        final android.widget.FrameLayout f = new android.widget.FrameLayout(a);
        f.setClipChildren(false);
        pintar(a, f, k, h, false);
        return f;
    }

    private static void pintar(final android.app.Activity a, final android.widget.FrameLayout f, final String k, final Hacer h, boolean foco) {
        final boolean on = sigue(a, k);
        android.widget.TextView b = Ui.conIcono(Ui.chip(a, on ? "Te avisaremos" : "Avísame", on), R.drawable.ic_nav_bell, 0xFFFFFFFF, 18);
        b.setOnClickListener(new android.view.View.OnClickListener() {
            @Override
            public void onClick(android.view.View v) {
                if (on) dejar(a, k);
                else h.seguir();
                pintar(a, f, k, h, true);
                android.widget.Toast.makeText(a, on ? "Listo, ya no te avisaremos." : "Te avisaremos al abrir la app.", android.widget.Toast.LENGTH_SHORT).show();
            }
        });
        f.removeAllViews();
        f.addView(b, new android.widget.FrameLayout.LayoutParams(android.view.ViewGroup.LayoutParams.WRAP_CONTENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT));
        if (foco) b.requestFocus();
    }

    // ---- cuenta ----
    static JSONArray cloudOut(Context c) {
        return read(c);
    }

    static boolean sucio(Context c) {
        return Repo.sp(c).getBoolean("pedidos_dirty", false);
    }

    static void limpio(Context c) {
        Repo.sp(c).edit().putBoolean("pedidos_dirty", false).apply();
    }

    /** Une lo que hay en la cuenta con lo local. Si lo local tiene algo que la cuenta no, se marca para subir. */
    static void mergeCloud(Context c, JSONArray nube) {
        try {
            JSONArray loc = read(c), out = new JSONArray();
            boolean subir = false;
            for (int i = 0; i < loc.length(); i++) out.put(loc.get(i));
            for (int i = 0; i < nube.length(); i++) {
                JSONObject n = nube.optJSONObject(i);
                if (n == null || n.optString("k", "").isEmpty()) continue;
                JSONObject l = null;
                for (int j = 0; j < out.length(); j++) if (n.optString("k").equals(out.getJSONObject(j).optString("k"))) l = out.getJSONObject(j);
                if (l == null) {
                    out.put(new JSONObject().put("k", n.optString("k")).put("id", n.optString("id", "")).put("titulo", n.optString("titulo", ""))
                            .put("ot", n.optString("ot", "")).put("anio", n.optString("anio", "")).put("tipo", n.optString("tipo", ""))
                            .put("t", n.optLong("t", 0)).put("v", n.optInt("v", 0) != 0 ? 1 : 0));
                } else if (n.optLong("t", 0) > l.optLong("t", 0)) { // manda lo último que hizo la persona, en cualquier equipo
                    l.put("anio", n.optString("anio", "")).put("t", n.optLong("t", 0)).put("v", n.optInt("v", 0) != 0 ? 1 : 0);
                } else if (n.optLong("t", 0) < l.optLong("t", 0)) {
                    subir = true;
                } else if (n.optInt("v", 0) != 0 && l.optInt("v", 0) == 0) {
                    l.put("v", 1);
                } else if (n.optInt("v", 0) == 0 && l.optInt("v", 0) != 0) {
                    subir = true;
                }
            }
            for (int j = 0; j < loc.length(); j++) {
                boolean estaba = false;
                for (int i = 0; i < nube.length(); i++) {
                    JSONObject n = nube.optJSONObject(i);
                    if (n != null && n.optString("k").equals(loc.getJSONObject(j).optString("k"))) estaba = true;
                }
                if (!estaba) subir = true;
            }
            write(c, out);
            if (subir) Repo.sp(c).edit().putBoolean("pedidos_dirty", true).apply();
        } catch (Exception ignored) {
        }
    }
}

package online.pelipe.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.ProtocolException;
import java.net.URL;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Datos de la app: catálogo (el mismo catalogo.json del sitio), configuración, progreso y lista. */
final class Repo {
    static final String SITE = "https://pelipe.online";
    static final String FB_KEY = "AIzaSyDkqPEXOkNBAI4xV5M8jdgQoPHP7IAxo6c";
    static final String FB_DOCS = "https://firestore.googleapis.com/v1/projects/pelipe-m/databases/(default)/documents/";

    static final ExecutorService IO = Executors.newFixedThreadPool(3);
    static final Handler MAIN = new Handler(Looper.getMainLooper());

    static volatile List<JSONObject> all = new ArrayList<JSONObject>();
    static long loadedAt = 0;
    static String lastHash = "";

    // Configuración remota (se lee de config.js del sitio)
    static String tmdbKey = "", tmdbLang = "es-MX";
    static String fbKey = "", fbProject = "";
    static boolean accesoApp = false;
    static String pagoUrl = "";
    static String whatsapp = "";
    static String precio = "";

    interface Listener {
        void onData();
        void onError(String msg);
    }

    /* ---------------- red ---------------- */

    static final class HttpErr extends IOException {
        final int code;
        HttpErr(int code, String body) {
            super("HTTP " + code + " " + body);
            this.code = code;
        }
    }

    static String http(String method, String url, String body, int timeoutMs) throws IOException {
        return http(method, url, body, timeoutMs, null);
    }

    static String http(String method, String url, String body, int timeoutMs, String bearer) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setRequestProperty("User-Agent", "PelipeApp/2");
        c.setRequestProperty("Referer", SITE + "/");
        if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
        try {
            c.setRequestMethod(method);
        } catch (ProtocolException e) {
            c.setRequestMethod("POST");
            c.setRequestProperty("X-HTTP-Method-Override", method);
        }
        if (body != null) {
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
        }
        int code = c.getResponseCode();
        InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
        String s = in == null ? "" : readAll(in);
        c.disconnect();
        if (code >= 400) throw new HttpErr(code, s);
        return s;
    }

    static String readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
        in.close();
        return bo.toString("UTF-8");
    }

    static String readFile(File f) throws IOException {
        return readAll(new FileInputStream(f));
    }

    static void writeFile(File f, String s) {
        try {
            FileOutputStream o = new FileOutputStream(f);
            o.write(s.getBytes("UTF-8"));
            o.close();
        } catch (Exception ignored) {
        }
    }

    /* ---------------- catálogo ---------------- */

    private static String hash(String s) {
        return s.length() + ":" + s.hashCode();
    }

    private static List<JSONObject> parse(String s) throws Exception {
        JSONObject root = new JSONObject(s);
        JSONArray arr = root.optJSONArray("peliculas");
        List<JSONObject> l = new ArrayList<JSONObject>();
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && !str(o, "id").isEmpty() && !str(o, "titulo").isEmpty()) l.add(o);
            }
        }
        Collections.sort(l, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                return Long.compare(b.optLong("creado", 0), a.optLong("creado", 0));
            }
        });
        return l;
    }

    /** Entrega el catálogo guardado enseguida y lo refresca en segundo plano (solo avisa si cambió). */
    static void load(Context ctx, final boolean force, final Listener l) {
        final Context app = ctx.getApplicationContext();
        if (!force && !all.isEmpty() && System.currentTimeMillis() - loadedAt < 300000) {
            l.onData();
            return;
        }
        final boolean haveMem = !all.isEmpty();
        if (haveMem) l.onData();
        IO.execute(new Runnable() {
            @Override
            public void run() {
                File f = new File(app.getFilesDir(), "catalogo.json");
                boolean delivered = haveMem;
                if (!delivered && f.exists()) {
                    try {
                        String s = readFile(f);
                        List<JSONObject> c = parse(s);
                        if (!c.isEmpty()) {
                            all = c;
                            lastHash = hash(s);
                            delivered = true;
                            MAIN.post(new Runnable() {
                                @Override
                                public void run() {
                                    l.onData();
                                }
                            });
                        }
                    } catch (Exception ignored) {
                    }
                }
                try {
                    String s = http("GET", SITE + "/catalogo.json?t=" + (System.currentTimeMillis() / 60000), null, 15000);
                    String h = hash(s);
                    List<JSONObject> c = parse(s);
                    loadedAt = System.currentTimeMillis();
                    if (!h.equals(lastHash) || !delivered) {
                        all = c;
                        lastHash = h;
                        writeFile(f, s);
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                l.onData();
                            }
                        });
                    }
                } catch (Exception e) {
                    if (!delivered) {
                        MAIN.post(new Runnable() {
                            @Override
                            public void run() {
                                l.onError("No se pudo cargar el catálogo. Revisa tu conexión a internet.");
                            }
                        });
                    }
                }
            }
        });
    }

    /* ---------------- configuración (config.js del sitio) ---------------- */

    static void loadConfig(Context ctx, final Runnable done) {
        final Context app = ctx.getApplicationContext();
        final SharedPreferences p0 = sp(app);
        final String cached = p0.getString("cfgjs", null);
        if (cached != null) {
            // Arranque rápido: se usa la configuración guardada y se actualiza en segundo plano
            applyConfig(cached);
            MAIN.post(done);
        }
        final boolean fast = cached != null;
        IO.execute(new Runnable() {
            @Override
            public void run() {
                SharedPreferences p = sp(app);
                String js = null;
                try {
                    js = http("GET", SITE + "/config.js?t=" + (System.currentTimeMillis() / 60000), null, 8000);
                    p.edit().putString("cfgjs", js).apply();
                } catch (Exception e) {
                    js = p.getString("cfgjs", null);
                }
                if (js != null) applyConfig(js);
                if (!fast) MAIN.post(done);
            }
        });
    }

    private static String cfgStr(String js, String key) {
        Matcher m = Pattern.compile("(?m)^\\s*" + key + "\\s*:\\s*\"([^\"]*)\"").matcher(js);
        return m.find() ? m.group(1) : "";
    }

    private static void applyConfig(String js) {
        StringBuilder sb = new StringBuilder();
        for (String line : js.split("\n")) {
            if (!line.trim().startsWith("//")) sb.append(line).append('\n');
        }
        String clean = sb.toString();
        Matcher m = Pattern.compile("(?m)^\\s*ACCESO_APP\\s*:\\s*(true|false)").matcher(clean);
        accesoApp = m.find() && "true".equals(m.group(1));
        pagoUrl = cfgStr(clean, "PAGO_URL");
        whatsapp = cfgStr(clean, "WHATSAPP");
        precio = cfgStr(clean, "PRECIO_APP");
        tmdbKey = cfgStr(clean, "TMDB_API_KEY");
        fbKey = cfgStr(clean, "apiKey");
        fbProject = cfgStr(clean, "projectId");
        String lg = cfgStr(clean, "LANG");
        if (!lg.isEmpty()) tmdbLang = lg;
        if (pagoUrl.contains("...")) pagoUrl = "";
        if (whatsapp.contains("XXXX")) whatsapp = "";
    }


    /* ---------------- dirección y reparto (TMDB, con la misma clave del sitio) ---------------- */

    interface CreditsCb {
        void done(JSONObject r);
    }

    /** Devuelve {"dir":[{n,f,r}], "rep":[{n,f,r}]} o null. Se guarda en el teléfono para no repetir la consulta. */
    static void credits(final Context ctx, final JSONObject o, final CreditsCb cb) {
        final Context app = ctx.getApplicationContext();
        final String id = id(o);
        IO.execute(new Runnable() {
            @Override
            public void run() {
                JSONObject res = null;
                try {
                    SharedPreferences p = sp(app);
                    String c = p.getString("cr2_" + id, null);
                    if (c != null) {
                        res = new JSONObject(c);
                    } else if (!tmdbKey.isEmpty()) {
                        try {
                            res = fetchCredits(o);
                        } catch (Exception e1) {
                            res = fetchCredits(o); // un reintento por si la red falló un instante
                        }
                        if (res != null) p.edit().putString("cr2_" + id, res.toString()).apply();
                    }
                } catch (Exception e) {
                    res = null;
                }
                final JSONObject out = res;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.done(out);
                    }
                });
            }
        });
    }

    private static JSONObject fetchCredits(JSONObject o) throws Exception {
        boolean tv = isSerie(o);
        String tipo = tv ? "tv" : "movie";
        String base = "https://api.themoviedb.org/3";
        String q = "api_key=" + java.net.URLEncoder.encode(tmdbKey, "UTF-8") + "&language=" + java.net.URLEncoder.encode(tmdbLang, "UTF-8");
        String y = str(o, "anio");
        if (!y.matches("\\d{4}")) y = "";
        int tid = str(o, "tmdb").matches("\\d+") ? Integer.parseInt(str(o, "tmdb")) : 0; // si el catálogo trae el id de TMDB, se usa directo
        if (tid == 0) tid = buscarId(tipo, tv, titulo(o), y, base, q);
        if (tid == 0) return null;
        JSONObject cr = new JSONObject(http("GET", base + "/" + tipo + "/" + tid + "/credits?" + q, null, 9000));
        JSONArray dir = new JSONArray();
        if (tv) {
            JSONArray cb = new JSONObject(http("GET", base + "/tv/" + tid + "?" + q, null, 9000)).optJSONArray("created_by");
            for (int i = 0; cb != null && i < cb.length() && dir.length() < 3; i++) dir.put(person(cb.getJSONObject(i), "Creación"));
        } else {
            JSONArray crew = cr.optJSONArray("crew");
            for (int i = 0; crew != null && i < crew.length() && dir.length() < 3; i++) {
                JSONObject c = crew.getJSONObject(i);
                if ("Director".equals(c.optString("job"))) dir.put(person(c, "Dirección"));
            }
        }
        JSONArray rep = new JSONArray();
        JSONArray cast = cr.optJSONArray("cast");
        for (int i = 0; cast != null && i < cast.length() && rep.length() < 12; i++) {
            JSONObject c = cast.getJSONObject(i);
            rep.put(person(c, c.optString("character", "")));
        }
        if (dir.length() == 0 && rep.length() == 0) return null;
        JSONObject out = new JSONObject();
        out.put("dir", dir);
        out.put("rep", rep);
        return out;
    }



    /** Imágenes y duración de los episodios de una temporada (TMDB): {"<ep>":{"s":"/ruta.jpg","r":minutos,"n":"nombre","o":"sinopsis"}} o null. Se guarda en el teléfono. */
    static void stills(final Context ctx, final JSONObject o, final int season, final CreditsCb cb) {
        final Context app = ctx.getApplicationContext();
        final String id = id(o);
        IO.execute(new Runnable() {
            @Override
            public void run() {
                JSONObject res = null;
                try {
                    SharedPreferences p = sp(app);
                    String k = "st2_" + id + "_" + season; // 2.69: ahora también nombre y sinopsis del episodio
                    String c = p.getString(k, null);
                    if (c != null) res = new JSONObject(c);
                    // 3.10: si a algún episodio le faltaba la foto, se vuelve a preguntar cada 3 días (antes quedaba así para siempre)
                    if (res != null && !tmdbKey.isEmpty() && c.contains("\"s\":\"\"") && System.currentTimeMillis() - p.getLong(k + "_t", 0) > 3 * 86400000L) {
                        p.edit().putLong(k + "_t", System.currentTimeMillis()).apply();
                        try {
                            JSONObject nv = fetchStills(o, season);
                            if (nv != null && nv.length() > 0) {
                                res = nv;
                                p.edit().putString(k, res.toString()).apply();
                            }
                        } catch (Exception ignored) {
                        }
                    }
                    if (c == null && !tmdbKey.isEmpty()) {
                        try {
                            res = fetchStills(o, season);
                        } catch (Exception e1) {
                            res = fetchStills(o, season);
                        }
                        if (res != null) p.edit().putString(k, res.toString()).apply();
                    }
                } catch (Exception e) {
                    res = null;
                }
                final JSONObject out = porTitulo(o, season, res);
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.done(out);
                    }
                });
            }
        });
    }

    /** 3.09: si nuestra numeración no es la de TMDB, cada episodio toma la foto, los minutos y la sinopsis del que tiene su mismo título. */
    private static JSONObject porTitulo(JSONObject o, int season, JSONObject tm) {
        if (tm == null) return null;
        try {
            List<Integer> n = new ArrayList<Integer>(), tn = new ArrayList<Integer>();
            List<String> t = new ArrayList<String>(), tt = new ArrayList<String>();
            for (Season s : seasonsParse(o)) if (s.n == season) { // sin la copia guardada: esto corre en otro hilo
                List<Ep> l = new ArrayList<Ep>(s.eps);
                l.addAll(s.espera);
                for (Ep e : l) {
                    n.add(e.n);
                    t.add(e.titulo);
                }
            }
            for (java.util.Iterator<String> it = tm.keys(); it.hasNext(); ) tn.add(Integer.parseInt(it.next()));
            java.util.Collections.sort(tn);
            for (Integer k : tn) tt.add(tm.getJSONObject(String.valueOf(k)).optString("n", ""));
            JSONObject out = new JSONObject();
            for (java.util.Map.Entry<Integer, Integer> e : Empareja.hacer(n, t, tn, tt).entrySet()) out.put(String.valueOf(e.getKey()), tm.getJSONObject(String.valueOf(e.getValue())));
            return out;
        } catch (Exception e) {
            return tm;
        }
    }

    private static JSONObject fetchStills(JSONObject o, int season) throws Exception {
        String base = "https://api.themoviedb.org/3";
        String q = "api_key=" + java.net.URLEncoder.encode(tmdbKey, "UTF-8") + "&language=" + java.net.URLEncoder.encode(tmdbLang, "UTF-8");
        String y = str(o, "anio");
        if (!y.matches("\\d{4}")) y = "";
        int tid = str(o, "tmdb").matches("\\d+") ? Integer.parseInt(str(o, "tmdb")) : 0;
        if (tid == 0) tid = buscarId("tv", true, titulo(o), y, base, q);
        if (tid == 0) return null;
        JSONArray eps = new JSONObject(http("GET", base + "/tv/" + tid + "/season/" + season + "?" + q, null, 9000)).optJSONArray("episodes");
        if (eps == null) return null;
        JSONObject out = new JSONObject();
        for (int i = 0; i < eps.length(); i++) {
            JSONObject e = eps.getJSONObject(i);
            JSONObject x = new JSONObject();
            x.put("s", e.isNull("still_path") ? "" : e.optString("still_path", ""));
            x.put("r", e.optInt("runtime", 0));
            x.put("n", e.optString("name", ""));
            x.put("o", e.optString("overview", ""));
            out.put(String.valueOf(e.optInt("episode_number")), x);
        }
        return out;
    }

    /* ---------------- tráiler: prioriza inglés u original (TMDB); si no, el guardado en el catálogo ---------------- */

    interface TrailerCb {
        void done(String ytId);
    }

    static void trailerId(final Context ctx, final JSONObject o, final TrailerCb cb) {
        final Context app = ctx.getApplicationContext();
        final String id = id(o);
        IO.execute(new Runnable() {
            @Override
            public void run() {
                String yt = "";
                try {
                    SharedPreferences p = sp(app);
                    String c = p.getString("tr3_" + id, null);
                    if (c != null) yt = c;
                    else if (!tmdbKey.isEmpty()) {
                        yt = fetchTrailer(o);
                        if (!yt.isEmpty()) p.edit().putString("tr3_" + id, yt).apply();
                    }
                } catch (Exception e) {
                    yt = "";
                }
                if (yt.isEmpty()) yt = youtubeId(str(o, "trailer"));
                final String out = yt;
                MAIN.post(new Runnable() {
                    @Override
                    public void run() {
                        cb.done(out);
                    }
                });
            }
        });
    }

    private static String fetchTrailer(JSONObject o) throws Exception {
        boolean tv = isSerie(o);
        String tipo = tv ? "tv" : "movie";
        String base = "https://api.themoviedb.org/3";
        String key = java.net.URLEncoder.encode(tmdbKey, "UTF-8");
        String q = "api_key=" + key + "&language=" + java.net.URLEncoder.encode(tmdbLang, "UTF-8");
        String y = str(o, "anio");
        if (!y.matches("\\d{4}")) y = "";
        int tid = str(o, "tmdb").matches("\\d+") ? Integer.parseInt(str(o, "tmdb")) : 0;
        if (tid == 0) tid = buscarId(tipo, tv, titulo(o), y, base, q);
        if (tid == 0) return "";
        String orig = new JSONObject(http("GET", base + "/" + tipo + "/" + tid + "?api_key=" + key + "&language=en-US", null, 9000)).optString("original_language", "en");
        String langs = "en,null" + ("en".equals(orig) ? "" : "," + orig);
        JSONArray vs = new JSONObject(http("GET", base + "/" + tipo + "/" + tid + "/videos?api_key=" + key + "&language=en-US&include_video_language=" + langs, null, 9000)).optJSONArray("results");
        String best = "";
        double bs = 0;
        for (int i = 0; vs != null && i < vs.length(); i++) {
            JSONObject v = vs.optJSONObject(i);
            if (v == null || !"YouTube".equals(v.optString("site"))) continue;
            String k = v.optString("key", "");
            if (!k.matches("[A-Za-z0-9_-]{11}")) continue;
            String type = v.optString("type", "");
            String lg = v.optString("iso_639_1", "");
            double sc = 0;
            if ("Trailer".equals(type)) sc += 20;
            else if ("Teaser".equals(type)) sc += 6;
            else continue;
            if (v.optBoolean("official", false)) sc += 3;
            if ("en".equals(lg)) sc += 10;
            else if (lg.equals(orig)) sc += 9;
            if ("es".equals(lg) && !"es".equals(orig)) sc -= 30; // sin tráilers en castellano si la película no es en español
            sc -= i * 0.01;
            if (sc > bs) {
                bs = sc;
                best = k;
            }
        }
        return bs > 0 ? best : "";
    }

    /** Texto comparable: sin tildes, mayúsculas ni signos. */
    private static String nrm(String s) {
        if (s == null) return "";
        String n = java.text.Normalizer.normalize(s.toLowerCase(), java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.replaceAll("[^a-z0-9 ]+", " ").replaceAll("\\s+", " ").trim();
    }

    /** Quita lo que TMDB no conoce: (Extended), [HD], "Latino"… */
    private static String limpiar(String t) {
        String s = t.replaceAll("\\([^)]*\\)|\\[[^\\]]*\\]", " ")
                .replaceAll("(?i)\\b(extended|latino|castellano|subtitulad[oa]|full hd|hd|1080p|720p|remastered)\\b", " ")
                .replaceAll("\\s+", " ").replaceAll("^[-: ]+|[-: ]+$", "").trim();
        return s.isEmpty() ? t.trim() : s;
    }

    /** Elige el resultado que de verdad se parece (título y año), no solo el primero. 0 si ninguno. */
    private static int mejor(JSONArray rs, String q, int anio) {
        int best = 0;
        double bs = 0;
        for (int i = 0; rs != null && i < rs.length(); i++) {
            JSONObject r = rs.optJSONObject(i);
            if (r == null) continue;
            String t1 = nrm(r.optString("title", r.optString("name", "")));
            String t2 = nrm(r.optString("original_title", r.optString("original_name", "")));
            double sc = 0;
            if (t1.equals(q) || t2.equals(q)) sc += 10;
            else if (q.length() >= 4 && (t1.contains(q) || t2.contains(q) || (t1.length() >= 4 && q.contains(t1)) || (t2.length() >= 4 && q.contains(t2)))) sc += 5;
            String d = r.optString("release_date", r.optString("first_air_date", ""));
            if (anio > 0 && d.length() >= 4 && d.substring(0, 4).matches("\\d{4}")) {
                int dif = Math.abs(Integer.parseInt(d.substring(0, 4)) - anio);
                sc += dif == 0 ? 3 : dif == 1 ? 2 : 0;
            }
            sc -= i * 0.1;
            if (sc > bs) {
                bs = sc;
                best = r.optInt("id", 0);
            }
        }
        return bs >= 5 ? best : 0;
    }

    /** Busca en el idioma configurado y, si no aparece (títulos que TMDB solo tiene en otro idioma, p. ej. tailandés), en inglés. */
    private static int buscarId(String tipo, boolean tv, String titulo, String y, String base, String q) throws Exception {
        int id = buscarId1(tipo, tv, titulo, y, base, q);
        if (id == 0 && !q.contains("language=en-US")) id = buscarId1(tipo, tv, titulo, y, base, q.replaceAll("language=[^&]*", "language=en-US"));
        return id;
    }

    private static int buscarId1(String tipo, boolean tv, String titulo, String y, String base, String q) throws Exception {
        String limpio = limpiar(titulo);
        String qn = nrm(limpio);
        int anio = y.isEmpty() ? 0 : Integer.parseInt(y);
        List<Object[]> intentos = new ArrayList<Object[]>();
        intentos.add(new Object[]{limpio, Boolean.TRUE});
        intentos.add(new Object[]{limpio, Boolean.FALSE});
        if (!nrm(titulo).equals(qn)) intentos.add(new Object[]{titulo, Boolean.FALSE});
        String corto = limpio.contains(":") ? limpio.substring(0, limpio.indexOf(':')).trim() : limpio;
        if (corto.length() >= 3 && !corto.equals(limpio)) {
            intentos.add(new Object[]{corto, Boolean.TRUE});
            intentos.add(new Object[]{corto, Boolean.FALSE});
        }
        for (Object[] it : intentos) {
            boolean conAnio = (Boolean) it[1];
            if (conAnio && anio == 0) continue;
            String u = base + "/search/" + tipo + "?" + q + "&include_adult=false&query=" + java.net.URLEncoder.encode((String) it[0], "UTF-8")
                    + (conAnio ? (tv ? "&first_air_date_year=" : "&year=") + y : "");
            int id = mejor(new JSONObject(http("GET", u, null, 9000)).optJSONArray("results"), qn, anio);
            if (id != 0) return id;
        }
        return 0;
    }

    private static JSONObject person(JSONObject c, String role) throws Exception {
        JSONObject p = new JSONObject();
        p.put("n", c.optString("name", ""));
        p.put("f", c.isNull("profile_path") ? "" : c.optString("profile_path", ""));
        p.put("r", role);
        return p;
    }

    /* ---------------- accesores del catálogo ---------------- */

    static String str(JSONObject o, String k) {
        if (o == null || o.isNull(k)) return "";
        String v = o.optString(k, "");
        return v == null ? "" : v.trim();
    }

    static String id(JSONObject o) { return str(o, "id"); }
    static String titulo(JSONObject o) { return str(o, "titulo"); }
    static String poster(JSONObject o) { return str(o, "poster"); }
    static String fondo(JSONObject o) { return str(o, "fondo"); }
    static String sinopsis(JSONObject o) { return str(o, "sinopsis"); }
    static boolean isSerie(JSONObject o) { return "serie".equals(str(o, "tipo")); }

    static boolean visible(JSONObject o) {
        long t = o.optLong("publicarEn", 0);
        return (t <= 0 || t <= System.currentTimeMillis()) && apto(o);
    }

    /** 2.90: perfil infantil. true = el perfil activo es infantil (lo fija Perfiles al entrar y PelipeApp al arrancar). */
    static boolean modoNinos = false;

    /**
     * 2.90: ¿se puede ver en el perfil infantil? Si el título trae clasificación («clasificacion»: G, PG, TV-Y, TV-Y7, TV-G, TV-PG) manda esa;
     * si no, se exige un género infantil (Animación, Familia, Infantil, Kids) y que no tenga géneros para adultos.
     * El panel puede forzarlo con el campo «ninos» (true/false).
     */
    static boolean apto(JSONObject o) {
        if (!modoNinos) return true;
        if (o.has("ninos")) return o.optBoolean("ninos", false);
        String cl = str(o, "clasificacion").trim().toUpperCase(java.util.Locale.ROOT);
        if (!cl.isEmpty()) return cl.equals("G") || cl.equals("PG") || cl.equals("TV-Y") || cl.equals("TV-Y7") || cl.equals("TV-G") || cl.equals("TV-PG");
        boolean inf = false;
        for (String g : genres(o)) {
            String x = g.toLowerCase(java.util.Locale.ROOT);
            if (x.contains("terror") || x.contains("crimen") || x.contains("suspens") || x.contains("thriller") || x.contains("bélic") || x.contains("belic") || x.contains("guerra") || x.contains("erót") || x.contains("erot")) return false;
            if (x.contains("animaci") || x.contains("familia") || x.contains("infantil") || x.contains("kids")) inf = true;
        }
        return inf;
    }

    /** serie: null = todo, true = solo series, false = solo películas. */
    static List<JSONObject> list(Boolean serie) {
        List<JSONObject> r = new ArrayList<JSONObject>();
        for (JSONObject o : all) {
            if (!visible(o)) continue;
            if (serie != null && isSerie(o) != serie.booleanValue()) continue;
            if (isSerie(o) && seasons(o).isEmpty()) continue;
            r.add(o);
        }
        return r;
    }

    /** 3.21: título fijado en el primer lugar del banner desde el panel (campo `fijado`); null si no hay. */
    static JSONObject fijado(List<JSONObject> l) {
        JSONObject r = null;
        for (JSONObject o : l) if (o.optLong("fijado", 0) > (r == null ? 0 : r.optLong("fijado", 0))) r = o;
        return r;
    }

    static JSONObject byId(String id) {
        for (JSONObject o : all) if (id.equals(id(o))) return o;
        if (esPlus(id)) return plus(byId(baseId(id)), plusDeId(id));
        return null;
    }

    /**
     * Videos plus: «Escenas eliminadas» (campo `escenas`) y, desde la 3.25, «Escenas extras» (campo `extras`). Cada uno se maneja como un título aparte
     * (id de la película + sufijo): así guarda su propio avance en «Continuar viendo» sin tocar el de la película.
     */
    static final String[][] PLUS = {{"escenas", "__esc", "Escenas eliminadas"}, {"extras", "__ext", "Escenas extras"}};

    private static String[] plusDeId(String id) {
        if (id != null) for (String[] x : PLUS) if (id.length() > x[1].length() && id.endsWith(x[1])) return x;
        return null;
    }

    static boolean esPlus(String id) {
        return plusDeId(id) != null;
    }

    /** El id de la película a la que pertenece. */
    static String baseId(String id) {
        String[] x = plusDeId(id);
        return x == null ? id : id.substring(0, id.length() - x[1].length());
    }

    static JSONObject plus(JSONObject o, String[] q) {
        if (o == null || q == null || isSerie(o) || !str(o, q[0]).startsWith("http")) return null;
        try {
            JSONObject r = new JSONObject();
            java.util.Iterator<String> k = o.keys();
            while (k.hasNext()) {
                String x = k.next();
                r.put(x, o.opt(x));
            }
            String[] no = {"servidores", "intro", "finalDesde", "saga", "escenas", "extras", "duracion", "trailer", "temas", "fijado", "versiones", "subtitulos"};
            for (String x : no) r.remove(x);
            r.put("id", id(o) + q[1]);
            r.put("titulo", titulo(o) + " · " + q[2]);
            r.put("url", str(o, q[0]));
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    static double rating(JSONObject o) {
        double d = o.optDouble("calificacion", 0);
        return Double.isNaN(d) ? 0 : d;
    }

    static List<String> genres(JSONObject o) {
        List<String> r = new ArrayList<String>();
        String g = str(o, "generos");
        if (g.isEmpty()) return r;
        for (String x : g.split(",")) {
            x = x.trim();
            if (!x.isEmpty()) r.add(x);
        }
        return r;
    }

    static String norm(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    static String meta(JSONObject o) {
        StringBuilder sb = new StringBuilder();
        String a = str(o, "anio");
        if (!a.isEmpty()) sb.append(a);
        if (isSerie(o)) {
            int n = seasons(o).size();
            if (n > 0) sb.append(sb.length() > 0 ? "  ·  " : "").append(n).append(n == 1 ? " temporada" : " temporadas");
        } else {
            String d = str(o, "duracion");
            if (!d.isEmpty()) sb.append(sb.length() > 0 ? "  ·  " : "").append(d).append(" min");
        }
        double r = rating(o);
        if (r > 0) sb.append(sb.length() > 0 ? "  ·  " : "").append("★ ").append(String.format(Locale.US, "%.1f", r));
        sb.append(sb.length() > 0 ? "  ·  " : "").append("HD");
        return sb.toString();
    }

    /* ---------------- servidores, temporadas y episodios ---------------- */

    static final class Srv {
        String lang = "", name = "", url = "";
        boolean direct;

        String label(int idx) {
            String f = flag(lang);
            if (!name.isEmpty()) return f + name;
            if (!lang.isEmpty()) return f + langLabel(lang);
            return "Servidor " + (idx + 1);
        }
    }

    static final java.util.List<String> LANGS = java.util.Arrays.asList("lat", "es", "en", "ensub", "fr", "it", "de", "pl", "pt", "ja", "zh", "th", "ko");

    static String langLabel(String l) {
        if ("lat".equals(l)) return "Latino";
        if ("es".equals(l)) return "Castellano";
        if ("fr".equals(l)) return "Francés · Sub. español";
        if ("it".equals(l)) return "Italiano · Sub. español";
        if ("de".equals(l)) return "Alemán · Sub. español";
        if ("pl".equals(l)) return "Polaco · Sub. español";
        if ("pt".equals(l)) return "Portugués · Sub. español";
        if ("ja".equals(l)) return "Japonés · Sub. español";
        if ("zh".equals(l)) return "Chino · Sub. español";
        if ("th".equals(l)) return "Tailandés · Sub. español";
        if ("ko".equals(l)) return "Coreano · Sub. español";
        if ("en".equals(l)) return "English";
        if ("ensub".equals(l)) return "English · Sub. español";
        return "Original";
    }

    /** Bandera del idioma (emoji) para los botones de servidor e idioma. */
    static String flag(String l) {
        if ("lat".equals(l)) return "\uD83C\uDDF2\uD83C\uDDFD ";
        if ("es".equals(l)) return "\uD83C\uDDEA\uD83C\uDDF8 ";
        if ("fr".equals(l)) return "\uD83C\uDDEB\uD83C\uDDF7 ";
        if ("it".equals(l)) return "\uD83C\uDDEE\uD83C\uDDF9 ";
        if ("de".equals(l)) return "\uD83C\uDDE9\uD83C\uDDEA ";
        if ("pl".equals(l)) return "\uD83C\uDDF5\uD83C\uDDF1 ";
        if ("pt".equals(l)) return "\uD83C\uDDF5\uD83C\uDDF9 ";
        if ("ja".equals(l)) return "\uD83C\uDDEF\uD83C\uDDF5 ";
        if ("zh".equals(l)) return "\uD83C\uDDE8\uD83C\uDDF3 ";
        if ("th".equals(l)) return "\uD83C\uDDF9\uD83C\uDDED ";
        if ("ko".equals(l)) return "\uD83C\uDDF0\uD83C\uDDF7 ";
        if ("en".equals(l) || "ensub".equals(l)) return "\uD83C\uDDFA\uD83C\uDDF8 ";
        return "";
    }

    /** Emoji de cada género, como en la web. */
    static String genreEmoji(String g) {
        String n = norm(g);
        if (n.contains("accion")) return "💥";
        if (n.contains("aventura")) return "🧭";
        if (n.contains("animacion")) return "🎨";
        if (n.contains("comedia")) return "😂";
        if (n.contains("crimen")) return "🕵️";
        if (n.contains("documental")) return "🎞️";
        if (n.contains("drama")) return "🎭";
        if (n.contains("familia")) return "👨‍👩‍👧";
        if (n.contains("fantasia")) return "🧙";
        if (n.contains("historia")) return "📜";
        if (n.contains("terror") || n.contains("horror")) return "😱";
        if (n.contains("musica") || n.contains("musical")) return "🎵";
        if (n.contains("misterio")) return "🔍";
        if (n.contains("romance")) return "💕";
        if (n.contains("ciencia") || n.contains("ficcion")) return "🚀";
        if (n.contains("suspense") || n.contains("thriller")) return "😰";
        if (n.contains("belica") || n.contains("guerra")) return "⚔️";
        if (n.contains("western") || n.contains("oeste")) return "🤠";
        return "🎬";
    }

    /** Id de YouTube del tráiler, o "" si no es de YouTube. */
    static String youtubeId(String u) {
        if (u == null) return "";
        java.util.regex.Matcher m = Pattern.compile("(?:youtube\\.com/(?:watch\\?(?:.*&)?v=|embed/|shorts/)|youtu\\.be/)([A-Za-z0-9_-]{11})").matcher(u);
        return m.find() ? m.group(1) : "";
    }

    static boolean isDirect(String url) {
        String u = url.toLowerCase(Locale.ROOT);
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int h = u.indexOf('#');
        if (h >= 0) u = u.substring(0, h);
        return u.endsWith(".mp4") || u.endsWith(".m4v") || u.endsWith(".webm") || u.endsWith(".mkv")
                || u.endsWith(".mov") || u.endsWith(".m3u8") || u.startsWith("https://media.pelipe.online/");
    }

    static List<Srv> servers(JSONObject h) {
        List<Srv> r = new ArrayList<Srv>();
        JSONArray a = h.optJSONArray("servidores");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (x == null) continue;
                String u = str(x, "u");
                if (!u.startsWith("http")) continue;
                Srv s = new Srv();
                String lg = str(x, "i");
                s.lang = LANGS.contains(lg) ? lg : "";
                s.name = str(x, "n");
                s.url = u;
                s.direct = isDirect(u);
                r.add(s);
            }
        }
        if (r.isEmpty()) {
            String u = str(h, "url");
            if (u.startsWith("http")) {
                Srv s = new Srv();
                s.url = u;
                s.direct = isDirect(u);
                r.add(s);
            }
        }
        return r;
    }

    /** Elige el servidor: idioma preferido en video propio, luego cualquier video propio, luego el idioma, luego el primero. */
    static Srv pick(List<Srv> l, String lang) {
        for (Srv s : l) if (s.direct && s.lang.equals(lang)) return s;
        for (Srv s : l) if (s.direct) return s;
        for (Srv s : l) if (s.lang.equals(lang)) return s;
        return l.isEmpty() ? null : l.get(0);
    }

    static final class Ep {
        int n;
        String titulo = "", sinopsis = "", img = "";
        String estreno = ""; // 3.05: AAAA-MM-DD, solo en los anunciados
        int t; // temporada (solo en proximo())
        List<Srv> srv = new ArrayList<Srv>();
    }

    static final class Season {
        int n;
        List<Ep> eps = new ArrayList<Ep>();
        List<Ep> espera = new ArrayList<Ep>(); // 3.03: anunciados en el panel, todavía sin video
    }

    // ---- 3.05: fila de temporada, con las mismas fechas de la web ----
    static String[] temporada() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        int x = (c.get(java.util.Calendar.MONTH) + 1) * 100 + c.get(java.util.Calendar.DAY_OF_MONTH);
        if (x >= 1120) return new String[]{"navidad", "Especial de Navidad"};
        if (x >= 1001 && x <= 1102) return new String[]{"halloween", "Especial de Halloween"};
        if (x >= 901 && x <= 930) return new String[]{"amor", "Amor y amistad"};
        if (x >= 207 && x <= 214) return new String[]{"amor", "San Valentín"};
        return null;
    }

    /** 3.05: las demás películas de la misma saga, en orden de estreno (el campo "saga" lo pone build.mjs). */
    static List<JSONObject> saga(JSONObject it) {
        List<JSONObject> r = new ArrayList<JSONObject>();
        JSONObject s = it.optJSONObject("saga");
        if (s == null) return r;
        for (JSONObject o : list(null)) {
            JSONObject x = o.optJSONObject("saga");
            if (x != null && x.optLong("id", -1) == s.optLong("id", -2) && !id(o).equals(id(it))) r.add(o);
        }
        Collections.sort(r, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                return a.optJSONObject("saga").optInt("o", 0) - b.optJSONObject("saga").optInt("o", 0);
            }
        });
        return r;
    }

    /** 3.05: base de «Porque viste…»: lo último que vio de verdad (10 min o un cuarto, o ya lo terminó). */
    static JSONObject ultimoVisto(Context c) {
        JSONObject all = progAll(c), best = null;
        long bt = 0;
        java.util.Iterator<String> k = all.keys();
        while (k.hasNext()) {
            String id = k.next();
            JSONObject p = all.optJSONObject(id), o = byId(id);
            if (p == null || o == null || !visible(o) || esPlus(id)) continue;
            long t = p.optLong("t", 0), d = p.optLong("d", 0);
            boolean vio = t >= 600 || (d > 0 && t > d / 4) || (t == 0 && d == 0 && p.optInt("s", 0) > 0);
            if (vio && p.optLong("ts", 0) > bt) {
                bt = p.optLong("ts", 0);
                best = o;
            }
        }
        JSONObject u = byId(Logros.ultimaId(c));
        return u != null && visible(u) && Logros.ultimaT(c) > bt ? u : best;
    }

    /** 3.05: los títulos que más se parecen a p (géneros en común; pesa más un género raro que «Acción»), sin lo ya visto. */
    static List<JSONObject> parecidos(Context c, JSONObject p, List<JSONObject> todo, int max) {
        java.util.HashMap<String, Integer> cu = new java.util.HashMap<String, Integer>();
        for (JSONObject o : todo) for (String g : new java.util.HashSet<String>(genres(o))) cu.put(norm(g), (cu.containsKey(norm(g)) ? cu.get(norm(g)) : 0) + 1);
        List<String> mios = new ArrayList<String>();
        for (String g : genres(p)) mios.add(norm(g));
        JSONObject prog = progAll(c), sp = p.optJSONObject("saga");
        java.util.Set<String> vistos = Logros.terminados(c);
        final java.util.IdentityHashMap<JSONObject, Double> pts = new java.util.IdentityHashMap<JSONObject, Double>();
        List<JSONObject> r = new ArrayList<JSONObject>();
        for (JSONObject o : todo) {
            String oid = id(o);
            if (oid.equals(id(p)) || prog.has(oid) || vistos.contains(oid)) continue;
            double s = 0;
            for (String g : genres(o)) {
                int i = mios.indexOf(norm(g));
                if (i >= 0) s += Math.log(1 + todo.size() / (double) Math.max(1, cu.get(norm(g)))) * (i == 0 ? 1.6 : 1);
            }
            JSONObject so = o.optJSONObject("saga");
            if (sp != null && so != null && so.optLong("id", -1) == sp.optLong("id", -2)) s += 6;
            if (s <= 0) continue;
            pts.put(o, s + (isSerie(o) == isSerie(p) ? 0.6 : 0) + rating(o) / 12);
            r.add(o);
        }
        Collections.sort(r, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                return Double.compare(pts.get(b), pts.get(a));
            }
        });
        return r.size() > max ? new ArrayList<JSONObject>(r.subList(0, max)) : r;
    }

    static JSONObject tema(JSONObject o, String k) {
        JSONObject t = o.optJSONObject("temas");
        return t == null ? null : t.optJSONObject(k);
    }

    // ---- 3.05: series en emisión (episodios anunciados en el panel, con o sin fecha de estreno) ----
    private static final String[] MESES = {"enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre"};

    static String fechaOk(String f) {
        if (f == null || !f.matches("\\d{4}-\\d{2}-\\d{2}")) return "";
        int m = Integer.parseInt(f.substring(5, 7));
        return m >= 1 && m <= 12 ? f : "";
    }

    static String isoDia(int mas) {
        java.util.Calendar c = java.util.Calendar.getInstance();
        c.add(java.util.Calendar.DAY_OF_YEAR, mas);
        return String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH));
    }

    /** «8 ene» si falta por estrenarse; "" si no hay fecha o ya pasó. */
    static String estrenoCorto(String f) {
        if (f.isEmpty() || f.compareTo(isoDia(0)) < 0) return "";
        return Integer.parseInt(f.substring(8)) + " " + MESES[Integer.parseInt(f.substring(5, 7)) - 1].substring(0, 3);
    }

    static String estrenoTxt(String f) {
        if (f.isEmpty()) return "";
        String hoy = isoDia(0);
        if (f.compareTo(hoy) < 0) return "Muy pronto";
        if (f.equals(hoy)) return "Se estrena hoy";
        if (f.equals(isoDia(1))) return "Se estrena mañana";
        return "Se estrena el " + Integer.parseInt(f.substring(8)) + " de " + MESES[Integer.parseInt(f.substring(5, 7)) - 1]
                + (f.substring(0, 4).equals(hoy.substring(0, 4)) ? "" : " de " + f.substring(0, 4));
    }

    /** Serie al aire: le quedan episodios con fecha de hoy en adelante. */
    static boolean enEmision(JSONObject serie) {
        JSONArray ts = serie == null || !isSerie(serie) ? null : serie.optJSONArray("temporadas");
        if (ts == null) return false;
        String hoy = isoDia(0);
        for (int i = ts.length() - 1; i >= 0; i--) {
            JSONObject t = ts.optJSONObject(i);
            JSONArray es = t == null ? null : t.optJSONArray("episodios");
            if (es == null) continue;
            for (int j = es.length() - 1; j >= 0; j--) {
                JSONObject e = es.optJSONObject(j);
                if (e == null || !e.optBoolean("espera", false)) continue;
                String f = fechaOk(str(e, "estreno"));
                if (!f.isEmpty() && f.compareTo(hoy) >= 0 && servers(e).isEmpty()) return true;
            }
        }
        return false;
    }

    /** El próximo episodio anunciado de una serie, o null. Uno con fecha vencida hace más de 30 días ya no cuenta. */
    static Ep proximo(JSONObject serie) {
        JSONArray ts = serie == null ? null : serie.optJSONArray("temporadas");
        if (ts == null) return null;
        String lim = isoDia(-30);
        Ep best = null;
        for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.optJSONObject(i);
            JSONArray es = t == null ? null : t.optJSONArray("episodios");
            if (es == null) continue;
            for (int j = 0; j < es.length(); j++) {
                JSONObject e = es.optJSONObject(j);
                if (e == null || !e.optBoolean("espera", false) || !servers(e).isEmpty()) continue;
                Ep x = new Ep();
                x.t = t.optInt("n", i + 1);
                x.n = e.optInt("n", j + 1);
                x.titulo = str(e, "titulo");
                x.estreno = fechaOk(str(e, "estreno"));
                if (!x.estreno.isEmpty() && x.estreno.compareTo(lim) < 0) continue;
                if (best == null || x.t < best.t || (x.t == best.t && x.n < best.n)) best = x;
            }
        }
        return best;
    }

    private static final java.util.Map<JSONObject, List<Season>> SEASONS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<JSONObject, List<Season>>());

    /** Temporadas de una serie (se calculan una sola vez por título: en series largas es costoso). */
    static List<Season> seasons(JSONObject serie) {
        List<Season> c = SEASONS.get(serie);
        if (c == null) {
            c = seasonsParse(serie);
            SEASONS.put(serie, c);
        }
        return c;
    }

    private static List<Season> seasonsParse(JSONObject serie) {
        List<Season> r = new ArrayList<Season>();
        JSONArray ts = serie.optJSONArray("temporadas");
        if (ts == null) return r;
        for (int i = 0; i < ts.length(); i++) {
            JSONObject t = ts.optJSONObject(i);
            if (t == null) continue;
            Season s = new Season();
            s.n = t.optInt("n", i + 1);
            JSONArray es = t.optJSONArray("episodios");
            if (es != null) {
                for (int j = 0; j < es.length(); j++) {
                    JSONObject e = es.optJSONObject(j);
                    if (e == null) continue;
                    Ep ep = new Ep();
                    ep.n = e.optInt("n", j + 1);
                    ep.titulo = str(e, "titulo");
                    ep.sinopsis = str(e, "sinopsis");
                    ep.img = str(e, "img").isEmpty() ? str(e, "miniatura") : str(e, "img");
                    ep.srv = servers(e);
                    if (!ep.srv.isEmpty()) s.eps.add(ep);
                    else if (e.optBoolean("espera", false)) {
                        ep.estreno = fechaOk(str(e, "estreno"));
                        s.espera.add(ep);
                    }
                }
            }
            if (s.eps.isEmpty()) continue;
            Collections.sort(s.eps, new Comparator<Ep>() {
                @Override
                public int compare(Ep a, Ep b) {
                    return a.n - b.n;
                }
            });
            r.add(s);
        }
        Collections.sort(r, new Comparator<Season>() {
            @Override
            public int compare(Season a, Season b) {
                return a.n - b.n;
            }
        });
        return r;
    }

    /**
     * Marcas de intro y créditos que se ponen en el panel de la web: [intro inicio, intro fin, créditos desde], en segundos (-1 = no hay).
     * El episodio manda sobre la temporada, y la temporada sobre la serie.
     */
    static double[] marks(JSONObject it, int s, int e) {
        double[] m = {-1, -1, -1};
        if (it == null) return m;
        JSONObject ep = null, se = null;
        JSONArray ts = it.optJSONArray("temporadas");
        if (ts != null) {
            for (int i = 0; i < ts.length(); i++) {
                JSONObject t = ts.optJSONObject(i);
                if (t == null || t.optInt("n", i + 1) != s) continue;
                se = t;
                JSONArray es = t.optJSONArray("episodios");
                if (es != null) {
                    for (int j = 0; j < es.length(); j++) {
                        JSONObject x = es.optJSONObject(j);
                        if (x != null && x.optInt("n", j + 1) == e) {
                            ep = x;
                            break;
                        }
                    }
                }
                break;
            }
        }
        JSONObject[] orden = {ep, se, it};
        for (JSONObject o : orden) {
            if (o == null) continue;
            if (m[0] < 0) {
                JSONArray a = o.optJSONArray("intro");
                if (a != null && a.length() == 2) {
                    double x = a.optDouble(0, -1), y = a.optDouble(1, -1);
                    if (x >= 0 && y > x) {
                        m[0] = x;
                        m[1] = y;
                    }
                }
            }
            if (m[2] < 0) {
                double f = o.optDouble("finalDesde", -1);
                if (f > 0) m[2] = f;
            }
        }
        return m;
    }

    /* ---------------- preferencias locales: idioma, lista, progreso ---------------- */

    static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("pelipe", Context.MODE_PRIVATE);
    }

    /** Preferencias del perfil activo (lista, progreso, logros). El perfil principal usa el mismo archivo de siempre. */
    static SharedPreferences up(Context c) {
        int pf = Perfiles.activo(c);
        return pf == 0 ? sp(c) : c.getApplicationContext().getSharedPreferences("pelipe_p" + pf, Context.MODE_PRIVATE);
    }

    static String lang(Context c) { return sp(c).getString("lang", "lat"); }
    static void setLang(Context c, String l) { sp(c).edit().putString("lang", l).apply(); }

    static List<String> lista(Context c) {
        List<String> r = new ArrayList<String>();
        try {
            JSONArray a = new JSONArray(up(c).getString("lista", "[]"));
            for (int i = 0; i < a.length(); i++) r.add(a.getString(i));
        } catch (Exception ignored) {
        }
        return r;
    }

    private static String lstRaw = null;
    private static java.util.HashSet<String> lstSet = new java.util.HashSet<String>();

    static synchronized boolean inLista(Context c, String id) {
        String raw = up(c).getString("lista", "[]");
        if (!raw.equals(lstRaw)) {
            lstSet = new java.util.HashSet<String>(lista(c));
            lstRaw = raw;
        }
        return lstSet.contains(id);
    }

    static boolean toggleLista(Context c, String id) {
        List<String> l = lista(c);
        boolean now;
        if (l.contains(id)) {
            l.remove(id);
            now = false;
        } else {
            l.add(0, id);
            now = true;
        }
        up(c).edit().putString("lista", new JSONArray(l).toString()).apply();
        Sync.touch(c, 4000);
        return now;
    }

    static JSONObject progAll(Context c) {
        try {
            return new JSONObject(up(c).getString("prog", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** Progreso de un título: {t: segundos vistos, d: duración, s: temporada, e: episodio, ts: fecha} o null. */
    private static String progRaw = null;
    private static JSONObject progObj = null;

    /** Progreso de un título (solo lectura). Se reutiliza lo ya leído mientras no cambie el guardado. */
    static synchronized JSONObject prog(Context c, String id) {
        String raw = up(c).getString("prog", "{}");
        if (progObj == null || !raw.equals(progRaw)) {
            try {
                progObj = new JSONObject(raw);
            } catch (Exception e) {
                progObj = new JSONObject();
            }
            progRaw = raw;
        }
        return progObj.optJSONObject(id);
    }

    static void putProg(Context c, String id, long t, long d, int s, int e) {
        try {
            JSONObject all = progAll(c);
            JSONObject o = new JSONObject();
            o.put("t", t);
            o.put("d", d);
            o.put("s", s);
            o.put("e", e);
            o.put("ts", System.currentTimeMillis());
            try { // 3.00: el idioma/audio elegido viaja con el progreso (así «Continuar viendo» lo respeta también en otro dispositivo)
                android.content.SharedPreferences pr = up(c);
                String lg = pr.getString("lg_" + id, ""), au = pr.getString("aud_" + id, ""), an = pr.getString("audn_" + id, "");
                int ai = pr.getInt("audi_" + id, -1);
                if (!lg.isEmpty()) o.put("lg", lg);
                if (!au.isEmpty()) o.put("au", au);
                if (!an.isEmpty()) o.put("an", an);
                if (ai >= 0) o.put("ai", ai);
            } catch (Exception ignored) {
            }
            all.put(id, o);
            if (all.length() > 30) {
                String oldest = null;
                long ot = Long.MAX_VALUE;
                java.util.Iterator<String> it = all.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    long ts = all.optJSONObject(k) == null ? 0 : all.optJSONObject(k).optLong("ts", 0);
                    if (ts < ot) {
                        ot = ts;
                        oldest = k;
                    }
                }
                if (oldest != null) all.remove(oldest);
            }
            up(c).edit().putString("prog", all.toString()).apply();
            tomb(c, id, 0);
            Sync.touch(c, 10000);
            WatchNext.update(c, id, t, d, s, e); // "Seguir mirando" de Google TV
        } catch (Exception ignored) {
        }
    }

    /** Progreso por episodio (para mostrar "Retomar en 12:30" en cada botón de episodio): {id: {ts, eps: {"1x5": [t, d]}}}. */
    static void putEpProg(Context c, String id, int s, int e, long t, long d) {
        if (id == null || s <= 0 || d <= 0) return;
        try {
            JSONObject all = new JSONObject(up(c).getString("eprog", "{}"));
            JSONObject o = all.optJSONObject(id);
            if (o == null) o = new JSONObject();
            JSONObject eps = o.optJSONObject("eps");
            if (eps == null) eps = new JSONObject();
            eps.put(s + "x" + e, new JSONArray().put(t).put(d));
            o.put("eps", eps);
            o.put("ts", System.currentTimeMillis());
            try { // 3.00: el idioma/audio elegido viaja con el progreso (así «Continuar viendo» lo respeta también en otro dispositivo)
                android.content.SharedPreferences pr = up(c);
                String lg = pr.getString("lg_" + id, ""), au = pr.getString("aud_" + id, ""), an = pr.getString("audn_" + id, "");
                int ai = pr.getInt("audi_" + id, -1);
                if (!lg.isEmpty()) o.put("lg", lg);
                if (!au.isEmpty()) o.put("au", au);
                if (!an.isEmpty()) o.put("an", an);
                if (ai >= 0) o.put("ai", ai);
            } catch (Exception ignored) {
            }
            all.put(id, o);
            if (all.length() > 40) {
                String oldest = null;
                long ot = Long.MAX_VALUE;
                java.util.Iterator<String> it = all.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    JSONObject x = all.optJSONObject(k);
                    long ts = x == null ? 0 : x.optLong("ts", 0);
                    if (!k.equals(id) && ts < ot) {
                        ot = ts;
                        oldest = k;
                    }
                }
                if (oldest != null) all.remove(oldest);
            }
            up(c).edit().putString("eprog", all.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    /** {segundos vistos, duración} de un episodio, o null si no se ha empezado. */
    static long[] epProg(Context c, String id, int s, int e) {
        try {
            JSONObject all = new JSONObject(up(c).getString("eprog", "{}"));
            JSONObject o = all.optJSONObject(id);
            JSONObject eps = o == null ? null : o.optJSONObject("eps");
            JSONArray a = eps == null ? null : eps.optJSONArray(s + "x" + e);
            if (a == null || a.length() < 2) return null;
            return new long[]{a.optLong(0), a.optLong(1)};
        } catch (Exception ex) {
            return null;
        }
    }

    /** ¿Ya vio el final? Película en créditos/final, o último episodio de la última temporada en créditos/final. */
    static boolean terminado(JSONObject o, JSONObject p) {
        if (o == null || p == null) return false;
        long d = p.optLong("d", 0), t = p.optLong("t", 0);
        if (d <= 0 || t <= 0) return false;
        int s = p.optInt("s", 0), e = p.optInt("e", 0);
        double[] mk = marks(o, s, e);
        boolean fin = t > d * 0.94 || (mk[2] > 30 && mk[2] < d - 3 && t >= mk[2]);
        if (!fin) return false;
        if (!isSerie(o)) return true;
        int ls = 0, le = 0;
        for (Season se : seasons(o)) {
            if (se.eps.isEmpty()) continue;
            int m = 0;
            for (Ep x : se.eps) m = Math.max(m, x.n);
            if (se.n > ls) {
                ls = se.n;
                le = m;
            }
        }
        return ls > 0 && s == ls && e >= le;
    }

    /** 2.90: ¿el episodio que se estaba viendo ya llegó al final o a los créditos? (sirve para ofrecer el siguiente). */
    static boolean finEpisodio(JSONObject o, JSONObject p) {
        if (o == null || p == null) return false;
        long d = p.optLong("d", 0), t = p.optLong("t", 0);
        if (d <= 0 || t <= 0) return false;
        double[] mk = marks(o, p.optInt("s", 0), p.optInt("e", 0));
        return t > d * 0.94 || (mk[2] > 30 && mk[2] < d - 3 && t >= mk[2]);
    }

    static int epCount(JSONObject o) {
        int n = 0;
        for (Season s : seasons(o)) n += s.eps.size();
        return n;
    }

    /** 2.90: temporada y episodio que siguen a (s, e), o null si es el último. */
    static int[] siguienteEp(JSONObject o, int s, int e) {
        List<Season> ss = seasons(o);
        for (int i = 0; i < ss.size(); i++) {
            Season se = ss.get(i);
            if (se.n != s) continue;
            for (Ep x : se.eps) if (x.n > e) return new int[]{se.n, x.n};
            if (i + 1 < ss.size() && !ss.get(i + 1).eps.isEmpty()) return new int[]{ss.get(i + 1).n, ss.get(i + 1).eps.get(0).n};
            return null;
        }
        return null;
    }

    /** 2.90: deja el «Continuar viendo» apuntando al episodio siguiente (sin tiempo), conservando la fecha para no mover la tarjeta. */
    static JSONObject avanzarProg(Context c, String id, int s, int e) {
        try {
            JSONObject all = progAll(c);
            JSONObject old = all.optJSONObject(id);
            JSONObject o = new JSONObject();
            o.put("t", 0);
            o.put("d", 0);
            o.put("s", s);
            o.put("e", e);
            o.put("ts", old == null ? System.currentTimeMillis() : old.optLong("ts", System.currentTimeMillis()));
            all.put(id, o);
            up(c).edit().putString("prog", all.toString()).apply();
            Sync.touch(c, 10000);
            return o;
        } catch (Exception ex) {
            return null;
        }
    }

    static void dropProg(Context c, String id) {
        JSONObject all = progAll(c);
        all.remove(id);
        up(c).edit().putString("prog", all.toString()).apply();
        tomb(c, id, System.currentTimeMillis());
        Sync.touch(c, 1500);
        WatchNext.remove(c, id);
    }

    /** Marca de "quitado" (para que la nube no lo reviva): ts>0 la pone, ts==0 la borra. Se guardan las 15 más recientes. */
    static void tomb(Context c, String id, long ts) {
        try {
            JSONObject tb = new JSONObject(up(c).getString("prog_del", "{}"));
            if (ts > 0) tb.put(id, ts);
            else if (tb.has(id)) tb.remove(id);
            else return;
            while (tb.length() > 15) {
                String oldest = null;
                long ot = Long.MAX_VALUE;
                java.util.Iterator<String> it = tb.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (tb.optLong(k, 0) < ot) {
                        ot = tb.optLong(k, 0);
                        oldest = k;
                    }
                }
                if (oldest == null) break;
                tb.remove(oldest);
            }
            up(c).edit().putString("prog_del", tb.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    static JSONObject tombs(Context c) {
        try {
            return new JSONObject(up(c).getString("prog_del", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    static String snap(Context c) {
        return up(c).getString("prog", "") + "|" + up(c).getString("lista", "");
    }

    static String clock(long sec) {
        long h = sec / 3600, m = (sec % 3600) / 60, s = sec % 60;
        return h > 0 ? String.format(Locale.US, "%d:%02d:%02d", h, m, s) : String.format(Locale.US, "%d:%02d", m, s);
    }
}

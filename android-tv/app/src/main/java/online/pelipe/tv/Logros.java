package online.pelipe.tv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Logros por visualización (2.57): suma el tiempo realmente reproducido, sube de nivel y desbloquea medallas.
 * Los datos se guardan en este equipo (SharedPreferences "logros"); la sincronización con la nube queda para otra versión.
 */
final class Logros {
    private Logros() {
    }

    /** Niveles: horas necesarias y nombre. */
    private static final int[] LV_H = {0, 1, 3, 6, 12, 25, 50, 100, 175, 250, 400, 600};
    private static final String[] LV_N = {"Espectador", "Curioso", "Aficionado", "Habitual", "Fanático", "Cinéfilo",
            "Maratonista", "Veterano", "Leyenda", "Maestro", "Titán", "Inmortal"};

    /** Medallas: id, emoji, nombre, descripción, tipo, meta. Tipos: h horas · s racha (días) · n noctámbulo (min) · e madrugador (min) · d horas en un día · m películas · p episodios · c series completas. */
    private static final Object[][] DEFS = {
            {"h1", "🎟", "Primera función", "Ve 1 hora en total", "h", 1},
            {"h2", "🥤", "Dos horas", "Ve 2 horas en total", "h", 2},
            {"h3", "🍫", "Tres horas", "Ve 3 horas en total", "h", 3},
            {"h5", "🍩", "Cinco horas", "Ve 5 horas en total", "h", 5},
            {"h8", "🥪", "Una jornada", "Ve 8 horas en total", "h", 8},
            {"h10", "🍿", "Diez horas", "Ve 10 horas en total", "h", 10},
            {"h12", "🌗", "Medio día", "Ve 12 horas en total", "h", 12},
            {"h15", "🍪", "Quince horas", "Ve 15 horas en total", "h", 15},
            {"h20", "🥳", "Veinte horas", "Ve 20 horas en total", "h", 20},
            {"h25", "🎯", "Veinticinco horas", "Ve 25 horas en total", "h", 25},
            {"h35", "🎲", "Treinta y cinco horas", "Ve 35 horas en total", "h", 35},
            {"h40", "🕹", "Semana laboral", "Ve 40 horas en total", "h", 40},
            {"h50", "📺", "Media centena", "Ve 50 horas en total", "h", 50},
            {"h60", "🍹", "Sesenta horas", "Ve 60 horas en total", "h", 60},
            {"h75", "🎠", "Setenta y cinco horas", "Ve 75 horas en total", "h", 75},
            {"h90", "🧩", "Noventa horas", "Ve 90 horas en total", "h", 90},
            {"h100", "🕓", "100 horas", "Ve 100 horas en total", "h", 100},
            {"h125", "🎡", "Ciento veinticinco horas", "Ve 125 horas en total", "h", 125},
            {"h150", "🌈", "Ciento cincuenta horas", "Ve 150 horas en total", "h", 150},
            {"h200", "🏄", "Doscientas horas", "Ve 200 horas en total", "h", 200},
            {"h250", "⭐", "250 horas", "Ve 250 horas en total", "h", 250},
            {"h300", "🔭", "Trescientas horas", "Ve 300 horas en total", "h", 300},
            {"h350", "🧭", "Trescientas cincuenta horas", "Ve 350 horas en total", "h", 350},
            {"h400", "🛰", "Cuatrocientas horas", "Ve 400 horas en total", "h", 400},
            {"h500", "👑", "500 horas", "Ve 500 horas en total", "h", 500},
            {"h600", "🌌", "Seiscientas horas", "Ve 600 horas en total", "h", 600},
            {"h700", "🔱", "Setecientas horas", "Ve 700 horas en total", "h", 700},
            {"h750", "🚀", "750 horas", "Ve 750 horas en total", "h", 750},
            {"h800", "🏔", "Ochocientas horas", "Ve 800 horas en total", "h", 800},
            {"h1000", "💎", "Mil horas", "Ve 1000 horas en total", "h", 1000},
            {"h1200", "🧿", "Mil doscientas horas", "Ve 1200 horas en total", "h", 1200},
            {"h1500", "🦄", "Mil quinientas horas", "Ve 1500 horas en total", "h", 1500},
            {"h1750", "🐉", "Mil setecientas cincuenta horas", "Ve 1750 horas en total", "h", 1750},
            {"h2000", "🌞", "Dos mil horas", "Ve 2000 horas en total", "h", 2000},
            {"h2500", "🏰", "Dos mil quinientas horas", "Ve 2500 horas en total", "h", 2500},
            {"h3000", "⚜", "Tres mil horas", "Ve 3000 horas en total", "h", 3000},
            {"h4000", "🗿", "Cuatro mil horas", "Ve 4000 horas en total", "h", 4000},
            {"h5000", "♾", "Cinco mil horas", "Ve 5000 horas en total", "h", 5000},
            {"s2", "🌱", "Racha de 2", "Ve al menos 10 min durante 2 días seguidos", "s", 2},
            {"s3", "🔥", "Racha de 3", "Ve al menos 10 min durante 3 días seguidos", "s", 3},
            {"s5", "🌿", "Racha de 5", "Ve al menos 10 min durante 5 días seguidos", "s", 5},
            {"s7", "🔥", "Racha de 7", "Ve al menos 10 min durante 7 días seguidos", "s", 7},
            {"s10", "🍀", "Racha de 10", "Ve al menos 10 min durante 10 días seguidos", "s", 10},
            {"s14", "⚡", "Racha de 14", "Ve al menos 10 min durante 14 días seguidos", "s", 14},
            {"s21", "🌸", "Tres semanas seguidas", "Ve al menos 10 min durante 21 días seguidos", "s", 21},
            {"s30", "🌋", "Racha de 30", "Ve al menos 10 min durante 30 días seguidos", "s", 30},
            {"s45", "🌻", "Racha de 45", "Ve al menos 10 min durante 45 días seguidos", "s", 45},
            {"s60", "🌟", "Racha de 60", "Ve al menos 10 min durante 60 días seguidos", "s", 60},
            {"s75", "🌳", "Racha de 75", "Ve al menos 10 min durante 75 días seguidos", "s", 75},
            {"s100", "💯", "Racha de 100", "Ve al menos 10 min durante 100 días seguidos", "s", 100},
            {"s120", "🏹", "Racha de 120", "Ve al menos 10 min durante 120 días seguidos", "s", 120},
            {"s150", "🧗", "Racha de 150", "Ve al menos 10 min durante 150 días seguidos", "s", 150},
            {"s180", "⛰", "Medio año seguido", "Ve al menos 10 min durante 180 días seguidos", "s", 180},
            {"s200", "🎪", "Racha de 200", "Ve al menos 10 min durante 200 días seguidos", "s", 200},
            {"s250", "🛡", "Racha de 250", "Ve al menos 10 min durante 250 días seguidos", "s", 250},
            {"s300", "⚔", "Racha de 300", "Ve al menos 10 min durante 300 días seguidos", "s", 300},
            {"s365", "🌍", "Un año seguido", "Ve al menos 10 min durante 365 días seguidos", "s", 365},
            {"s500", "🏯", "Racha de 500", "Ve al menos 10 min durante 500 días seguidos", "s", 500},
            {"s730", "🗽", "Dos años seguidos", "Ve al menos 10 min durante 730 días seguidos", "s", 730},
            {"n10", "🌙", "Noctámbulo", "Ve 10 min pasada la 1 a. m.", "n", 10},
            {"n30", "🌃", "Trasnochador", "Ve 30 min en total pasada la 1 a. m.", "n", 30},
            {"n60", "🦉", "Búho", "Ve 60 min en total pasada la 1 a. m.", "n", 60},
            {"n120", "🦇", "Murciélago", "Ve 2 horas en total pasada la 1 a. m.", "n", 120},
            {"n240", "🧛", "Vampiro", "Ve 4 horas en total pasada la 1 a. m.", "n", 240},
            {"n600", "🌑", "Medianoche eterna", "Ve 10 horas en total pasada la 1 a. m.", "n", 600},
            {"n1200", "👻", "Fantasma", "Ve 20 horas en total pasada la 1 a. m.", "n", 1200},
            {"e10", "🌅", "Madrugador", "Ve 10 min entre las 5 y las 7 a. m.", "e", 10},
            {"e30", "☕", "Café temprano", "Ve 30 min en total entre las 5 y las 7 a. m.", "e", 30},
            {"e60", "🐓", "Gallo", "Ve 60 min en total entre las 5 y las 7 a. m.", "e", 60},
            {"e120", "🥐", "Desayuno de cine", "Ve 2 horas en total entre las 5 y las 7 a. m.", "e", 120},
            {"e240", "🌄", "Amanecer", "Ve 4 horas en total entre las 5 y las 7 a. m.", "e", 240},
            {"e600", "🐤", "Pájaro madrugador", "Ve 10 horas en total entre las 5 y las 7 a. m.", "e", 600},
            {"e1200", "☀", "Rey del alba", "Ve 20 horas en total entre las 5 y las 7 a. m.", "e", 1200},
            {"d1", "🍔", "Un ratito", "Ve 1 hora en un solo día", "d", 1},
            {"d2", "🍟", "Doble función", "Ve 2 horas en un solo día", "d", 2},
            {"d3", "🍕", "Tarde de sofá", "Ve 3 horas en un solo día", "d", 3},
            {"d4", "🍗", "Tarde larga", "Ve 4 horas en un solo día", "d", 4},
            {"d5", "🧸", "Cinco de corrido", "Ve 5 horas en un solo día", "d", 5},
            {"d6", "🛋", "Maratón", "Ve 6 horas en un solo día", "d", 6},
            {"d8", "🛏", "Jornada completa", "Ve 8 horas en un solo día", "d", 8},
            {"d10", "🛌", "Maratón extremo", "Ve 10 horas en un solo día", "d", 10},
            {"d12", "🧟", "Medio día pegado", "Ve 12 horas en un solo día", "d", 12},
            {"d14", "🥴", "Zombi de pantalla", "Ve 14 horas en un solo día", "d", 14},
            {"d16", "😵", "Sin parpadear", "Ve 16 horas en un solo día", "d", 16},
            {"m1", "🎬", "Primera película", "Termina 1 película", "m", 1},
            {"m2", "🎦", "Dos películas", "Termina 2 películas", "m", 2},
            {"m3", "🎭", "Tres películas", "Termina 3 películas", "m", 3},
            {"m5", "🎥", "Cinco películas", "Termina 5 películas", "m", 5},
            {"m10", "🎞", "Diez películas", "Termina 10 películas", "m", 10},
            {"m15", "🎫", "Quince películas", "Termina 15 películas", "m", 15},
            {"m20", "🎤", "Veinte películas", "Termina 20 películas", "m", 20},
            {"m25", "📽", "Veinticinco películas", "Termina 25 películas", "m", 25},
            {"m30", "🎼", "Treinta películas", "Termina 30 películas", "m", 30},
            {"m40", "🎨", "Cuarenta películas", "Termina 40 películas", "m", 40},
            {"m50", "🏆", "Cincuenta películas", "Termina 50 películas", "m", 50},
            {"m60", "🧨", "Sesenta películas", "Termina 60 películas", "m", 60},
            {"m75", "🏟", "Setenta y cinco películas", "Termina 75 películas", "m", 75},
            {"m100", "🎖", "Cien películas", "Termina 100 películas", "m", 100},
            {"m150", "🏺", "Ciento cincuenta películas", "Termina 150 películas", "m", 150},
            {"m200", "🏛", "Doscientas películas", "Termina 200 películas", "m", 200},
            {"m250", "🗺", "Doscientas cincuenta películas", "Termina 250 películas", "m", 250},
            {"m300", "🕍", "Trescientas películas", "Termina 300 películas", "m", 300},
            {"m400", "🗼", "Cuatrocientas películas", "Termina 400 películas", "m", 400},
            {"m500", "🌐", "Quinientas películas", "Termina 500 películas", "m", 500},
            {"m750", "💫", "Setecientas cincuenta películas", "Termina 750 películas", "m", 750},
            {"m1000", "🔮", "Mil películas", "Termina 1000 películas", "m", 1000},
            {"p5", "📎", "Cinco episodios", "Termina 5 episodios", "p", 5},
            {"p10", "📼", "Diez episodios", "Termina 10 episodios", "p", 10},
            {"p15", "📌", "Quince episodios", "Termina 15 episodios", "p", 15},
            {"p20", "📍", "Veinte episodios", "Termina 20 episodios", "p", 20},
            {"p25", "💿", "Veinticinco episodios", "Termina 25 episodios", "p", 25},
            {"p30", "📆", "Treinta episodios", "Termina 30 episodios", "p", 30},
            {"p40", "📅", "Cuarenta episodios", "Termina 40 episodios", "p", 40},
            {"p50", "📚", "Cincuenta episodios", "Termina 50 episodios", "p", 50},
            {"p60", "🗒", "Sesenta episodios", "Termina 60 episodios", "p", 60},
            {"p75", "📓", "Setenta y cinco episodios", "Termina 75 episodios", "p", 75},
            {"p100", "📀", "Cien episodios", "Termina 100 episodios", "p", 100},
            {"p150", "📖", "Ciento cincuenta episodios", "Termina 150 episodios", "p", 150},
            {"p200", "🗂", "Doscientos episodios", "Termina 200 episodios", "p", 200},
            {"p300", "📒", "Trescientos episodios", "Termina 300 episodios", "p", 300},
            {"p400", "📕", "Cuatrocientos episodios", "Termina 400 episodios", "p", 400},
            {"p500", "🏅", "Quinientos episodios", "Termina 500 episodios", "p", 500},
            {"p750", "📗", "Setecientos cincuenta episodios", "Termina 750 episodios", "p", 750},
            {"p1000", "🥇", "Mil episodios", "Termina 1000 episodios", "p", 1000},
            {"p1500", "📘", "Mil quinientos episodios", "Termina 1500 episodios", "p", 1500},
            {"p2000", "📙", "Dos mil episodios", "Termina 2000 episodios", "p", 2000},
            {"p2500", "🎗", "Dos mil quinientos episodios", "Termina 2500 episodios", "p", 2500},
            {"p3000", "🥈", "Tres mil episodios", "Termina 3000 episodios", "p", 3000},
            {"p5000", "🧬", "Cinco mil episodios", "Termina 5000 episodios", "p", 5000},
            {"c1", "✅", "Serie completa", "Termina una serie hasta su último episodio", "c", 1},
            {"c2", "🧩", "Dos series completas", "Termina 2 series hasta su último episodio", "c", 2},
            {"c3", "🎓", "Tres series completas", "Termina 3 series hasta su último episodio", "c", 3},
            {"c5", "🏁", "Cinco series completas", "Termina 5 series hasta su último episodio", "c", 5},
            {"c7", "🚩", "Siete series completas", "Termina 7 series hasta su último episodio", "c", 7},
            {"c10", "🌠", "Diez series completas", "Termina 10 series hasta su último episodio", "c", 10},
            {"c15", "🧱", "Quince series", "Termina 15 series hasta su último episodio", "c", 15},
            {"c20", "🔑", "Veinte series", "Termina 20 series hasta su último episodio", "c", 20},
            {"c25", "🪐", "Veinticinco series", "Termina 25 series hasta su último episodio", "c", 25},
            {"c35", "🧲", "Treinta y cinco series", "Termina 35 series hasta su último episodio", "c", 35},
            {"c50", "🛸", "Cincuenta series", "Termina 50 series hasta su último episodio", "c", 50},
            {"c75", "🔝", "Setenta y cinco series", "Termina 75 series hasta su último episodio", "c", 75},
            {"c100", "🌌", "Cien series completas", "Termina 100 series hasta su último episodio", "c", 100},
            {"t1", "💡", "Memoria de cine", "Acierta las 3 preguntas de una trivia", "t", 1},
            {"t5", "🧠", "Buena memoria", "Acierta completas 5 trivias", "t", 5},
            {"t15", "🎬", "Crítico de cine", "Acierta completas 15 trivias", "t", 15},
            {"t40", "📽", "Enciclopedia del cine", "Acierta completas 40 trivias", "t", 40},
    };

    private static JSONObject load(Context c) {
        try {
            return new JSONObject(Repo.up(c).getString("logros", "{}"));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static void save(Context c, JSONObject o) {
        Repo.up(c).edit().putString("logros", o.toString()).apply();
    }

    private static long dayNum() {
        java.util.TimeZone tz = java.util.TimeZone.getDefault();
        long now = System.currentTimeMillis();
        return (now + tz.getOffset(now)) / 86400000L;
    }

    /** Contador de este equipo + lo de los otros equipos de la misma cuenta (llega de la nube en "oth"). */
    private static long sum(JSONObject s, String k) {
        JSONObject o = s.optJSONObject("oth");
        return s.optLong(k, 0) + (o == null ? 0 : o.optLong(k, 0));
    }

    /** Valor actual de una medalla (en las unidades de su meta). */
    private static double value(JSONObject s, String type) {
        if ("h".equals(type)) return sum(s, "ms") / 3600000.0;
        if ("s".equals(type)) return s.optInt("best", 0);
        if ("n".equals(type)) return sum(s, "nightMs") / 60000.0;
        if ("e".equals(type)) return sum(s, "earlyMs") / 60000.0;
        if ("d".equals(type)) return s.optLong("maxDayMs", 0) / 3600000.0;
        if ("m".equals(type)) return sum(s, "mv");
        if ("p".equals(type)) return sum(s, "ep");
        if ("c".equals(type)) return sum(s, "sd");
        if ("t".equals(type)) return sum(s, "tr");
        return 0;
    }

    /** Revisa las medallas y devuelve las recién desbloqueadas (ya guardadas). */
    private static List<Object[]> check(JSONObject s) {
        List<Object[]> nuevas = new ArrayList<Object[]>();
        try {
            JSONObject un = s.optJSONObject("un");
            if (un == null) un = new JSONObject();
            for (Object[] d : DEFS) {
                String id = (String) d[0];
                if (un.has(id)) continue;
                if (value(s, (String) d[4]) >= ((Integer) d[5]).doubleValue()) {
                    un.put(id, System.currentTimeMillis());
                    nuevas.add(d);
                }
            }
            s.put("un", un);
        } catch (Exception ignored) {
        }
        return nuevas;
    }

    /** 2.90: suma el tiempo visto a cada género del título (para «género favorito»). */
    static synchronized void addGeneros(Context c, long ms, java.util.List<String> gs) {
        if (ms <= 0 || gs == null || gs.isEmpty()) return;
        try {
            JSONObject s = load(c);
            JSONObject g = s.optJSONObject("gen");
            if (g == null) g = new JSONObject();
            for (String x : gs) g.put(x, g.optLong(x, 0) + ms);
            s.put("gen", g);
            save(c, s);
        } catch (Exception ignored) {
        }
    }

    /** 2.90: género con más horas vistas, o "" si aún no hay. */
    static String generoFavorito(JSONObject s) {
        JSONObject g = s.optJSONObject("gen");
        String best = "";
        long bm = 0;
        if (g != null) {
            java.util.Iterator<String> it = g.keys();
            while (it.hasNext()) {
                String k = it.next();
                if (g.optLong(k, 0) > bm) {
                    bm = g.optLong(k, 0);
                    best = k;
                }
            }
        }
        return best;
    }

    /** Suma tiempo reproducido (ms). Devuelve las medallas nuevas (cada una {id, emoji, nombre, descripción, ...}). */
    static synchronized List<Object[]> add(Context c, long ms) {
        if (ms <= 0) return new ArrayList<Object[]>();
        JSONObject s = load(c);
        try {
            ano(s);
            s.put("ms", s.optLong("ms", 0) + ms);
            long today = dayNum();
            if (s.optLong("dn", -1) != today) {
                s.put("dn", today);
                s.put("dayMs", 0L);
            }
            long dayMs = s.optLong("dayMs", 0) + ms;
            s.put("dayMs", dayMs);
            if (dayMs > s.optLong("maxDayMs", 0)) s.put("maxDayMs", dayMs);
            JSONObject yr = s.getJSONObject("yr");
            if (dayMs > yr.optLong("max", 0)) yr.put("max", dayMs);
            int hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
            if (hour >= 1 && hour < 5) s.put("nightMs", s.optLong("nightMs", 0) + ms);
            if (hour >= 5 && hour < 7) s.put("earlyMs", s.optLong("earlyMs", 0) + ms);
            // Día "activo": 10 min o más; la racha cuenta días activos seguidos que terminan hoy
            if (dayMs >= 600000L) {
                JSONArray days = s.optJSONArray("days");
                if (days == null) days = new JSONArray();
                boolean has = false;
                for (int i = 0; i < days.length(); i++) if (days.optLong(i) == today) has = true;
                if (!has) {
                    days.put(today);
                    JSONArray cut = new JSONArray();
                    for (int i = Math.max(0, days.length() - 800); i < days.length(); i++) cut.put(days.optLong(i));
                    days = cut;
                    s.put("days", days);
                }
                s.put("best", Math.max(s.optInt("best", 0), streak(days, today)));
            }
        } catch (Exception ignored) {
        }
        List<Object[]> nuevas = check(s);
        save(c, s);
        return nuevas;
    }

    private static int streak(JSONArray days, long today) {
        java.util.HashSet<Long> set = new java.util.HashSet<Long>();
        for (int i = 0; i < days.length(); i++) set.add(days.optLong(i));
        int n = 0;
        long d = today;
        if (!set.contains(d)) d--;
        while (set.contains(d)) {
            n++;
            d--;
        }
        return n;
    }

    /** Un episodio o película llegó al final. key = id o id:SxE (no cuenta dos veces). lastEp = era el último episodio de la serie. */
    static synchronized List<Object[]> finished(Context c, String key, boolean serie, boolean lastEp, String serieId) {
        JSONObject s = load(c);
        try {
            JSONArray done = s.optJSONArray("done");
            if (done == null) done = new JSONArray();
            boolean has = false;
            for (int i = 0; i < done.length(); i++) if (key.equals(done.optString(i))) has = true;
            if (serieId != null) s.put("ult", serieId).put("ultT", System.currentTimeMillis()); // 3.05: para «Porque viste…»
            if (!has) {
                done.put(key);
                if (done.length() > 3000) {
                    JSONArray cut = new JSONArray();
                    for (int i = 500; i < done.length(); i++) cut.put(done.optString(i));
                    done = cut;
                }
                s.put("done", done);
                if (serie) s.put("ep", s.optInt("ep", 0) + 1);
                else s.put("mv", s.optInt("mv", 0) + 1);
            }
            if (serie && lastEp && serieId != null) {
                String sk = "S:" + serieId;
                boolean h2 = false;
                for (int i = 0; i < done.length(); i++) if (sk.equals(done.optString(i))) h2 = true;
                if (!h2) {
                    done.put(sk);
                    s.put("done", done);
                    s.put("sd", s.optInt("sd", 0) + 1);
                }
            }
        } catch (Exception ignored) {
        }
        List<Object[]> nuevas = check(s);
        save(c, s);
        return nuevas;
    }


    // ---- Sincronización con la cuenta (Firestore: users/{uid}.logros) ----
    // Cada equipo escribe solo su propio contador en logros.dev.<id>; el total es la suma de todos los equipos.
    // Los días activos (racha), el mejor día y las medallas se unen entre equipos.

    private static String devId(Context c) {
        String v = Repo.sp(c).getString("lg_dev", "");
        if (v.isEmpty()) {
            v = "a" + Long.toString(Math.abs(new java.util.Random().nextLong()) % 2176782336L, 36);
            Repo.sp(c).edit().putString("lg_dev", v).commit();
        }
        return v;
    }

    /** Cuerpo y máscara para el PATCH de Firestore con los logros de este equipo, o null si no hay nada que subir. */
    static synchronized String[] cloudOut(Context c) throws Exception {
        JSONObject s = load(c);
        if (s.optLong("ms", 0) <= 0 && s.optInt("mv", 0) <= 0 && s.optInt("ep", 0) <= 0) return null;
        String id = devId(c);
        JSONObject mine = new JSONObject();
        String[] ks = {"ms", "nightMs", "earlyMs", "mv", "ep", "sd", "tr"};
        for (String k : ks) mine.put(k, s.optLong(k, 0));
        mine.put("ts", System.currentTimeMillis());
        JSONObject dev = new JSONObject().put(id, mine);
        JSONObject lg = new JSONObject();
        lg.put("dev", dev);
        JSONArray days = s.optJSONArray("days");
        lg.put("days", days == null ? new JSONArray() : days);
        lg.put("maxDayMs", s.optLong("maxDayMs", 0));
        lg.put("un", s.optJSONObject("un") == null ? new JSONObject() : s.optJSONObject("un"));
        JSONObject fields = new JSONObject().put("logros", Sync.toFs(lg));
        String mask = "updateMask.fieldPaths=logros.dev." + id + "&updateMask.fieldPaths=logros.days&updateMask.fieldPaths=logros.maxDayMs&updateMask.fieldPaths=logros.un";
        return new String[]{new JSONObject().put("fields", fields).toString(), mask};
    }

    /** Une lo que hay en la nube (campo "logros" ya convertido a JSON). Devuelve las medallas nuevas. */
    static synchronized List<Object[]> mergeCloud(Context c, JSONObject cloud) {
        if (cloud == null) return new ArrayList<Object[]>();
        JSONObject s = load(c);
        try {
            String me = devId(c);
            JSONObject oth = new JSONObject();
            JSONObject dev = cloud.optJSONObject("dev");
            String[] ks = {"ms", "nightMs", "earlyMs", "mv", "ep", "sd", "tr"};
            if (dev != null) {
                java.util.Iterator<String> it = dev.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    if (k.equals(me) || dev.optJSONObject(k) == null) continue;
                    for (String f : ks) oth.put(f, oth.optLong(f, 0) + dev.optJSONObject(k).optLong(f, 0));
                }
            }
            s.put("oth", oth);
            ano(s);
            JSONObject yr = s.getJSONObject("yr");
            if (yr.optInt("n", 0) == 1) {
                JSONObject b = yr.getJSONObject("b");
                for (String f : ANO) b.put(f, b.optLong(f, 0) + oth.optLong(f, 0));
                yr.remove("n");
            }
            s.put("maxDayMs", Math.max(s.optLong("maxDayMs", 0), cloud.optLong("maxDayMs", 0)));
            // días activos: unión
            java.util.TreeSet<Long> set = new java.util.TreeSet<Long>();
            JSONArray a = s.optJSONArray("days");
            if (a != null) for (int i = 0; i < a.length(); i++) set.add(a.optLong(i));
            JSONArray b = cloud.optJSONArray("days");
            if (b != null) for (int i = 0; i < b.length(); i++) set.add(b.optLong(i));
            JSONArray days = new JSONArray();
            java.util.ArrayList<Long> l = new java.util.ArrayList<Long>(set);
            for (int i = Math.max(0, l.size() - 800); i < l.size(); i++) days.put(l.get(i).longValue());
            s.put("days", days);
            s.put("best", Math.max(s.optInt("best", 0), streak(days, dayNum())));
            // medallas: unión (se conserva la fecha más antigua)
            JSONObject un = s.optJSONObject("un") == null ? new JSONObject() : s.optJSONObject("un");
            JSONObject cu = cloud.optJSONObject("un");
            if (cu != null) {
                java.util.Iterator<String> it = cu.keys();
                while (it.hasNext()) {
                    String k = it.next();
                    long t = cu.optLong(k, 0);
                    if (!un.has(k) || (t > 0 && t < un.optLong(k, Long.MAX_VALUE))) un.put(k, t);
                }
            }
            s.put("un", un);
        } catch (Exception ignored) {
        }
        List<Object[]> nuevas = check(s);
        save(c, s);
        return nuevas;
    }

    /** 3.05: trivia con las 3 correctas; cada película cuenta una sola vez. */
    static synchronized List<Object[]> trivia(Context c, String peli) {
        JSONObject s = load(c);
        try {
            JSONArray a = s.optJSONArray("trv");
            if (a == null) a = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (peli.equals(a.optString(i))) return new ArrayList<Object[]>();
            a.put(peli);
            s.put("trv", a).put("tr", s.optInt("tr", 0) + 1);
        } catch (Exception ignored) {
        }
        List<Object[]> nuevas = check(s);
        save(c, s);
        return nuevas;
    }

    static String ultimaId(Context c) {
        return load(c).optString("ult", "");
    }

    static long ultimaT(Context c) {
        return load(c).optLong("ultT", 0);
    }

    static java.util.Set<String> terminados(Context c) {
        java.util.Set<String> r = new java.util.HashSet<String>();
        JSONArray d = load(c).optJSONArray("done");
        if (d != null) for (int i = 0; i < d.length(); i++) {
            String k = d.optString(i);
            r.add(k.startsWith("S:") ? k.substring(2) : k);
        }
        return r;
    }

    // ---- 3.05: «Tu año en Pelipe». yr = {y: año, b: totales con los que empezó, max: mejor día}; prev = el año anterior ya cerrado.
    // Pelipe nació en 2026: ese año parte de cero. Mismo formato que la web.
    private static final String[] ANO = {"ms", "mv", "ep", "sd"};

    private static void ano(JSONObject s) throws Exception {
        int y = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR);
        JSONObject yr = s.optJSONObject("yr");
        if (yr != null && yr.optInt("y", 0) == y) return;
        if (yr != null) s.put("prev", deAno(s, yr));
        JSONObject b = new JSONObject(), n = new JSONObject();
        if (y != 2026) for (String k : ANO) b.put(k, sum(s, k));
        n.put("y", y).put("b", b).put("max", y == 2026 ? s.optLong("maxDayMs", 0) : 0L);
        if (y != 2026 && yr == null && sum(s, "ms") == 0) n.put("n", 1); // equipo nuevo: falta descontar lo que traiga la cuenta
        s.put("yr", n);
    }

    private static JSONObject deAno(JSONObject s, JSONObject yr) throws Exception {
        JSONObject r = new JSONObject().put("y", yr.optInt("y")).put("max", yr.optLong("max", 0)), b = yr.optJSONObject("b");
        for (String k : ANO) r.put(k, Math.max(0L, sum(s, k) - (b == null ? 0 : b.optLong(k, 0))));
        return r;
    }

    /** Del 15 de diciembre al 10 de enero. */
    static boolean enResumen() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        int x = (c.get(java.util.Calendar.MONTH) + 1) * 100 + c.get(java.util.Calendar.DAY_OF_MONTH);
        return x >= 1215 || x <= 102; // 3.13: último día, 2 de enero
    }

    /** {y, ms, mv, ep, sd, max, dias, racha, mes, medallas, genero} o null. En enero sigue siendo el año que terminó. */
    static JSONObject anual(Context c) {
        try {
            JSONObject s = load(c);
            java.util.Calendar h = java.util.Calendar.getInstance();
            int y = h.get(java.util.Calendar.YEAR) - (h.get(java.util.Calendar.MONTH) == 0 ? 1 : 0);
            JSONObject yr = s.optJSONObject("yr");
            if (yr == null) yr = new JSONObject().put("y", h.get(java.util.Calendar.YEAR)).put("max", s.optLong("maxDayMs", 0));
            JSONObject r = yr.optInt("y") == y ? deAno(s, yr) : s.optJSONObject("prev");
            if (r == null || r.optInt("y") != y) return null;
            java.util.TimeZone utc = java.util.TimeZone.getTimeZone("UTC");
            java.util.TreeSet<Long> dias = new java.util.TreeSet<Long>();
            int[] mes = new int[12];
            JSONArray d = s.optJSONArray("days");
            java.util.Calendar k = java.util.Calendar.getInstance(utc);
            if (d != null) for (int i = 0; i < d.length(); i++) {
                k.setTimeInMillis(d.optLong(i) * 86400000L);
                if (k.get(java.util.Calendar.YEAR) == y && dias.add(d.optLong(i))) mes[k.get(java.util.Calendar.MONTH)]++;
            }
            int racha = 0, n = 0, mm = -1;
            long ant = -9;
            for (long x : dias) {
                n = x == ant + 1 ? n + 1 : 1;
                ant = x;
                racha = Math.max(racha, n);
            }
            for (int i = 0; i < 12; i++) if (mes[i] > 0 && (mm < 0 || mes[i] > mes[mm])) mm = i;
            int med = 0;
            JSONObject un = s.optJSONObject("un");
            if (un != null) {
                java.util.Iterator<String> it = un.keys();
                while (it.hasNext()) {
                    h.setTimeInMillis(un.optLong(it.next(), 0));
                    if (h.get(java.util.Calendar.YEAR) == y) med++;
                }
            }
            return new JSONObject(r.toString()).put("dias", dias.size()).put("racha", racha).put("mes", mm).put("medallas", med).put("genero", generoFavorito(s));
        } catch (Exception e) {
            return null;
        }
    }

    static String horas(long ms) {
        return fmtH(ms / 3600000.0);
    }

    // ---- Nivel ----
    static double hours(Context c) {
        return sum(load(c), "ms") / 3600000.0;
    }

    static int level(double h) {
        int lv = 0;
        for (int i = 0; i < LV_H.length; i++) if (h >= LV_H[i]) lv = i;
        return lv;
    }

    static String levelName(int lv) {
        return LV_N[Math.max(0, Math.min(LV_N.length - 1, lv))];
    }

    private static String fmtH(double h) {
        if (h < 1) return Math.round(h * 60) + " min";
        return (h < 10 ? String.format(java.util.Locale.US, "%.1f", h) : String.valueOf(Math.round(h))) + " h";
    }

    /** Texto "Nivel 6 · Cinéfilo" y progreso 0..1 hacia el siguiente (1 si ya es el máximo). */
    static String levelText(Context c) {
        return "Nivel " + (level(hours(c)) + 1) + " · " + levelName(level(hours(c)));
    }

    static int levelIdx(Context c) {
        return level(hours(c));
    }

    static boolean has(Context c, String id) {
        JSONObject un = load(c).optJSONObject("un");
        return un != null && un.has(id);
    }

    static String nameOf(String id) {
        for (Object[] d : DEFS) if (id.equals(d[0])) return (String) d[2];
        return id;
    }

    /** Títulos que se pueden elegir: los niveles alcanzados y los logros desbloqueados. */
    static List<String> titulos(Context c) {
        List<String> out = new ArrayList<String>();
        int lv = levelIdx(c);
        for (int i = 1; i <= lv; i++) out.add(levelName(i));
        JSONObject un = load(c).optJSONObject("un");
        if (un != null) for (Object[] d : DEFS) if (un.has((String) d[0]) && !out.contains((String) d[2])) out.add((String) d[2]);
        return out;
    }

    /** Color del marco del animalito según el nivel (0 = sin marco). */
    static int marco(Context c) {
        int lv = levelIdx(c);
        if (lv >= 11) return 0xFFC77DFF;
        if (lv >= 9) return 0xFF2EC4B6;
        if (lv >= 7) return 0xFFFFC83D;
        if (lv >= 5) return 0xFFC0C8D4;
        if (lv >= 3) return 0xFFCD7F32;
        return 0;
    }

    static String marcoNombre(Context c) {
        int lv = levelIdx(c);
        if (lv >= 11) return "Marco violeta";
        if (lv >= 9) return "Marco turquesa";
        if (lv >= 7) return "Marco oro";
        if (lv >= 5) return "Marco plata";
        if (lv >= 3) return "Marco bronce";
        return "";
    }

    /** Al abrir Logros: si subiste de nivel desde la última vez, confeti y aviso. */
    static void avisarNivel(Activity a) {
        int lv = levelIdx(a);
        int seen = Repo.sp(a).getInt("lv_seen", -1);
        Repo.sp(a).edit().putInt("lv_seen", lv).apply();
        if (seen >= 0 && lv > seen) {
            Confeti.lanzar(a);
            android.widget.Toast.makeText(a, "¡Subiste al nivel " + (lv + 1) + " · " + levelName(lv) + "!", android.widget.Toast.LENGTH_LONG).show();
        }
    }

    static float levelProgress(Context c) {
        double h = hours(c);
        int lv = level(h);
        if (lv >= LV_H.length - 1) return 1f;
        return (float) ((h - LV_H[lv]) / (LV_H[lv + 1] - LV_H[lv]));
    }

    static String levelNext(Context c) {
        double h = hours(c);
        int lv = level(h);
        if (lv >= LV_H.length - 1) return "Nivel máximo";
        return fmtH(h) + " de " + LV_H[lv + 1] + " h para " + levelName(lv + 1);
    }

    static int unlockedCount(Context c) {
        JSONObject un = load(c).optJSONObject("un");
        return un == null ? 0 : un.length();
    }

    static int total() {
        return DEFS.length;
    }

    /** Resumen compacto (pastilla + barra + texto) para la ventana de Cuenta. */
    static View summary(final Activity a) {
        LinearLayout col = new LinearLayout(a);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView pill = Ui.text(a, levelText(a), 13, 0xFF7FE3D9, true);
        pill.setPadding(Ui.dp(a, 14), Ui.dp(a, 4), Ui.dp(a, 14), Ui.dp(a, 4));
        pill.setBackground(Ui.shape(0x222EC4B6, Ui.RING, Ui.dp(a, 1), Ui.dp(a, 14)));
        col.addView(pill);
        LinearLayout bar = new LinearLayout(a);
        bar.setBackground(Ui.shape(0xFF2A2A38, 0, 0, Ui.dp(a, 3)));
        View fill = new View(a);
        fill.setBackground(Ui.shape(Ui.ACC2, 0, 0, Ui.dp(a, 3)));
        float p = Math.max(0.03f, Math.min(1f, levelProgress(a)));
        bar.addView(fill, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, p));
        bar.addView(new View(a), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - p));
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Ui.dp(a, 220), Ui.dp(a, 6));
        bp.topMargin = Ui.dp(a, 8);
        col.addView(bar, bp);
        TextView nx = Ui.text(a, levelNext(a) + "  ·  " + unlockedCount(a) + " de " + total() + " logros", 12, Ui.MUTE, false);
        nx.setGravity(Gravity.CENTER);
        nx.setPadding(0, Ui.dp(a, 4), 0, 0);
        col.addView(nx);
        return col;
    }

    /** Ventana con los contadores y la cuadrícula de medallas. En TV se recorre con las flechas; el detalle de la medalla enfocada va abajo. */
    static void show(final Activity a) {
        final boolean tv = Ui.tv(a);
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        final JSONObject s = load(a);
        final JSONObject un = s.optJSONObject("un") == null ? new JSONObject() : s.optJSONObject("un");

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(Ui.BG2, 0x552EC4B6, Ui.dp(a, 1), Ui.dp(a, 18)));
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 16), Ui.dp(a, 20), Ui.dp(a, 14));

        LinearLayout head = new LinearLayout(a);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView ttl = Ui.conIcono(Ui.text(a, "Logros", 20, 0xFFFFFFFF, true), R.drawable.ic_nav_trophy, Ui.ACC2, 22);
        head.addView(ttl, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        head.addView(Ui.text(a, un.length() + " de " + DEFS.length, 14, Ui.MUTE, true));
        box.addView(head);
        TextView lv = Ui.text(a, levelText(a) + "   ·   " + levelNext(a), 13, 0xFF7FE3D9, true);
        lv.setPadding(0, Ui.dp(a, 4), 0, Ui.dp(a, 10));
        box.addView(lv);

        // Contadores
        LinearLayout stats = new LinearLayout(a);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        String[][] st = {
                {fmtH(sum(s, "ms") / 3600000.0), "tiempo visto"},
                {String.valueOf(sum(s, "mv")), "películas"},
                {String.valueOf(sum(s, "ep")), "episodios"},
                {String.valueOf(currentStreak(s)), "días de racha"}};
        for (int i = 0; i < st.length; i++) {
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackground(Ui.shape(Ui.BG3, Ui.LINE, Ui.dp(a, 1), Ui.dp(a, 10)));
            cell.setPadding(Ui.dp(a, 4), Ui.dp(a, 8), Ui.dp(a, 4), Ui.dp(a, 8));
            cell.addView(Ui.text(a, st[i][0], 17, 0xFFFFFFFF, true));
            cell.addView(Ui.text(a, st[i][1], 11, Ui.MUTE, false));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) cp.leftMargin = Ui.dp(a, 8);
            stats.addView(cell, cp);
        }
        box.addView(stats);
        // 2.90: género favorito y mayor maratón
        String fav = generoFavorito(s);
        String mar = s.optLong("maxDayMs", 0) > 0 ? fmtH(s.optLong("maxDayMs", 0) / 3600000.0) : "";
        if (!fav.isEmpty() || !mar.isEmpty()) {
            TextView ex = Ui.text(a, (fav.isEmpty() ? "" : "Género favorito: " + fav) + (!fav.isEmpty() && !mar.isEmpty() ? "   ·   " : "") + (mar.isEmpty() ? "" : "Mayor maratón: " + mar + " en un día"), 12, 0xFF7DE3D8, true);
            ex.setGravity(Gravity.CENTER);
            ex.setPadding(0, Ui.dp(a, 8), 0, 0);
            box.addView(ex);
        }

        // Detalle de la medalla enfocada
        final TextView detail = Ui.text(a, tv ? "Mueve el foco sobre una medalla para ver cómo se gana." : "Toca una medalla para ver cómo se gana.", 13, 0xFFD6D6E2, false);
        detail.setGravity(Gravity.CENTER);
        detail.setMinLines(2);
        detail.setTextSize(tv ? 15 : 13);
        detail.setTextColor(0xFFFFFFFF);
        detail.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        detail.setPadding(Ui.dp(a, 12), Ui.dp(a, 8), Ui.dp(a, 12), Ui.dp(a, 8));
        detail.setBackground(Ui.shape(0xFF17327A, 0xFF5B8CFF, Ui.dp(a, 1), Ui.dp(a, 12))); // 2.69: azul de la plataforma (antes se confundía con lo amarillo)

        // Cuadrícula
        final int cols = tv ? 6 : 3;
        LinearLayout grid = new LinearLayout(a);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(Ui.dp(a, 16), Ui.dp(a, 18), Ui.dp(a, 16), Ui.dp(a, 18)); // margen para que el aro de foco no se recorte
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        LinearLayout row = null;
        View firstCell = null;
        // 2.95: con tantas medallas la lista se hace larga: se muestran unas 20 (filas completas) y un botón despliega el resto
        final int lim = ((20 + cols - 1) / cols) * cols;
        final List<View> filasExtra = new ArrayList<View>();
        final View[] primeraExtra = new View[1];
        for (int i = 0; i < DEFS.length; i++) {
            if (i % cols == 0) {
                row = new LinearLayout(a);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setClipChildren(false);
                if (i >= lim) { row.setVisibility(View.GONE); filasExtra.add(row); }
                LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rp.topMargin = i == 0 ? 0 : Ui.dp(a, 8);
                grid.addView(row, rp);
            }
            final Object[] df = DEFS[i];
            final boolean ok = un.has((String) df[0]);
            double val = value(s, (String) df[4]);
            double goal = ((Integer) df[5]).doubleValue();
            final String prog = ok ? "Desbloqueada" : "Progreso: " + fmtVal((String) df[4], val) + " de " + fmtVal((String) df[4], goal);
            LinearLayout cell = new LinearLayout(a);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(Ui.dp(a, 2), Ui.dp(a, 8), Ui.dp(a, 2), Ui.dp(a, 8));
            cell.setFocusable(true);
            cell.setClickable(true);
            int fill = ok ? 0xFF0F2A29 : Ui.BG3;
            cell.setBackground(Ui.states(Ui.shape(ok ? 0xFF0F3A37 : 0xFF26263A, Ui.RING, Ui.dp(a, 4), Ui.dp(a, 10)), Ui.shape(fill, ok ? 0xFF2EC4B6 : Ui.LINE, Ui.dp(a, ok ? 2 : 1), Ui.dp(a, 10)))); // 2.89: aro de foco mas grueso y celda desbloqueada con borde naranja mas marcado
            TextView ic = Ui.text(a, ok ? (String) df[1] : "🔒", 24, Color.WHITE, false);
            ic.setGravity(Gravity.CENTER);
            if (!ok) ic.setText(Ui.soloIcono(a, R.drawable.ic_nav_lock, 24));
            ic.setAlpha(ok ? 1f : 0.55f);
            cell.addView(ic);
            TextView nm = Ui.text(a, (String) df[2], 11, ok ? 0xFF7FE3D9 : Ui.MUTE, true);
            nm.setGravity(Gravity.CENTER);
            nm.setMaxLines(2);
            cell.addView(nm);
            if (!ok) {
                LinearLayout bar = new LinearLayout(a);
                bar.setBackground(Ui.shape(0xFF2A2A38, 0, 0, Ui.dp(a, 2)));
                float p = (float) Math.max(0.02, Math.min(1.0, val / goal));
                View f = new View(a);
                f.setBackground(Ui.shape(Ui.ACC2, 0, 0, Ui.dp(a, 2)));
                bar.addView(f, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, p));
                bar.addView(new View(a), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - p));
                LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 4));
                bp.topMargin = Ui.dp(a, 5);
                bp.leftMargin = Ui.dp(a, 8);
                bp.rightMargin = Ui.dp(a, 8);
                cell.addView(bar, bp);
            }
            final String info = (ok ? (String) df[1] + " " : "") + df[2] + " — " + df[3] + "\n" + prog;
            View.OnClickListener show = new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    detail.setText(info);
                }
            };
            cell.setOnClickListener(show);
            cell.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override
                public void onFocusChange(View v, boolean f) {
                    if (f) detail.setText(info);
                    v.animate().scaleX(f ? 1.04f : 1f).scaleY(f ? 1.04f : 1f).setDuration(120).start();
                }
            });
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i % cols > 0) cp.leftMargin = Ui.dp(a, 8);
            row.addView(cell, cp);
            if (firstCell == null) firstCell = cell;
            if (i == lim) primeraExtra[0] = cell;
        }
        // Completa la última fila con huecos para que las celdas midan igual
        int rest = (cols - DEFS.length % cols) % cols;
        for (int i = 0; i < rest; i++) {
            View gap = new View(a);
            LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(0, 1, 1f);
            gp.leftMargin = Ui.dp(a, 8);
            row.addView(gap, gp);
        }
        if (DEFS.length > lim) {
            final TextView mas = Ui.button(a, "Ver más logros (" + (DEFS.length - lim) + ")", false);
            LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            mp.gravity = Gravity.CENTER_HORIZONTAL;
            mp.topMargin = Ui.dp(a, 12);
            grid.addView(mas, mp);
            final LinearLayout gridF = grid;
            mas.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    gridF.removeView(mas);
                    for (View r : filasExtra) r.setVisibility(View.VISIBLE);
                    if (primeraExtra[0] != null) primeraExtra[0].requestFocus();
                }
            });
        }
        ScrollView sv = new ScrollView(a);
        sv.setVerticalScrollBarEnabled(false);
        sv.setClipChildren(false);
        sv.setClipToPadding(false);
        sv.addView(grid);
        int maxH = (int) (a.getResources().getDisplayMetrics().heightPixels * (tv ? 0.42f : 0.46f));
        box.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sv.getLayoutParams().height = Math.min(maxH, Ui.dp(a, tv ? 230 : 330));
        LinearLayout.LayoutParams dtp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dtp.topMargin = Ui.dp(a, 8);
        box.addView(detail, dtp);

        TextView close = Ui.button(a, "Cerrar", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.CENTER_HORIZONTAL;
        clp.topMargin = Ui.dp(a, 6);
        box.addView(close, clp);

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams();
            lp.copyFrom(w.getAttributes());
            lp.width = Math.min(Ui.dp(a, tv ? 760 : 430), a.getResources().getDisplayMetrics().widthPixels - Ui.dp(a, 24));
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0.7f;
            w.setAttributes(lp);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        }
        d.show();
        if (firstCell != null) firstCell.requestFocus();
        avisarNivel(a);
    }

    private static int currentStreak(JSONObject s) {
        JSONArray days = s.optJSONArray("days");
        return days == null ? 0 : streak(days, dayNum());
    }

    private static String fmtVal(String type, double v) {
        if ("h".equals(type) || "d".equals(type)) return fmtH(v);
        if ("n".equals(type) || "e".equals(type)) return Math.round(v) + " min";
        if ("s".equals(type)) return Math.round(v) + " días";
        return String.valueOf(Math.round(v));
    }
}

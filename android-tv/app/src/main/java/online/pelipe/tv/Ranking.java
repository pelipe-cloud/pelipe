package online.pelipe.tv;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * "Las que más encantan": cuenta las reacciones reales de cada título en Firebase (peliculas/{id}/votos),
 * las mismas que se dan en la web y en la app, y las guarda 30 min en el equipo para no gastar lecturas.
 */
final class Ranking {
    interface Cb {
        void done(Map<String, Integer> m);
    }

    private static final long TTL = 30 * 60 * 1000L;
    private static final int MAX = 150;

    static Map<String, Integer> cached(Context c) {
        Map<String, Integer> m = new HashMap<String, Integer>();
        try {
            JSONObject o = new JSONObject(Repo.sp(c).getString("rank_json", "{}"));
            Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                m.put(k, o.optInt(k, 0));
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    static boolean fresh(Context c) {
        return System.currentTimeMillis() - Repo.sp(c).getLong("rank_t", 0) < TTL;
    }

    /** Los títulos con más reacciones primero (solo los que tienen al menos una). */
    static List<JSONObject> top(List<JSONObject> all, final Map<String, Integer> m, int max) {
        List<JSONObject> l = new ArrayList<JSONObject>();
        for (JSONObject o : all) {
            Integer n = m.get(Repo.id(o));
            if (n != null && n > 0) l.add(o);
        }
        Collections.sort(l, new Comparator<JSONObject>() {
            @Override
            public int compare(JSONObject a, JSONObject b) {
                int x = m.get(Repo.id(b)) - m.get(Repo.id(a));
                return x != 0 ? x : Double.compare(Repo.rating(b), Repo.rating(a));
            }
        });
        return l.size() > max ? new ArrayList<JSONObject>(l.subList(0, max)) : l;
    }

    /** Pide los conteos en segundo plano y avisa en el hilo principal. No hace nada si ya están frescos. */
    static void load(final Context ctx, final List<JSONObject> all, final Cb cb) {
        final Context app = ctx.getApplicationContext();
        if (fresh(app)) return;
        final List<String> ids = new ArrayList<String>();
        for (JSONObject o : all) {
            if (ids.size() >= MAX) break;
            ids.add(Repo.id(o));
        }
        Repo.IO.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final String tk = Likes.token(app);
                    final Map<String, Integer> res = Collections.synchronizedMap(new HashMap<String, Integer>(cached(app)));
                    final int[] ok = {0};
                    ExecutorService ex = Executors.newFixedThreadPool(6);
                    for (final String id : ids) {
                        ex.execute(new Runnable() {
                            @Override
                            public void run() {
                                try {
                                    String url = Repo.FB_DOCS + "peliculas/" + java.net.URLEncoder.encode(id, "UTF-8").replace("+", "%20") + ":runAggregationQuery";
                                    String body = "{\"structuredAggregationQuery\":{\"structuredQuery\":{\"from\":[{\"collectionId\":\"votos\"}]},\"aggregations\":[{\"alias\":\"c\",\"count\":{}}]}}";
                                    JSONArray a = new JSONArray(Repo.http("POST", url, body, 9000, tk));
                                    int n = a.getJSONObject(0).getJSONObject("result").getJSONObject("aggregateFields").getJSONObject("c").optInt("integerValue", 0);
                                    res.put(id, n);
                                    synchronized (ok) {
                                        ok[0]++;
                                    }
                                } catch (Exception ignored) {
                                }
                            }
                        });
                    }
                    ex.shutdown();
                    ex.awaitTermination(60, TimeUnit.SECONDS);
                    if (ok[0] == 0) return;
                    JSONObject o = new JSONObject();
                    synchronized (res) {
                        for (Map.Entry<String, Integer> e : res.entrySet()) o.put(e.getKey(), e.getValue());
                    }
                    Repo.sp(app).edit().putString("rank_json", o.toString()).putLong("rank_t", System.currentTimeMillis()).apply();
                    final Map<String, Integer> copy = cached(app);
                    Repo.MAIN.post(new Runnable() {
                        @Override
                        public void run() {
                            cb.done(copy);
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }
}

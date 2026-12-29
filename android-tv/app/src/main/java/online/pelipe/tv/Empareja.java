package online.pelipe.tv;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 3.09: a qué episodio de TMDB corresponde cada uno de los nuestros. Lo normal es el mismo número; si los títulos coinciden con OTROS números
 * (TMDB cuenta episodios perdidos o especiales) se empareja por título. Es la misma lógica de emparejar() en app.js de la web.
 */
final class Empareja {
    private static final Set<String> PAL = new HashSet<String>(Arrays.asList("el la los las un una de del y en a al con por se que the of and to in".split(" ")));

    private static boolean generico(String t) {
        String s = t == null ? "" : t.trim().toLowerCase(Locale.ROOT);
        return s.isEmpty() || s.matches("(episod(e|io)|cap[ií]tulo)\\s*\\d+");
    }

    private static List<String> tok(String t) {
        String s = Normalizer.normalize(t, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT)
                .replaceAll("\\bparte\\s*(\\d+)", " p$1 ").replaceAll("[^a-z0-9]+", " ").trim();
        Set<String> out = new LinkedHashSet<String>();
        for (String w : s.split(" ")) if (!w.isEmpty() && !PAL.contains(w)) out.add(w.length() > 3 && w.endsWith("s") ? w.substring(0, w.length() - 1) : w);
        return new ArrayList<String>(out);
    }

    private static double sim(List<String> a, List<String> b) {
        if (a.isEmpty() && b.isEmpty()) return 1;
        if (a.isEmpty() || b.isEmpty()) return 0;
        int c = 0;
        for (String w : a) if (b.contains(w)) c++;
        return 2.0 * c / (a.size() + b.size());
    }

    /** nuestros: número → título; tmdb: número → nombre. Devuelve nuestro número → número de TMDB (sin entrada = no hay pareja). */
    static Map<Integer, Integer> hacer(List<Integer> nums, List<String> tits, List<Integer> tnums, List<String> tnoms) {
        Map<Integer, Integer> out = new HashMap<Integer, Integer>();
        final List<Integer> mn = new ArrayList<Integer>(), tn = new ArrayList<Integer>();
        List<List<String>> mk = new ArrayList<List<String>>(), tk = new ArrayList<List<String>>();
        for (int i = 0; i < nums.size(); i++) if (!generico(tits.get(i))) {
            mn.add(nums.get(i));
            mk.add(tok(tits.get(i)));
        }
        for (int i = 0; i < tnums.size(); i++) if (!generico(tnoms.get(i))) {
            tn.add(tnums.get(i));
            tk.add(tok(tnoms.get(i)));
        }
        // Palabras que salen en casi todos los títulos («Mr. Bean») no sirven para distinguirlos
        Map<String, Integer> veces = new HashMap<String, Integer>();
        for (List<String> l : tk) for (String w : l) veces.put(w, (veces.containsKey(w) ? veces.get(w) : 0) + 1);
        if (tk.size() >= 5) {
            Set<String> fuera = new HashSet<String>();
            for (Map.Entry<String, Integer> e : veces.entrySet()) if (e.getValue() > tk.size() * 0.3) fuera.add(e.getKey());
            for (List<String> l : tk) l.removeAll(fuera);
            for (List<String> l : mk) l.removeAll(fuera);
        }
        List<double[]> pares = new ArrayList<double[]>();
        int mismos = 0, otros = 0;
        for (int i = 0; i < mn.size(); i++) {
            double p = 0, mejor = 0;
            for (int j = 0; j < tn.size(); j++) {
                double v = sim(mk.get(i), tk.get(j));
                boolean igual = tn.get(j).equals(mn.get(i));
                if (igual) p = v;
                else if (v > mejor) mejor = v;
                if (v >= 0.6) pares.add(new double[]{v, igual ? -1 : Math.abs((double) i / mn.size() - (double) j / tn.size()), mn.get(i), tn.get(j)});
            }
            if (p >= 0.6) mismos++;
            else if (mejor >= 0.6) otros++;
        }
        Collections.sort(pares, new Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                int c = Double.compare(b[0], a[0]);
                return c != 0 ? c : Double.compare(a[1], b[1]);
            }
        });
        Set<Integer> hay = new HashSet<Integer>(tnums), usado = new HashSet<Integer>();
        List<Integer> ns = new ArrayList<Integer>(nums);
        Collections.sort(ns);
        // 1) título idéntico, esté en el número que esté; 2) parecido, en el mismo número o tan corrido como sus vecinos; 3) parecido en cualquier puesto, solo si la numeración es claramente otra
        for (int paso = 1; paso <= 3; paso++) {
            if (paso == 3 && !(otros >= 2 && otros > mismos)) break;
            for (double[] x : pares) {
                int n = (int) x[2], t = (int) x[3];
                if (x[0] < (paso == 1 ? 0.95 : 0.6) || out.containsKey(n) || usado.contains(t)) continue;
                if (paso == 2 && t != n) {
                    Integer a = lado(ns, out, n, -1), b = lado(ns, out, n, 1);
                    if (!(a != null && a == t - n) && !(b != null && b == t - n)) continue;
                }
                out.put(n, t);
                usado.add(t);
            }
        }
        // 4) Los que no se reconocen (otra traducción) siguen a sus vecinos cuando los dos lados van corridos lo mismo; en las puntas, máximo dos
        Map<Integer, Integer> fijos = new HashMap<Integer, Integer>(out);
        for (int i = 0; i < ns.size(); i++) {
            if (fijos.containsKey(ns.get(i))) continue;
            int j = i;
            while (j < ns.size() && !fijos.containsKey(ns.get(j))) j++;
            Integer da = i > 0 ? Integer.valueOf(fijos.get(ns.get(i - 1)) - ns.get(i - 1)) : null;
            Integer db = j < ns.size() ? Integer.valueOf(fijos.get(ns.get(j)) - ns.get(j)) : null;
            Integer d = null, uno = da != null ? da : db;
            if (uno == null) d = 0;
            else if (da != null && db != null) {
                if (da.equals(db)) d = da;
                else if (da == 0 || db == 0) d = 0;
            } else if (uno == 0 || j - i <= 2) d = uno;
            for (; i < j; i++) {
                if (d == null) continue;
                int t = ns.get(i) + d;
                if (hay.contains(t) && usado.add(t)) out.put(ns.get(i), t);
            }
        }
        return out;
    }

    /** Corrimiento (número de TMDB - nuestro) del vecino ya emparejado más cercano hacia ese lado, o null. */
    private static Integer lado(List<Integer> ns, Map<Integer, Integer> out, int n, int paso) {
        for (int i = ns.indexOf(n) + paso; i >= 0 && i < ns.size(); i += paso) {
            Integer t = out.get(ns.get(i));
            if (t != null) return t - ns.get(i);
        }
        return null;
    }

    private Empareja() {
    }
}

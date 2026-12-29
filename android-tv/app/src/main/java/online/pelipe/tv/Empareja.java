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
        int otros = 0;
        for (int i = 0; i < mn.size(); i++) {
            double propio = 0, mejor = 0;
            for (int j = 0; j < tn.size(); j++) {
                double v = sim(mk.get(i), tk.get(j));
                if (tn.get(j).equals(mn.get(i))) propio = v;
                else if (v > mejor) mejor = v;
                if (v >= 0.6) pares.add(new double[]{v, Math.abs((double) i / mn.size() - (double) j / tn.size()), mn.get(i), tn.get(j)});
            }
            if (propio < 0.6 && mejor >= 0.6) otros++;
        }
        if (!(otros >= 2 && otros >= mn.size() * 0.15)) {
            for (Integer n : nums) if (tnums.contains(n)) out.put(n, n);
            return out;
        }
        Collections.sort(pares, new Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                int c = Double.compare(b[0], a[0]);
                return c != 0 ? c : Double.compare(a[1], b[1]);
            }
        });
        Set<Integer> usado = new HashSet<Integer>();
        for (double[] p : pares) {
            int n = (int) p[2], t = (int) p[3];
            if (out.containsKey(n) || usado.contains(t)) continue;
            out.put(n, t);
            usado.add(t);
        }
        // Uno sin pareja entre dos vecinos que sí la tienen y van seguidos: es el que falta en medio
        List<Integer> ns = new ArrayList<Integer>(nums);
        Collections.sort(ns);
        for (int i = 1; i + 1 < ns.size(); i++) {
            Integer a = out.get(ns.get(i - 1)), b = out.get(ns.get(i + 1));
            if (out.containsKey(ns.get(i)) || a == null || b == null || b - a != 2 || usado.contains(a + 1)) continue;
            out.put(ns.get(i), a + 1);
            usado.add(a + 1);
        }
        return out;
    }

    private Empareja() {
    }
}

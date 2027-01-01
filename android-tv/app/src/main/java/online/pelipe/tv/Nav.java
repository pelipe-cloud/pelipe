package online.pelipe.tv;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;

import org.json.JSONObject;

import java.util.List;

/** Abrir el reproductor correcto según el tipo de enlace. */
final class Nav {
    static void play(Activity a, JSONObject it, int s, int e, Repo.Srv sv) {
        if (sv == null) return;
        Intent i = new Intent(a, sv.direct ? PlayerActivity.class : WebPlayerActivity.class);
        i.putExtra("id", Repo.id(it));
        i.putExtra("s", s);
        i.putExtra("e", e);
        i.putExtra("url", sv.url);
        i.putExtra("lang", sv.lang);
        a.startActivity(i);
    }

    /** 3.21: escenas eliminadas: un video aparte. Va sin «id»: no toca el avance de la película ni cuenta como vista. */
    static void escenas(Activity a, JSONObject it) {
        String u = Repo.str(it, "escenas");
        if (!u.startsWith("http")) return;
        Intent i = new Intent(a, Repo.isDirect(u) ? PlayerActivity.class : WebPlayerActivity.class);
        i.putExtra("url", u);
        i.putExtra("titulo", Repo.titulo(it) + "   ·   Escenas eliminadas");
        a.startActivity(i);
    }

    /** 2.98: «Continuar viendo» reproduce directo (sin pasar por la ficha). Si el titulo tiene 2 o mas idiomas y aun no se eligio uno, abre la ficha para que pregunte. */
    static void continuar(Activity a, JSONObject it) {
        try {
            String g = Repo.up(a).getString("lg_" + Repo.id(it), null);
            java.util.Set<String> ls = new java.util.HashSet<String>();
            if (Repo.isSerie(it)) {
                for (Repo.Season sn : Repo.seasons(it)) for (Repo.Ep ep : sn.eps) for (Repo.Srv v : ep.srv) if (v.lang != null) ls.add(v.lang);
            } else {
                for (Repo.Srv v : Repo.servers(it)) if (v.lang != null) ls.add(v.lang);
            }
            if (ls.size() >= 2 && (g == null || !ls.contains(g))) {
                Ui.open(a, it);
                return;
            }
            if (g != null && ls.contains(g)) Repo.setLang(a, g);
            quick(a, it);
        } catch (Throwable t) {
            Ui.open(a, it);
        }
    }

    /** Reproducir ya: películas desde donde se quedó; series desde el último episodio visto o el T1 E1. */
    static void quick(Activity a, JSONObject it) {
        String lang = Repo.lang(a);
        if (!Repo.isSerie(it)) {
            Repo.Srv sv = Repo.pick(Repo.servers(it), lang);
            play(a, it, 0, 0, sv);
            return;
        }
        List<Repo.Season> ss = Repo.seasons(it);
        if (ss.isEmpty()) return;
        int s = ss.get(0).n, e = ss.get(0).eps.get(0).n;
        JSONObject p = Repo.prog(a, Repo.id(it));
        if (p != null && p.optInt("s", 0) > 0) {
            s = p.optInt("s");
            e = p.optInt("e");
        }
        Repo.Ep ep = findEp(ss, s, e);
        if (ep == null) {
            s = ss.get(0).n;
            ep = ss.get(0).eps.get(0);
            e = ep.n;
        }
        play(a, it, s, e, Repo.pick(ep.srv, lang));
    }

    static boolean hasTrailer(JSONObject it) {
        return Repo.str(it, "trailer").startsWith("http") || !Repo.tmdbKey.isEmpty();
    }

    /** Tráiler en ventana flotante dentro de la app (si no se puede, cae al método externo). */
    static void trailer(Activity a, JSONObject it) {
        Trailer.show(a, it);
    }

    /** Tráiler externo: primero la app de YouTube (en TV maneja bien el control); si no hay, el visor web. */
    static void trailerExternal(Activity a, JSONObject it) {
        String u = Repo.str(it, "trailer");
        if (!u.startsWith("http")) return;
        String yt = Repo.youtubeId(u);
        if (yt.isEmpty()) {
            Intent i = new Intent(a, WebPlayerActivity.class);
            i.putExtra("url", u);
            a.startActivity(i);
        } else openYoutube(a, yt);
    }

    static void openYoutube(Activity a, String yt) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("vnd.youtube:" + yt)));
            return;
        } catch (Exception ignored) {
        }
        Intent i = new Intent(a, WebPlayerActivity.class);
        i.putExtra("url", "https://www.youtube.com/embed/" + yt + "?autoplay=1");
        a.startActivity(i);
    }

    static Repo.Ep findEp(List<Repo.Season> ss, int s, int e) {
        for (Repo.Season x : ss) {
            if (x.n != s) continue;
            for (Repo.Ep ep : x.eps) if (ep.n == e) return ep;
        }
        return null;
    }

    /** Compartir el enlace de la película o serie (el mismo de la web, con vista previa en WhatsApp/Facebook). */
    static void share(final Activity a, JSONObject it) {
        final String url = Repo.SITE + "/p/" + android.net.Uri.encode(Repo.id(it)) + "/";
        String text = "Mira “" + Repo.titulo(it) + "” en Pelipe.online";
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, Repo.titulo(it));
        i.putExtra(Intent.EXTRA_TEXT, text + "\n" + url);
        try {
            if (i.resolveActivity(a.getPackageManager()) != null) {
                a.startActivity(Intent.createChooser(i, "Compartir"));
                return;
            }
        } catch (Exception ignored) {
        }
        // Sin app para compartir (p. ej. una TV): se copia el enlace y se muestra
        try {
            ClipboardManager cm = (ClipboardManager) a.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Pelipe", url));
        } catch (Exception ignored) {
        }
        new androidx.appcompat.app.AlertDialog.Builder(a)
                .setTitle("Enlace para compartir")
                .setMessage(url + "\n\nSe copió al portapapeles.")
                .setPositiveButton("Listo", null)
                .show();
    }
}

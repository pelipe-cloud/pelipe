package online.pelipe.tv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * "¿No encuentras tu película?": igual que en la web. Se busca el título en TMDB, se elige la correcta y la solicitud
 * llega por correo (FormSubmit) a pelipepubs@gmail.com. Máximo 5 solicitudes por día.
 */
final class Pedir {
    private static final String MAIL = "pelipepubs@gmail.com";
    private static final int MAX_DIA = 5;

    /** Botón grande para el inicio (debajo del banner). */
    static LinearLayout bar(final Activity a) {
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(Ui.margin(a), Ui.dp(a, 14), Ui.margin(a), Ui.dp(a, 6));
        row.setClipChildren(false);
        row.setClipToPadding(false);
        TextView b = Ui.button(a, "🎬  ¿No encuentras tu Película/Serie?  ¡Solicítala!", false);
        b.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                show(a);
            }
        });
        b.setTag("pedir");
        row.addView(b, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return row;
    }

    private static final class Res {
        String id = "", nombre = "", anio = "", tipo = "", poster = ""; // tipo: movie | tv | libre
        JSONObject enCat;
    }

    static void show(final Activity a) {
        final Handler h = new Handler(Looper.getMainLooper());
        final Dialog d = new Dialog(a, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        final boolean tv = Ui.tv(a);

        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(Ui.shape(Ui.BG2, 0x552EC4B6, Ui.dp(a, 1), Ui.dp(a, 18)));
        box.setPadding(Ui.dp(a, 20), Ui.dp(a, 18), Ui.dp(a, 20), Ui.dp(a, 16));

        TextView title = Ui.text(a, "Solicita tu Película/Serie", 20, 0xFFFFFFFF, true);
        box.addView(title);
        TextView sub = Ui.text(a, "Escribe el título y elige la correcta de la lista.", 13, Ui.MUTE, false);
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(a, 4);
        sp.bottomMargin = Ui.dp(a, 10);
        box.addView(sub, sp);

        final EditText q = field(a, "Ej: Matrix, Coco, Breaking Bad", InputType.TYPE_CLASS_TEXT);
        box.addView(q);

        final LinearLayout sugs = new LinearLayout(a);
        // 3.23: los resultados llevan su portada: en la TV, una tira de pósteres (izquierda/derecha); en el celular, una lista
        sugs.setOrientation(tv ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        android.widget.FrameLayout sv = tv ? new android.widget.HorizontalScrollView(a) : new ScrollView(a);
        sv.setHorizontalScrollBarEnabled(false);
        sv.addView(sugs);
        LinearLayout.LayoutParams svp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, tv ? 190 : 210));
        svp.topMargin = Ui.dp(a, 8);
        box.addView(sv, svp);

        TextView ml = Ui.text(a, "Tu correo (opcional, para avisarte cuando esté)", 12, Ui.MUTE, false);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = Ui.dp(a, 10);
        box.addView(ml, mlp);
        final EditText mail = field(a, "tucorreo@ejemplo.com", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        box.addView(mail);
        TextView nota = Ui.text(a, "Si no dejas correo, te avisamos al abrir la app cuando esté.", 11, Ui.MUTE, false);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = Ui.dp(a, 4);
        box.addView(nota, nlp);

        final TextView status = Ui.text(a, "Máximo " + MAX_DIA + " solicitudes por día. Revisamos todas.", 12, Ui.MUTE, false);
        LinearLayout.LayoutParams stp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        stp.topMargin = Ui.dp(a, 10);
        box.addView(status, stp);

        LinearLayout btns = new LinearLayout(a);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        btns.setClipChildren(false);
        final TextView send = Ui.button(a, "Enviar solicitud", true);
        send.setAlpha(0.4f);
        TextView close = Ui.button(a, "Cerrar", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
            }
        });
        btns.addView(close);
        LinearLayout.LayoutParams sbp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sbp.leftMargin = Ui.dp(a, 10);
        btns.addView(send, sbp);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bp.topMargin = Ui.dp(a, 12);
        box.addView(btns, bp);

        final List<Res> ult = new ArrayList<Res>();
        final Res[] sel = new Res[1];
        final int[] seq = {0};
        final Runnable[] pinta = new Runnable[1];

        pinta[0] = new Runnable() {
            @Override
            public void run() {
                sugs.removeAllViews();
                if (ult.isEmpty()) {
                    String t = q.getText().toString().trim();
                    if (t.length() >= 2) sugs.addView(Ui.text(a, "Sin resultados. Prueba con otro título.", 13, Ui.MUTE, false));
                    return;
                }
                final List<View> tarjetas = new ArrayList<View>();
                for (final Res r : ult) {
                    final View c = tarjeta(a, r, tv);
                    tarjetas.add(c);
                    c.setOnClickListener(new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            if (r.enCat != null) {
                                d.dismiss();
                                Ui.open(a, r.enCat);
                                return;
                            }
                            sel[0] = r;
                            send.setAlpha(1f);
                            // se marca sin volver a dibujar la lista: así el cursor no se pierde
                            for (View x : tarjetas) marcar(x, x == c);
                            status.setTextColor(Ui.MUTE);
                            status.setText("Elegiste «" + r.nombre + "». Ahora toca «Enviar solicitud».");
                        }
                    });
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(tv ? Ui.dp(a, 98) : ViewGroup.LayoutParams.MATCH_PARENT, tv ? ViewGroup.LayoutParams.MATCH_PARENT : ViewGroup.LayoutParams.WRAP_CONTENT);
                    if (tv) cp.rightMargin = Ui.dp(a, 6);
                    else cp.bottomMargin = Ui.dp(a, 4);
                    sugs.addView(c, cp);
                }
            }
        };

        final Runnable[] buscar = new Runnable[1];
        buscar[0] = new Runnable() {
            @Override
            public void run() {
                final String v = q.getText().toString().trim();
                final int mi = ++seq[0];
                if (v.length() < 2) return;
                if (Repo.tmdbKey.isEmpty()) return; // sin TMDB se envía el texto tal cual
                Repo.IO.execute(new Runnable() {
                    @Override
                    public void run() {
                        final List<Res> rs = new ArrayList<Res>();
                        String err = null;
                        try {
                            String u = "https://api.themoviedb.org/3/search/multi?api_key=" + URLEncoder.encode(Repo.tmdbKey, "UTF-8")
                                    + "&language=" + URLEncoder.encode(Repo.tmdbLang, "UTF-8") + "&include_adult=false&query=" + URLEncoder.encode(v, "UTF-8");
                            JSONArray arr = new JSONObject(Repo.http("GET", u, null, 8000)).optJSONArray("results");
                            for (int i = 0; arr != null && i < arr.length() && rs.size() < 8; i++) {
                                JSONObject o = arr.optJSONObject(i);
                                if (o == null) continue;
                                String mt = o.optString("media_type", "");
                                if (!"movie".equals(mt) && !"tv".equals(mt)) continue;
                                Res r = new Res();
                                r.id = String.valueOf(o.optLong("id"));
                                r.tipo = mt;
                                r.nombre = o.optString("title", o.optString("name", ""));
                                String f = o.optString("release_date", o.optString("first_air_date", ""));
                                r.anio = f.length() >= 4 ? f.substring(0, 4) : "";
                                r.poster = o.isNull("poster_path") ? "" : o.optString("poster_path", "");
                                r.enCat = enCatalogo(o, r);
                                rs.add(r);
                            }
                        } catch (Exception e) {
                            err = "x";
                        }
                        final String fe = err;
                        h.post(new Runnable() {
                            @Override
                            public void run() {
                                if (mi != seq[0] || !d.isShowing()) return;
                                ult.clear();
                                sel[0] = null;
                                send.setAlpha(0.4f);
                                if (fe != null) {
                                    status.setText("No se pudo buscar ahora. Escribe el título completo y envía igual.");
                                    Res r = new Res();
                                    r.id = "libre";
                                    r.tipo = "libre";
                                    r.nombre = v;
                                    sel[0] = r;
                                    send.setAlpha(1f);
                                } else {
                                    ult.addAll(rs);
                                }
                                pinta[0].run();
                            }
                        });
                    }
                });
            }
        };

        q.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int st, int c, int af) {
            }

            @Override
            public void onTextChanged(CharSequence s, int st, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable e) {
                h.removeCallbacks(buscar[0]);
                sel[0] = null;
                send.setAlpha(0.4f);
                ult.clear();
                sugs.removeAllViews();
                String v = e.toString().trim();
                if (Repo.tmdbKey.isEmpty() && v.length() >= 2) {
                    Res r = new Res();
                    r.id = "libre";
                    r.tipo = "libre";
                    r.nombre = v;
                    sel[0] = r;
                    send.setAlpha(1f);
                    return;
                }
                if (v.length() >= 2) h.postDelayed(buscar[0], 350);
            }
        });

        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final Res r = sel[0];
                if (r == null) {
                    status.setText("Elige una película de la lista.");
                    return;
                }
                final org.json.JSONObject u = usados(a);
                final String clave = Repo.norm(r.nombre) + r.anio;
                // 3.05: solo bloquea repetir si de verdad quedó guardada en Firebase; si salió solo por correo, se puede volver a enviar
                final boolean repetida = u.optString("t", "").contains("|" + clave + "|");
                if (repetida && u.optString("fb", "").contains("|" + clave + "|")) {
                    status.setText("Ya pediste esta película hoy. ¡La revisaremos pronto!");
                    return;
                }
                if (!repetida && u.optInt("n", 0) >= MAX_DIA) {
                    status.setText("Ya enviaste " + MAX_DIA + " solicitudes hoy. Vuelve mañana.");
                    return;
                }
                final String correo = mail.getText().toString().trim();
                final boolean correoOk = correo.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
                send.setAlpha(0.4f);
                send.setEnabled(false);
                status.setText("Enviando…");
                Repo.IO.execute(new Runnable() {
                    @Override
                    public void run() {
                        final String[] why = {""};
                        // 3.04: primero se guarda en Firebase (panel › Solicitudes); el correo es solo un aviso extra, o el respaldo si Firebase falla
                        final boolean guardada = guardar(a, r, correoOk ? correo : "", why);
                        final String fbWhy = why[0];
                        final int res = guardada ? ENVIADA : enviar(r, correoOk ? correo : "", why); // ENVIADA | SIN_CONFIRMAR | FALLO
                        if (!guardada) ErrLog.report(a, "solicitud-firebase", r.nombre, "", 0, fbWhy);
                        if (guardada) new Thread(new Runnable() {
                            @Override
                            public void run() {
                                enviar(r, correoOk ? correo : "", new String[]{""});
                            }
                        }).start();
                        final boolean fok = res != FALLO;
                        if (res != ENVIADA) ErrLog.report(a, "solicitud", r.nombre, "", 0, (fok ? "enviada sin confirmar: " : "no enviada: ") + why[0]);
                        h.post(new Runnable() {
                            @Override
                            public void run() {
                                send.setEnabled(true);
                                if (!d.isShowing()) return;
                                if (fok) {
                                    try {
                                        if (!repetida) {
                                            u.put("n", u.optInt("n", 0) + 1);
                                            u.put("t", u.optString("t", "") + "|" + clave + "|");
                                        }
                                        if (guardada) u.put("fb", u.optString("fb", "") + "|" + clave + "|");
                                        Repo.sp(a).edit().putString("pedidos", u.toString()).apply();
                                        Pedidos.add(a, "libre".equals(r.tipo) ? "" : r.id, r.nombre, "", r.anio, r.tipo);
                                    } catch (Exception ignored) {
                                    }
                                    sugs.removeAllViews();
                                    ult.clear();
                                    sel[0] = null;
                                    q.setText("");
                                    status.setText("✓ Solicitud enviada");
                                    status.setTextColor(0xFF49D17D);
                                    send.setAlpha(0.4f);
                                } else {
                                    send.setAlpha(1f);
                                    status.setText("No se pudo enviar la solicitud. Inténtalo de nuevo en un rato.");
                                }
                            }
                        });
                    }
                });
            }
        });

        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(box);
        d.setCancelable(true);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(0));
            int sw = a.getResources().getDisplayMetrics().widthPixels;
            int width = tv ? Math.min(sw - Ui.dp(a, 80), Ui.dp(a, 680)) : sw - Ui.dp(a, 24);
            w.setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE | WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        }
        d.show();
        q.requestFocus();
    }

    /** 3.23: un resultado con su portada. El cursor se marca con un borde por dentro del recuadro (antes crecía y se cortaba en los lados). */
    private static View tarjeta(Activity a, Res r, boolean tv) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(tv ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        c.setGravity(tv ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(a, tv ? 7 : 6);
        c.setPadding(pad, pad, pad, pad);
        c.setFocusable(true);
        c.setClickable(true);
        Ui.plain(c);

        int pw = Ui.dp(a, tv ? 84 : 44), ph = Ui.dp(a, tv ? 122 : 66);
        android.widget.FrameLayout caja = new android.widget.FrameLayout(a);
        caja.setBackground(Ui.shape(Ui.BG3, 0, 0, Ui.dp(a, 7)));
        caja.setClipToOutline(true);
        if (r.poster.startsWith("/")) {
            android.widget.ImageView iv = new android.widget.ImageView(a);
            iv.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            caja.addView(iv, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            try {
                com.bumptech.glide.Glide.with(a).load("https://image.tmdb.org/t/p/w185" + r.poster).timeout(Ui.ESPERA).override(pw, ph).centerCrop().into(iv);
            } catch (Throwable ignored) {
            }
        } else {
            TextView sin = Ui.text(a, "Sin imagen", 9, Ui.MUTE, false);
            sin.setGravity(Gravity.CENTER);
            caja.addView(sin, new android.widget.FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        TextView ok = Ui.text(a, "✓", 14, 0xFF06201D, true);
        ok.setGravity(Gravity.CENTER);
        ok.setBackground(Ui.shape(Ui.ACC2, 0, 0, Ui.dp(a, 12)));
        ok.setTag("ok");
        ok.setVisibility(View.GONE);
        android.widget.FrameLayout.LayoutParams op = new android.widget.FrameLayout.LayoutParams(Ui.dp(a, 24), Ui.dp(a, 24), Gravity.TOP | Gravity.END);
        op.topMargin = op.rightMargin = Ui.dp(a, 4);
        caja.addView(ok, op);
        c.addView(caja, new LinearLayout.LayoutParams(pw, ph));

        LinearLayout tx = new LinearLayout(a);
        tx.setOrientation(LinearLayout.VERTICAL);
        TextView n = Ui.text(a, r.nombre, tv ? 12 : 15, Ui.TX, true);
        n.setMaxLines(tv && r.enCat != null ? 1 : 2);
        n.setEllipsize(TextUtils.TruncateAt.END);
        tx.addView(n);
        TextView m = Ui.text(a, (r.anio.isEmpty() ? "" : r.anio + " · ") + ("tv".equals(r.tipo) ? "Serie" : "Película"), tv ? 11 : 13, Ui.MUTE, false);
        m.setSingleLine(true);
        tx.addView(m);
        if (r.enCat != null) {
            TextView y = Ui.text(a, tv ? "Ya está · Ver" : "Ya está en Pelipe · Ver", tv ? 11 : 13, Ui.ACC2, true);
            y.setSingleLine(true);
            tx.addView(y);
        }
        LinearLayout.LayoutParams tp = tv ? new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT) : new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        if (tv) tp.topMargin = Ui.dp(a, 4);
        else tp.leftMargin = Ui.dp(a, 12);
        c.addView(tx, tp);
        c.setContentDescription(r.nombre + " " + r.anio);
        marcar(c, false);
        return c;
    }

    private static void marcar(View c, boolean on) {
        android.content.Context x = c.getContext();
        float rad = Ui.dp(x, 11);
        c.setBackground(Ui.states(Ui.shape(0xFF2A2A3A, Ui.RING, Ui.dp(x, 3), rad), on ? Ui.shape(0x222EC4B6, 0x992EC4B6, Ui.dp(x, 1), rad) : Ui.shape(0, 0, 0, rad)));
        View ok = c.findViewWithTag("ok");
        if (ok != null) ok.setVisibility(on ? View.VISIBLE : View.GONE);
    }

    private static EditText field(Activity a, String hint, int type) {
        EditText e = new EditText(a);
        e.setHint(hint);
        e.setHintTextColor(Ui.MUTE);
        e.setTextColor(Ui.TX);
        e.setTextSize(16);
        e.setSingleLine(true);
        e.setInputType(type);
        e.setTypeface(Typeface.DEFAULT);
        e.setPadding(Ui.dp(a, 14), Ui.dp(a, 10), Ui.dp(a, 14), Ui.dp(a, 10));
        e.setBackground(Ui.states(Ui.shape(Ui.BG, Ui.RING, Ui.dp(a, 2), Ui.dp(a, 10)), Ui.shape(Ui.BG, Ui.LINE, Ui.dp(a, 1), Ui.dp(a, 10))));
        return e;
    }

    /** ¿Ya está en el catálogo? Por id de TMDB o por título + año (igual que en la web). */
    private static JSONObject enCatalogo(JSONObject tm, Res r) {
        String t = Repo.norm(tm.optString("title", tm.optString("name", "")));
        String o = Repo.norm(tm.optString("original_title", tm.optString("original_name", "")));
        for (JSONObject p : Repo.all) {
            if (!Repo.visible(p)) continue;
            if (!Repo.str(p, "tmdb").isEmpty() && Repo.str(p, "tmdb").equals(r.id)) return p;
            String pt = Repo.norm(Repo.titulo(p));
            if (pt.equals(t) || pt.equals(o)) {
                String ya = Repo.str(p, "anio");
                if (r.anio.isEmpty() || ya.isEmpty()) return p;
                try {
                    if (Math.abs(Integer.parseInt(ya) - Integer.parseInt(r.anio)) <= 1) return p;
                } catch (NumberFormatException e) {
                    return p;
                }
            }
        }
        return null;
    }

    private static JSONObject usados(Activity a) {
        String hoy = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        try {
            JSONObject o = new JSONObject(Repo.sp(a).getString("pedidos", "{}"));
            if (hoy.equals(o.optString("d", ""))) return o;
        } catch (Exception ignored) {
        }
        JSONObject n = new JSONObject();
        try {
            n.put("d", hoy);
            n.put("n", 0);
            n.put("t", "");
        } catch (Exception ignored) {
        }
        return n;
    }

    /** 3.04: guarda la solicitud en Firestore (solicitudes/{uid}_{clave}). La fecha la pone el servidor. */
    private static boolean guardar(Activity a, Res r, String correo, String[] why) {
        try {
            String tk = Likes.token(a), uid = Likes.uid(a);
            if (tk == null || uid.isEmpty()) {
                why[0] = "sin sesión de Firebase";
                return false;
            }
            boolean libre = "libre".equals(r.tipo);
            String slug = Pedidos.norm(r.nombre).replace(' ', '-');
            if (slug.length() > 80) slug = slug.substring(0, 80);
            String k = libre ? "txt-" + (slug.isEmpty() ? "x" : slug) : ("tv".equals(r.tipo) ? "tv-" : "movie-") + r.id;
            JSONObject o = new JSONObject();
            o.put("k", k);
            o.put("titulo", corta(r.nombre, 200));
            o.put("anio", r.anio);
            o.put("tipo", libre ? "libre" : ("tv".equals(r.tipo) ? "tv" : "movie"));
            o.put("tmdb", libre ? "" : r.id);
            o.put("correo", corta(correo, 120));
            o.put("origen", corta((Ui.tv(a) ? "TV" : "Celular") + " · " + android.os.Build.MODEL, 60));
            o.put("uid", uid);
            String base = "projects/" + Repo.fbProject + "/databases/(default)/documents";
            JSONObject up = new JSONObject().put("name", base + "/solicitudes/" + uid + "_" + k)
                    .put("fields", Sync.toFs(o).getJSONObject("mapValue").getJSONObject("fields"));
            JSONObject w = new JSONObject().put("update", up)
                    .put("updateTransforms", new JSONArray().put(new JSONObject().put("fieldPath", "t").put("setToServerValue", "REQUEST_TIME")));
            Repo.http("POST", "https://firestore.googleapis.com/v1/" + base + ":commit", new JSONObject().put("writes", new JSONArray().put(w)).toString(), 12000, tk);
            return true;
        } catch (Exception e) {
            why[0] = String.valueOf(e);
            return false;
        }
    }

    private static String corta(String s, int n) {
        return s == null ? "" : s.length() > n ? s.substring(0, n) : s;
    }

    private static final int FALLO = 0, ENVIADA = 1, SIN_CONFIRMAR = 2;

    /**
     * 3.02: FormSubmit a veces entrega el correo pero tarda en responder (o corta la conexión). Si la solicitud ya salió completa
     * y lo que falló fue esperar la respuesta, no es un error: se da por enviada sin confirmar.
     */
    private static int enviar(Res r, String correo, String[] why) {
        boolean salio = false;
        HttpURLConnection c = null;
        try {
            JSONObject b = new JSONObject();
            String tipo = "libre".equals(r.tipo) ? "Película o serie" : ("tv".equals(r.tipo) ? "Serie" : "Película");
            b.put("_subject", "Pelipe · Solicitud (app): " + r.nombre + (r.anio.isEmpty() ? "" : " (" + r.anio + ")"));
            b.put("_template", "table");
            b.put("_captcha", "false");
            b.put("_honey", "");
            b.put("Título", r.nombre);
            b.put("Año", r.anio.isEmpty() ? "—" : r.anio);
            b.put("Tipo", tipo);
            b.put("Enlace TMDB", "libre".equals(r.tipo) ? "(escrito a mano)" : "https://www.themoviedb.org/" + ("tv".equals(r.tipo) ? "tv" : "movie") + "/" + r.id);
            b.put("Correo para avisar", correo.isEmpty() ? "(no dejó correo)" : correo);
            b.put("Origen", "App Android");
            b.put("Fecha", new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US).format(new Date()));
            if (!correo.isEmpty()) b.put("email", correo);
            c = (HttpURLConnection) new URL("https://formsubmit.co/ajax/" + MAIL).openConnection();
            c.setConnectTimeout(10000);
            c.setReadTimeout(30000);
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            c.setRequestProperty("Content-Type", "application/json");
            c.setRequestProperty("Accept", "application/json");
            c.setRequestProperty("User-Agent", "PelipeApp/2");
            c.setRequestProperty("Origin", "https://pelipe.online");
            c.setRequestProperty("Referer", "https://pelipe.online/");
            byte[] datos = b.toString().getBytes("UTF-8");
            c.setFixedLengthStreamingMode(datos.length); // sin reenvíos automáticos: evita correos repetidos
            OutputStream os = c.getOutputStream();
            os.write(datos);
            os.close();
            salio = true;
            int code = c.getResponseCode();
            java.io.InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream();
            String s = in == null ? "" : Repo.readAll(in);
            String corto = s.replaceAll("\\s+", " ").trim();
            if (corto.length() > 160) corto = corto.substring(0, 160);
            why[0] = "HTTP " + code + " " + corto;
            if (code == 504 || code == 524) return SIN_CONFIRMAR; // recibida, pero el servidor tardó en responder
            if (code >= 400) return FALLO;
            return s.replace(" ", "").matches("(?s).*\"success\":\"?false.*") ? FALLO : ENVIADA;
        } catch (java.net.ConnectException e) {
            why[0] = String.valueOf(e);
            return FALLO;
        } catch (Exception e) {
            why[0] = String.valueOf(e);
            return salio ? SIN_CONFIRMAR : FALLO;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}

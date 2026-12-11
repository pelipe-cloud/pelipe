package online.pelipe.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Perfiles (2.63): «¿Quién está viendo?». El perfil 0 es el de siempre (se sincroniza con la cuenta). Los perfiles extra
 * (hasta 4) guardan SOLO en este equipo su propio Continuar viendo, lista y logros, y no tocan la nube.
 * El almacenamiento va por Repo.up(c): perfil 0 = archivo "pelipe"; perfil N = archivo "pelipe_pN".
 */
final class Perfiles {
    private Perfiles() {
    }

    interface Ok {
        void accept(String s);
    }

    static boolean elegido = false; // ya se eligió en esta ejecución de la app
    private static final String[] EMO = {"🦊", "🐼", "🦁", "🐸", "🦄", "🐙", "🐧", "🦖", "🐯", "🐵"};

    static int activo(Context c) {
        return Repo.sp(c).getInt("perfil_act", 0);
    }

    private static JSONArray extras(Context c) {
        try {
            return new JSONArray(Repo.sp(c).getString("perfiles", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    static int cuantos(Context c) {
        return 1 + extras(c).length();
    }

    static String nombre(Context c, int id) {
        if (id == 0) {
            String n = Sync.nick(c);
            return n.isEmpty() ? "Principal" : n;
        }
        JSONArray a = extras(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) return a.optJSONObject(i).optString("n");
        return "Perfil";
    }

    static String emoji(Context c, int id) {
        if (id == 0) return Sync.avatar(c);
        JSONArray a = extras(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) return a.optJSONObject(i).optString("e");
        return "🙂";
    }

    private static void guardar(Context c, JSONArray a) {
        Repo.sp(c).edit().putString("perfiles", a.toString()).apply();
    }

    private static void crear(Context c, String n) {
        try {
            JSONArray a = extras(c);
            int max = 0;
            for (int i = 0; i < a.length(); i++) max = Math.max(max, a.optJSONObject(i).optInt("id"));
            a.put(new JSONObject().put("id", max + 1).put("n", n).put("e", EMO[a.length() % EMO.length]));
            guardar(c, a);
        } catch (Exception ignored) {
        }
    }

    private static void borrar(Context c, int id) {
        try {
            JSONArray a = extras(c), b = new JSONArray();
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") != id) b.put(a.get(i));
            guardar(c, b);
            c.getApplicationContext().getSharedPreferences("pelipe_p" + id, Context.MODE_PRIVATE).edit().clear().apply();
            if (activo(c) == id) Repo.sp(c).edit().putInt("perfil_act", 0).apply();
        } catch (Exception ignored) {
        }
    }

    private static void renombrar(Context c, int id, String n) {
        try {
            JSONArray a = extras(c);
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) a.optJSONObject(i).put("n", n);
            guardar(c, a);
        } catch (Exception ignored) {
        }
    }

    private static void pedirNombre(final Activity a, String ini, final String titulo, final Ok ok) {
        final EditText et = new EditText(a);
        et.setText(ini);
        et.setHint("Nombre");
        et.setSingleLine(true);
        et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(14)});
        et.setSelection(et.getText().length());
        LinearLayout w = new LinearLayout(a);
        w.setPadding(Ui.dp(a, 20), Ui.dp(a, 8), Ui.dp(a, 20), 0);
        w.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(titulo).setView(w)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        String n = et.getText().toString().trim();
                        if (!n.isEmpty()) ok.accept(n);
                    }
                }).setNegativeButton("Cancelar", null).show();
    }

    /** Pantalla «¿Quién está viendo?». alFinal se ejecuta después de elegir (en el arranque: construir la app; desde Cuenta: recrearla). */
    static void elegir(final Activity a, final boolean obligatorio, final boolean editar, final Runnable alFinal) {
        final Dialog d = new Dialog(a, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setCancelable(!obligatorio);
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Ui.BG);
        TextView t = Ui.text(a, editar ? "Administrar perfiles" : "¿Quién está viendo?", 30, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        root.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        row.setClipChildren(false);
        row.setPadding(0, Ui.dp(a, 30), 0, Ui.dp(a, 30));
        final JSONArray ex = extras(a);
        int n = 1 + ex.length();
        for (int i = 0; i < n; i++) {
            final int id = i == 0 ? 0 : ex.optJSONObject(i - 1).optInt("id");
            row.addView(tile(a, emoji(a, id), nombre(a, id) + (editar && id != 0 ? " ✎" : ""), id == activo(a), new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (editar) {
                        if (id == 0) return;
                        opciones(a, id, d, alFinal);
                        return;
                    }
                    Repo.sp(a).edit().putInt("perfil_act", id).apply();
                    elegido = true;
                    d.dismiss();
                    if (alFinal != null) alFinal.run();
                }
            }));
        }
        if (ex.length() < 4) {
            row.addView(tile(a, "＋", "Agregar", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pedirNombre(a, "", "Nuevo perfil", new Ok() {
                        @Override
                        public void accept(String nm) {
                            crear(a, nm);
                            d.dismiss();
                            elegir(a, obligatorio, editar, alFinal);
                        }
                    });
                }
            }));
        }
        root.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!editar && ex.length() > 0) {
            TextView ad = Ui.button(a, "Administrar perfiles", false);
            ad.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    elegir(a, obligatorio, true, alFinal);
                }
            });
            root.addView(ad, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        } else if (editar) {
            TextView ok = Ui.button(a, "Listo", true);
            ok.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    d.dismiss();
                    elegir(a, obligatorio, false, alFinal);
                }
            });
            root.addView(ok, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        if (!obligatorio) {
            TextView note = Ui.text(a, "Los perfiles extra guardan su lista, progreso y logros solo en este equipo.", 13, Ui.MUTE, false);
            note.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            np.topMargin = Ui.dp(a, 16);
            root.addView(note, np);
        }
        d.setContentView(root);
        d.show();
        if (d.getWindow() != null) d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
    }

    private static void opciones(final Activity a, final int id, final Dialog d, final Runnable alFinal) {
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(nombre(a, id))
                .setItems(new String[]{"Cambiar nombre", "Eliminar perfil"}, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface di, int which) {
                        if (which == 0) {
                            pedirNombre(a, nombre(a, id), "Nombre del perfil", new Ok() {
                                @Override
                                public void accept(String nm) {
                                    renombrar(a, id, nm);
                                    d.dismiss();
                                    elegir(a, false, true, alFinal);
                                }
                            });
                        } else {
                            borrar(a, id);
                            d.dismiss();
                            elegir(a, false, true, alFinal);
                        }
                    }
                }).show();
    }

    private static View tile(Activity a, String emo, String name, boolean sel, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
        c.setFocusable(true);
        c.setClickable(true);
        TextView e = new TextView(a);
        e.setText(emo);
        e.setTextSize(44);
        e.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF2A2A3A);
        g.setStroke(Ui.dp(a, sel ? 3 : 1), sel ? Ui.RING : Ui.LINE);
        e.setBackground(g);
        c.addView(e, new LinearLayout.LayoutParams(Ui.dp(a, 110), Ui.dp(a, 110)));
        TextView t = Ui.text(a, name, 16, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(a, 8);
        c.addView(t, tp);
        c.setOnClickListener(l);
        Ui.pop(c, 1.12f, Ui.dp(a, 4));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cp.leftMargin = Ui.dp(a, 10);
        cp.rightMargin = Ui.dp(a, 10);
        c.setLayoutParams(cp);
        return c;
    }
}

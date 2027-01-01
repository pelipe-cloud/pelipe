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

    /** Tras cambiar de perfil: arranca la app desde cero con los datos del perfil nuevo. */
    static Runnable reiniciar(final Activity a) {
        return new Runnable() {
            @Override
            public void run() {
                android.content.Intent i = new android.content.Intent(a, MainActivity.class);
                i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK | android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK);
                a.startActivity(i);
                a.finish();
            }
        };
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

    /** 2.90: ¿el perfil es infantil? (solo los perfiles extra pueden serlo). */
    static boolean ninos(Context c, int id) {
        if (id == 0) return false;
        JSONArray a = extras(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) return a.optJSONObject(i).optBoolean("k", false);
        return false;
    }

    private static void ponerNinos(Context c, int id, boolean k) {
        try {
            JSONArray a = extras(c);
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) a.optJSONObject(i).put("k", k);
            guardar(c, a);
        } catch (Exception ignored) {
        }
    }

    static int cuantos(Context c) {
        return 1 + extras(c).length();
    }

    static String nombre(Context c, int id) {
        if (id == 0) {
            String n = Sync.display(c);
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

    /** PIN de 4 dígitos del perfil ("" = sin PIN). El principal lo guarda en pin0. */
    static String pin(Context c, int id) {
        if (id == 0) return Repo.sp(c).getString("pin0", "");
        JSONArray a = extras(c);
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) return a.optJSONObject(i).optString("pin");
        return "";
    }

    private static void ponerPin(Context c, int id, String pin) {
        if (id == 0) {
            Repo.sp(c).edit().putString("pin0", pin).apply();
            return;
        }
        try {
            JSONArray a = extras(c);
            for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optInt("id") == id) a.optJSONObject(i).put("pin", pin);
            guardar(c, a);
        } catch (Exception ignored) {
        }
    }

    private static void guardar(Context c, JSONArray a) {
        Repo.sp(c).edit().putString("perfiles", a.toString()).apply();
    }

    private static void crear(Context c, String n, boolean k) {
        try {
            JSONArray a = extras(c);
            int max = 0;
            for (int i = 0; i < a.length(); i++) max = Math.max(max, a.optJSONObject(i).optInt("id"));
            a.put(new JSONObject().put("id", max + 1).put("n", n).put("e", EMO[a.length() % EMO.length]).put("k", k));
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

    private interface Si {
        void ok();
    }

    /** Pide un PIN de 4 dígitos. Con "confirmar" verifica que coincida con el dado; sin él, lo captura y lo entrega. */
    private static void pedirPin(final Activity a, String titulo, final String esperado, final Ok capturado, final Si bien) {
        final EditText et = new EditText(a);
        et.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        et.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(4)});
        et.setHint("4 dígitos");
        et.setGravity(Gravity.CENTER);
        et.setTextSize(24);
        LinearLayout w = new LinearLayout(a);
        w.setPadding(Ui.dp(a, 30), Ui.dp(a, 8), Ui.dp(a, 30), 0);
        w.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(titulo).setView(w)
                .setPositiveButton("Aceptar", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int i) {
                        String v = et.getText().toString().trim();
                        if (esperado != null) {
                            if (v.equals(esperado)) {
                                if (bien != null) bien.ok();
                            } else {
                                android.widget.Toast.makeText(a, "PIN incorrecto", android.widget.Toast.LENGTH_SHORT).show();
                            }
                        } else if (v.length() == 4 && capturado != null) {
                            capturado.accept(v);
                        } else {
                            android.widget.Toast.makeText(a, "Escribe 4 dígitos", android.widget.Toast.LENGTH_SHORT).show();
                        }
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
        TextView t = Ui.text(a, editar ? "Administrar perfiles" : "¿Quién está viendo?", 30, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        root.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        Filas row = new Filas(a); // 3.15: en el celular pasan a la línea de abajo en vez de aplastarse
        row.setClipChildren(false);
        row.setPadding(0, Ui.dp(a, 30), 0, Ui.dp(a, 30));
        final JSONArray ex = extras(a);
        int n = 1 + ex.length();
        for (int i = 0; i < n; i++) {
            final int id = i == 0 ? 0 : ex.optJSONObject(i - 1).optInt("id");
            row.addView(tile(a, emoji(a, id), nombre(a, id) + (ninos(a, id) ? " · niños" : "") + (pin(a, id).isEmpty() ? "" : " · PIN") + (editar ? " ✎" : ""), id == activo(a), id == activo(a) ? Logros.marco(a) : 0, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (editar) {
                        opciones(a, id, d, alFinal);
                        return;
                    }
                    final Si entrar = new Si() {
                        @Override
                        public void ok() {
                            Repo.sp(a).edit().putInt("perfil_act", id).apply();
                            Repo.modoNinos = ninos(a, id);
                            elegido = true;
                            d.dismiss();
                            if (alFinal != null) alFinal.run();
                        }
                    };
                    final String pn = pin(a, id);
                    final Si paso = new Si() {
                        @Override
                        public void ok() {
                            if (pn.isEmpty() || id == activo(a) && elegido) entrar.ok();
                            else pedirPin(a, "PIN de " + nombre(a, id), pn, null, entrar);
                        }
                    };
                    // 2.90: para salir de un perfil infantil hace falta el PIN del perfil principal (si lo tiene)
                    String p0 = pin(a, 0);
                    if (ninos(a, activo(a)) && id != activo(a) && !p0.isEmpty()) pedirPin(a, "PIN del perfil principal", p0, null, paso);
                    else paso.ok();
                }
            }));
        }
        final boolean cuenta = Sync.linked(a); // 3.15: para crear perfiles hay que entrar con la cuenta
        if (cuenta && ex.length() < 4) {
            row.addView(tile(a, "＋", "Agregar", false, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pedirAdmin(a, new Si() {
                        @Override
                        public void ok() {
                            pedirNombre(a, "", "Nuevo perfil", new Ok() {
                                @Override
                                public void accept(final String nm) {
                                    new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle("¿Perfil infantil?")
                                            .setMessage("El perfil infantil solo muestra títulos aptos para menores (animación, familia) y no deja pedir títulos. Para salir de él hace falta el PIN del perfil principal.")
                                            .setPositiveButton("Sí, infantil", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface di, int w) {
                                                    crear(a, nm, true);
                                                    if (pin(a, 0).isEmpty()) android.widget.Toast.makeText(a, "Pon un PIN al perfil principal (Administrar perfiles) para que no puedan salir del perfil infantil", android.widget.Toast.LENGTH_LONG).show();
                                                    d.dismiss();
                                                    elegir(a, obligatorio, editar, alFinal);
                                                }
                                            }).setNegativeButton("No, normal", new DialogInterface.OnClickListener() {
                                                @Override
                                                public void onClick(DialogInterface di, int w) {
                                                    crear(a, nm, false);
                                                    d.dismiss();
                                                    elegir(a, obligatorio, editar, alFinal);
                                                }
                                            }).show();
                                }
                            });
                        }
                    });
                }
            }));
        }
        root.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (!cuenta && ex.length() < 4) {
            boolean boton = !obligatorio && !ninos(a, activo(a)); // al abrir la app todavía no hay nada detrás: solo el aviso
            TextView av = Ui.text(a, "Entra con tu cuenta para crear otros perfiles, incluido el infantil." + (boton ? "" : " Lo haces después, en «Cuenta»."), 15, 0xFFD6D6E2, false);
            av.setGravity(Gravity.CENTER);
            av.setPadding(Ui.dp(a, 24), 0, Ui.dp(a, 24), 0);
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            ap.bottomMargin = Ui.dp(a, 14);
            root.addView(av, ap);
            if (boton) {
                TextView en = Ui.button(a, "Entrar con mi cuenta", true);
                en.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        d.dismiss();
                        Cuenta.show(a);
                    }
                });
                LinearLayout.LayoutParams ep = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                ep.bottomMargin = Ui.dp(a, 14);
                root.addView(en, ep);
            }
        }
        if (!editar && ex.length() > 0) {
            TextView ad = Ui.button(a, "Administrar perfiles", false);
            ad.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pedirAdmin(a, new Si() {
                        @Override
                        public void ok() {
                            d.dismiss();
                            elegir(a, obligatorio, true, alFinal);
                        }
                    });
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
            note.setPadding(Ui.dp(a, 24), 0, Ui.dp(a, 24), 0);
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            np.topMargin = Ui.dp(a, 16);
            root.addView(note, np);
        }
        android.widget.ScrollView sc = new android.widget.ScrollView(a); // con varios perfiles en un celular acostado no cabe todo
        sc.setFillViewport(true);
        sc.setBackground(Ui.fondo()); // 3.21: el mismo fondo turquesa del inicio
        root.setPadding(0, Ui.dp(a, 20), 0, Ui.dp(a, 20));
        sc.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        d.setContentView(sc);
        d.show();
        if (d.getWindow() != null) d.getWindow().setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT);
        if (row.getChildCount() > 0) row.getChildAt(0).requestFocus();
    }

    /** 2.83: acciones de administrador (administrar, agregar, renombrar): piden el PIN del perfil principal si lo tiene (salvo que ya se entró con él). */
    private static void pedirAdmin(Activity a, Si ok) {
        String p0 = pin(a, 0);
        if (p0.isEmpty() || (activo(a) == 0 && elegido)) ok.ok();
        else pedirPin(a, "PIN del perfil principal", p0, null, ok);
    }

    private static void opciones(final Activity a, final int id, final Dialog d, final Runnable alFinal) {
        final boolean tienePin = !pin(a, id).isEmpty();
        final String[] ops = id == 0
                ? new String[]{tienePin ? "Quitar PIN" : "Poner PIN"}
                : new String[]{"Cambiar nombre", tienePin ? "Quitar PIN" : "Poner PIN", ninos(a, id) ? "Quitar modo infantil" : "Activar modo infantil", "Eliminar perfil"};
        new AlertDialog.Builder(a, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(nombre(a, id))
                .setItems(ops, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface di, int which) {
                        String op = ops[which];
                        if (op.equals("Cambiar nombre")) {
                            pedirAdmin(a, new Si() {
                                @Override
                                public void ok() {
                                    pedirNombre(a, nombre(a, id), "Nombre del perfil", new Ok() {
                                        @Override
                                        public void accept(String nm) {
                                            renombrar(a, id, nm);
                                            d.dismiss();
                                            elegir(a, false, true, alFinal);
                                        }
                                    });
                                }
                            });
                        } else if (op.equals("Activar modo infantil") || op.equals("Quitar modo infantil")) {
                            final boolean activar = op.equals("Activar modo infantil");
                            pedirAdmin(a, new Si() {
                                @Override
                                public void ok() {
                                    ponerNinos(a, id, activar);
                                    if (id == activo(a)) Repo.modoNinos = activar;
                                    d.dismiss();
                                    elegir(a, false, true, alFinal);
                                }
                            });
                        } else if (op.equals("Poner PIN")) {
                            pedirPin(a, "Nuevo PIN de " + nombre(a, id), null, new Ok() {
                                @Override
                                public void accept(String v) {
                                    ponerPin(a, id, v);
                                    d.dismiss();
                                    elegir(a, false, true, alFinal);
                                }
                            }, null);
                        } else if (op.equals("Quitar PIN")) {
                            pedirPin(a, "PIN actual de " + nombre(a, id), pin(a, id), null, new Si() {
                                @Override
                                public void ok() {
                                    ponerPin(a, id, "");
                                    d.dismiss();
                                    elegir(a, false, true, alFinal);
                                }
                            });
                        } else {
                            Si borrarYa = new Si() {
                                @Override
                                public void ok() {
                                    borrar(a, id);
                                    d.dismiss();
                                    elegir(a, false, true, alFinal);
                                }
                            };
                            if (tienePin) pedirPin(a, "PIN de " + nombre(a, id), pin(a, id), null, borrarYa);
                            else borrarYa.ok();
                        }
                    }
                }).show();
    }

    private static View tile(Activity a, String emo, String name, boolean sel, View.OnClickListener l) {
        return tile(a, emo, name, sel, 0, l);
    }

    /** 2.90: marco = color del marco por nivel del animalito (0 = sin marco); se dibuja un aro doble como en Logros. */
    private static View tile(Activity a, String emo, String name, boolean sel, int marco, View.OnClickListener l) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.setPadding(Ui.dp(a, 16), Ui.dp(a, 12), Ui.dp(a, 16), Ui.dp(a, 12));
        c.setFocusable(true);
        c.setClickable(true);
        final AvatarView animal = "＋".equals(emo) ? null : new AvatarView(a, 110, 44); // 3.13: el animalito se mueve y el marco queda quieto, como en el menú
        final View e;
        if (animal != null) {
            animal.setEmoji(emo);
            e = animal;
        } else { // 3.15: la cruz de «Agregar» no se mueve
            TextView mas = Ui.text(a, emo, 44, 0xFFC9C9D6, false);
            mas.setGravity(Gravity.CENTER);
            mas.setIncludeFontPadding(false);
            e = mas;
        }
        e.setFocusable(false);
        e.setClickable(false);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(0xFF2A2A3A);
        g.setStroke(Ui.dp(a, marco != 0 ? 4 : (sel ? 3 : 1)), marco != 0 ? marco : (sel ? Ui.RING : Ui.LINE));
        e.setBackground(g);
        c.addView(e, new LinearLayout.LayoutParams(Ui.dp(a, 110), Ui.dp(a, 110)));
        TextView t = Ui.text(a, name, 16, 0xFFFFFFFF, true);
        t.setGravity(Gravity.CENTER);
        t.setMaxWidth(Ui.dp(a, 122)); // un nombre largo baja de línea y no ensancha la casilla
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tp.topMargin = Ui.dp(a, 8);
        c.addView(t, tp);
        c.setOnClickListener(l);
        final GradientDrawable halo = new GradientDrawable();
        halo.setShape(GradientDrawable.RECTANGLE);
        halo.setCornerRadius(Ui.dp(a, 18));
        halo.setColor(0x00FFFFFF);
        halo.setStroke(Ui.dp(a, 2), 0x00FFFFFF);
        Ui.plain(c); // 3.13: sin zoom al enfocar (movía el marco); se ilumina el fondo y salta el animalito
        c.setBackground(halo);
        c.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean f) {
                if (f && animal != null) animal.play();
                halo.setColor(f ? 0x33FFFFFF : 0x00FFFFFF);          // sombreado claro detrás del perfil enfocado
                halo.setStroke(Ui.dp(v.getContext(), 2), f ? Ui.RING : 0x00FFFFFF);
            }
        });
        return c;
    }

    /** 3.15: casillas del mismo ancho, centradas, que pasan a la línea siguiente cuando no caben. */
    private static final class Filas extends ViewGroup {
        private final int ancho, hueco;
        private int porFila = 1;

        Filas(Context c) {
            super(c);
            ancho = Ui.dp(c, 154);
            hueco = Ui.dp(c, 6);
        }

        /** Alto de la línea que empieza en i. */
        private int alto(int i) {
            int h = 0;
            for (int k = i; k < Math.min(getChildCount(), i + porFila); k++) h = Math.max(h, getChildAt(k).getMeasuredHeight());
            return h;
        }

        @Override
        protected void onMeasure(int w, int h) {
            int total = MeasureSpec.getSize(w), n = getChildCount();
            porFila = Math.max(1, Math.min(Math.max(1, n), (total + hueco) / (ancho + hueco)));
            for (int i = 0; i < n; i++) getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.min(ancho, total), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
            int y = getPaddingTop() + getPaddingBottom();
            for (int i = 0; i < n; i += porFila) y += alto(i) + (i > 0 ? hueco : 0);
            setMeasuredDimension(total, y);
        }

        @Override
        protected void onLayout(boolean ch, int l, int t, int r, int b) {
            int n = getChildCount(), y = getPaddingTop();
            for (int i = 0; i < n; i += porFila) {
                int m = Math.min(porFila, n - i), x = (r - l - m * ancho - (m - 1) * hueco) / 2;
                for (int k = 0; k < m; k++) {
                    View v = getChildAt(i + k);
                    v.layout(x, y, x + v.getMeasuredWidth(), y + v.getMeasuredHeight());
                    x += ancho + hueco;
                }
                y += alto(i) + hueco;
            }
        }
    }
}

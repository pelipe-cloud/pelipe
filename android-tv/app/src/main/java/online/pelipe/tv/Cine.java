package online.pelipe.tv;

import android.content.Context;

/**
 * 3.14: avatares de cine. 13 dibujos propios que se mueven y solo se consiguen con un logro (los mismos de la web, cine.js).
 * En la cuenta se guarda el emoji, como con los animalitos: una versión anterior de la app muestra ese emoji.
 * Animación: assets/cine/CLAVE.json (Lottie); imagen fija: drawable-nodpi/cine_CLAVE.webp.
 */
final class Cine {
    private Cine() {
    }

    /** {emoji, clave, nombre, id del logro} */
    static final String[][] L = {
            {"🎬", "perrito", "Perrito director", "h5"},
            {"⚓", "loro", "Loro pirata", "h10"},
            {"🌵", "cactus", "Cactus vaquero", "s14"},
            {"🔍", "koala", "Koala detective", "h25"},
            {"🌋", "dino", "Dino explorador", "h50"},
            {"🤖", "robot", "Robot curioso", "s30"},
            {"🏄", "tiburon", "Tiburón surfista", "h100"},
            {"🧛", "murcielago", "Murciélago vampiro", "n240"},
            {"🧙", "rana", "Rana maga", "h200"},
            {"🚀", "capibara", "Capibara astronauta", "h300"},
            {"🏺", "gato", "Gato momia", "s100"},
            {"🦸", "pollito", "Pollito héroe", "h500"},
            {"👻", "fantasma", "Fantasma cinéfilo", "n1200"}};
    private static final int[] R0 = {R.drawable.cine_perrito, R.drawable.cine_loro, R.drawable.cine_cactus, R.drawable.cine_koala, R.drawable.cine_dino, R.drawable.cine_robot, R.drawable.cine_tiburon, R.drawable.cine_murcielago, R.drawable.cine_rana, R.drawable.cine_capibara, R.drawable.cine_gato, R.drawable.cine_pollito, R.drawable.cine_fantasma};

    private static int i(String e) {
        for (int i = 0; i < L.length; i++) if (L[i][0].equals(e)) return i;
        return -1;
    }

    static boolean es(String e) {
        return i(e) >= 0;
    }

    static String json(String e) {
        return "cine/" + L[i(e)][1] + ".json";
    }

    /** El dibujo quieto, para ponerlo en un texto. */
    static CharSequence fijo(Context c, String e, int dps) {
        android.graphics.drawable.Drawable d = c.getResources().getDrawable(R0[i(e)]);
        int px = Ui.dp(c, dps);
        d.setBounds(0, 0, px, px);
        android.text.SpannableString s = new android.text.SpannableString("i");
        s.setSpan(new android.text.style.ImageSpan(d, android.text.style.ImageSpan.ALIGN_BOTTOM), 0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return s;
    }
}

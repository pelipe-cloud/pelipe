package online.pelipe.tv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import androidx.appcompat.app.AppCompatActivity;

import org.json.JSONObject;

/**
 * 3.05 (celular): «Ver juntos». La sala es la misma de la web (sala.js), así pueden verla juntos quienes estén en la app, en Safari o en un PC.
 */
public class SalaActivity extends AppCompatActivity {
    private WebView web;
    private FrameLayout root;
    private View custom;
    private WebChromeClient.CustomViewCallback customCb;

    static void abrir(Activity a, JSONObject it, int s, int e) {
        String u = Repo.SITE + "/#/ver/" + Uri.encode(Repo.id(it)) + "?juntos=1" + (s > 0 && e > 0 ? "&t=" + s + "&e=" + e : "");
        int pf = Perfiles.activo(a); // nombre y animalito del perfil que está usando la app
        String nick = Perfiles.nombre(a, pf);
        if (nick != null && !nick.isEmpty() && !"Principal".equals(nick)) u += "&nom=" + Uri.encode(nick);
        u += "&av=" + Uri.encode(Perfiles.emoji(a, pf));
        a.startActivity(new Intent(a, SalaActivity.class).putExtra("url", u));
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String url = getIntent().getStringExtra("url");
        if (url == null || !url.startsWith(Repo.SITE)) {
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);
        web = new WebView(this);
        web.setBackgroundColor(Ui.BG);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUserAgentString(s.getUserAgentString() + " PelipeApp");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                if (!r.isForMainFrame()) return false;
                String h = r.getUrl().getHost(), mio = Uri.parse(Repo.SITE).getHost();
                if (h != null && h.equals(mio)) return false;
                try { // WhatsApp y demás se abren afuera
                    startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl()));
                } catch (Throwable ignored) {
                }
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onShowCustomView(View view, CustomViewCallback cb) {
                if (custom != null) {
                    cb.onCustomViewHidden();
                    return;
                }
                custom = view;
                customCb = cb;
                web.setVisibility(View.GONE);
                root.setFitsSystemWindows(false);
                root.setPadding(0, 0, 0, 0);
                root.addView(view, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
                Ui.immersive(SalaActivity.this);
            }

            @Override
            public void onHideCustomView() {
                salirPantalla();
            }
        });
        root.addView(web, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        web.addJavascriptInterface(new Puente(), "PelipeSala");
        web.loadUrl(url);
    }

    /** Lo que se ve en la sala también queda en «Continuar viendo» de la app (lo avisa app.js). */
    private final class Puente {
        @android.webkit.JavascriptInterface
        public void progreso(final String id, final int t, final int d, final int s, final int e) {
            Repo.MAIN.post(new Runnable() {
                @Override
                public void run() {
                    if (id == null || t < 3 || d < 60 || t > d || Repo.byId(id) == null) return;
                    if (d - t < 45) return; // ya en los créditos: se deja como estaba
                    Repo.putProg(SalaActivity.this, id, t, d, s, e);
                    if (s > 0 && e > 0) Repo.putEpProg(SalaActivity.this, id, s, e, t, d);
                }
            });
        }
    }

    private void salirPantalla() {
        if (custom == null) return;
        root.removeView(custom);
        custom = null;
        web.setVisibility(View.VISIBLE);
        setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        root.setFitsSystemWindows(true);
        root.requestApplyInsets();
        if (customCb != null) customCb.onCustomViewHidden();
        customCb = null;
    }

    @Override
    public void onBackPressed() {
        if (custom != null) salirPantalla();
        else finish(); // salir de aquí es salir de la sala
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.loadUrl("about:blank");
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}

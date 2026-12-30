package online.pelipe.tv;

import android.content.Context;

import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.datasource.HttpDataSource;
import androidx.media3.datasource.TransferListener;
import androidx.media3.datasource.cronet.CronetDataSource;

import com.google.android.gms.net.CronetProviderInstaller;
import com.google.android.gms.tasks.OnSuccessListener;

import org.chromium.net.CronetEngine;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 3.12: con qué se descarga el video. Cronet es el mismo motor de red de Chrome (HTTP/2 y HTTP/3); lo ponen los servicios de Google del equipo.
 * Si no está (Fire TV, por ejemplo) o ya falló en este equipo, se usa la descarga de siempre.
 */
final class Red {
    private static volatile CronetEngine motor;
    private static final ExecutorService HILOS = Executors.newFixedThreadPool(2);

    /** Al abrir la app: deja listo el motor. Si algo falla no pasa nada: queda la descarga de siempre. */
    static void preparar(final Context c0) {
        final Context c = c0.getApplicationContext();
        try {
            CronetProviderInstaller.installProvider(c).addOnSuccessListener(new OnSuccessListener<Void>() {
                @Override
                public void onSuccess(Void v) {
                    HILOS.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                if (motor == null) motor = new CronetEngine.Builder(c).enableHttp2(true).enableQuic(true).addQuicHint("media.pelipe.online", 443, 443).build();
                            } catch (Throwable ignored) {
                            }
                        }
                    });
                }
            });
        } catch (Throwable ignored) {
        }
    }

    static boolean esCronet(Context c) {
        return motor != null && Repo.sp(c).getLong("red_simple_hasta", 0) < System.currentTimeMillis();
    }

    /** El motor nuevo dio problemas en este equipo: dos días con la descarga de siempre. */
    static void evitar(Context c) {
        Repo.sp(c).edit().putLong("red_simple_hasta", System.currentTimeMillis() + 2 * 86400000L).apply();
    }

    static HttpDataSource.Factory fabrica(boolean cronet, TransferListener oido) {
        CronetEngine m = motor;
        if (cronet && m != null) {
            return new CronetDataSource.Factory(m, HILOS)
                    .setUserAgent("PelipeApp/2")
                    .setTransferListener(oido)
                    .setConnectionTimeoutMs(15000)
                    .setReadTimeoutMs(8000);
        }
        return new DefaultHttpDataSource.Factory()
                .setUserAgent("PelipeApp/2")
                .setTransferListener(oido)
                .setConnectTimeoutMs(15000)
                .setReadTimeoutMs(8000) // una conexión muerta (tras una pausa larga) se detecta rápido
                .setAllowCrossProtocolRedirects(true);
    }

    private Red() {
    }
}

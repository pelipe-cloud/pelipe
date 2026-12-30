package online.pelipe.tv;

import android.app.Application;

/** 2.78: el registro de cierres se instala al crearse el proceso (antes solo al abrir la pantalla de inicio, y un cierre en la ficha o el reproductor tras reiniciar la app no quedaba anotado). */
public class PelipeApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        try {
            ErrLog.install(this);
        } catch (Throwable ignored) {
        }
        Red.preparar(this);
        try {
            Repo.modoNinos = Perfiles.ninos(this, Perfiles.activo(this)); // 2.90: perfil infantil activo desde el arranque
        } catch (Throwable ignored) {
        }
    }
}

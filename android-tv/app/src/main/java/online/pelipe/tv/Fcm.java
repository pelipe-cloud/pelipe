package online.pelipe.tv;

import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import org.json.JSONObject;

import java.util.Map;

/**
 * Avisos push de contenido nuevo (2.65). Mensajes de solo datos {id, titulo} al tema "novedades" (los manda la Cloud Function
 * de functions/index.js al publicarse una película o serie). Si no hay google-services.json, Firebase no se inicia y todo esto
 * queda inactivo sin romper nada (el aviso periódico de Novedades.java sigue funcionando).
 */
public class Fcm extends FirebaseMessagingService {
    /** Suscribe este celular al tema (no en TV). Seguro de llamar siempre. */
    static void suscribir(android.content.Context c) {
        try {
            if (c.getPackageManager().hasSystemFeature("android.software.leanback")) return;
            FirebaseMessaging.getInstance().subscribeToTopic("novedades");
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onMessageReceived(RemoteMessage m) {
        try {
            Map<String, String> d = m.getData();
            String id = d.get("id");
            if (id == null || id.isEmpty()) return;
            JSONObject o = new JSONObject().put("id", id).put("titulo", d.get("titulo") == null ? "Nuevo título" : d.get("titulo")).put("img", d.get("img") == null ? "" : d.get("img"));
            Novedades.avisarPush(getApplicationContext(), o);
        } catch (Throwable ignored) {
        }
    }
}

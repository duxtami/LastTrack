package org.osmlocal.plans;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Le fichier (GPX, KML, GeoJSON) qu'une autre application vient d'ouvrir avec
 * MY OSM (`app/src/services/geoFile.ts`).
 *
 * `MainActivity` en lance la lecture à l'arrivée de l'intention — la
 * permission accordée par l'expéditeur ne vaut que pour elle — et la page,
 * prévenue par l'adresse `myosm-file:`, vient prendre le texte. Un seul fichier
 * en attente : le suivant remplace le précédent, et `take` le vide.
 */
@CapacitorPlugin(name = "IncomingFile")
public class IncomingFilePlugin extends Plugin {

    /** Au-delà, le fichier n'est pas lu (`GEO_FILE_MAX_CHARS` côté page). */
    static final int MAX_FILE_BYTES = 20_000_000;

    /** Un seul fil : la réponse à `take` passe donc **après** la lecture qu'elle attend. */
    private static final ExecutorService READER = Executors.newSingleThreadExecutor();

    private static String pendingName;
    private static Future<String> pendingText;

    static synchronized void hold(String name, Callable<String> read) {
        pendingName = name;
        pendingText = READER.submit(read);
    }

    /** Le texte du fichier ; `null` s'il dépasse `maxBytes`. */
    static String text(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) {
            bytes.write(buffer, 0, read);
            if (bytes.size() > maxBytes) return null;
        }
        return bytes.toString("UTF-8");
    }

    @PluginMethod
    public void take(PluginCall call) {
        final String name;
        final Future<String> reading;
        synchronized (IncomingFilePlugin.class) {
            name = pendingName;
            reading = pendingText;
            pendingName = null;
            pendingText = null;
        }
        READER.execute(() -> {
            JSObject result = new JSObject();
            try {
                String text = reading == null ? null : reading.get();
                if (text != null) {
                    result.put("name", name);
                    result.put("text", text);
                }
            } catch (Exception unreadable) {
                // Illisible ou refusé : réponse vide, la page n'ouvre rien.
            }
            call.resolve(result);
        });
    }
}

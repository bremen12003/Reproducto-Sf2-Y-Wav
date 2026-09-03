package com.versatilidad.editor;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.util.Base64;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.ActivityCallback;
import com.getcapacitor.annotation.CapacitorPlugin;

import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

// Guarda archivos grandes SIN mandar todo de un jalón por el puente
// JS<->Java (eso es lo que tumbaba la app). Se guarda en 3 pasos:
// startSave (abre el archivo elegido) -> appendChunk (varias veces,
// pedacito por pedacito) -> finishSave (cierra el archivo).
@CapacitorPlugin(name = "SaveFile")
public class SaveFilePlugin extends Plugin {

    // "Archivos abiertos" ahora mismo, identificados por un sessionId.
    private final Map<String, OutputStream> openStreams = new HashMap<>();

    @PluginMethod
    public void startSave(PluginCall call) {
        String name = call.getString("name", "archivo");
        String mimeType = call.getString("mimeType", "application/octet-stream");

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(mimeType);
        intent.putExtra(Intent.EXTRA_TITLE, name);

        call.setKeepAlive(true);
        startActivityForResult(call, intent, "handleStartSaveResult");
    }

    @ActivityCallback
    private void handleStartSaveResult(PluginCall call, ActivityResult result) {
        if (call == null) return;
        JSObject ret = new JSObject();

        if (result.getResultCode() != Activity.RESULT_OK || result.getData() == null) {
            ret.put("saved", false);
            call.resolve(ret);
            return;
        }

        Uri uri = result.getData().getData();
        if (uri == null) {
            ret.put("saved", false);
            call.resolve(ret);
            return;
        }

        try {
            OutputStream out = getContext().getContentResolver().openOutputStream(uri);
            if (out == null) {
                ret.put("saved", false);
                call.resolve(ret);
                return;
            }
            String sessionId = UUID.randomUUID().toString();
            openStreams.put(sessionId, out);
            ret.put("saved", true);
            ret.put("sessionId", sessionId);
            ret.put("uri", uri.toString());
            call.resolve(ret);
        } catch (Exception e) {
            ret.put("saved", false);
            call.resolve(ret);
        }
    }

    @PluginMethod
    public void appendChunk(PluginCall call) {
        String sessionId = call.getString("sessionId", "");
        String chunk = call.getString("data", "");
        OutputStream out = openStreams.get(sessionId);
        JSObject ret = new JSObject();
        if (out == null) {
            ret.put("ok", false);
            call.resolve(ret);
            return;
        }
        try {
            byte[] bytes = Base64.decode(chunk, Base64.DEFAULT);
            out.write(bytes);
            ret.put("ok", true);
            call.resolve(ret);
        } catch (Exception e) {
            ret.put("ok", false);
            call.resolve(ret);
        }
    }

    @PluginMethod
    public void finishSave(PluginCall call) {
        String sessionId = call.getString("sessionId", "");
        OutputStream out = openStreams.remove(sessionId);
        JSObject ret = new JSObject();
        if (out == null) {
            ret.put("ok", false);
            call.resolve(ret);
            return;
        }
        try {
            out.flush();
            out.close();
            ret.put("ok", true);
            call.resolve(ret);
        } catch (Exception e) {
            ret.put("ok", false);
            call.resolve(ret);
        }
    }
}

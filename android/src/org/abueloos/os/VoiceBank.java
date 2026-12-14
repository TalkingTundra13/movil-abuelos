package org.abueloos.os;

import android.content.res.AssetManager;
import org.json.JSONObject;
import org.json.JSONException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** An optional offline bank. Only complete, exact sentences can select a recording. */
final class VoiceBank {
    private static Map<String,String> index;

    private VoiceBank() {}

    static synchronized String find(AssetManager assets, String sentence) {
        if (index == null) {
            index = new HashMap<>();
            try {
                String[] folders = assets.list("");
                if (folders != null) for (String folder : folders) {
                    if (folder.matches("voz(?:_[a-z0-9]+)?")) load(assets, folder);
                }
            } catch (IOException ignored) { /* use local synthesis */ }
        }
        return index.get(sentence.trim());
    }

    private static void load(AssetManager assets, String folder) {
        try (InputStream in = assets.open(folder + "/index.json")) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = in.read(buffer)) != -1) {
                if (data.size() + count > 1024 * 1024) return;
                data.write(buffer, 0, count);
            }
            JSONObject entries = new JSONObject(data.toString("UTF-8"));
            java.util.regex.Pattern path = java.util.regex.Pattern.compile(folder + "/[a-zA-Z0-9_-]+[.]mp3");
            Iterator<String> keys = entries.keys();
            while (keys.hasNext()) {
                String text = keys.next();
                String file = entries.optString(text);
                if (path.matcher(file).matches()) index.put(text, file);
            }
        } catch (IOException | JSONException ignored) { /* other banks still work */ }
    }
}

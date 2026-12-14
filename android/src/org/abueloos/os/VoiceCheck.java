package org.abueloos.os;

import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Set;

/** Silent check of the same offline voice policy. No synthesis, downloads or device changes. */
final class VoiceCheck {
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextToSpeech probe;
    private final AlertDialog dialog;
    private final TextView message;
    private boolean closed;

    static void show(FamilyActivity host) {
        if (host.panelOpen()) new VoiceCheck(host);
    }

    private VoiceCheck(FamilyActivity host) {
        LinearLayout box = HelpDesk.layout(host, "Voz sin Internet");
        dialog = HelpDesk.dialog(host, box);
        message = FamilyPanelViews.paragraph(host, "Comprobando las voces de Android…");
        box.addView(message);
        box.addView(Lines.button(host, "Volver", 0xff184b73, dialog::dismiss));
        host.showTracked(dialog);
        main.postDelayed(() -> finish("El motor de voz no ha respondido. Vuelve a probar."), 8000);
        try {
            probe = new TextToSpeech(host.getApplicationContext(), status -> main.post(() -> {
                if (closed) return;
                try {
                    if (status == TextToSpeech.SUCCESS) { finish(summary()); return; }
                } catch (RuntimeException ignored) {}
                finish("Android no ha podido comprobar las voces instaladas.");
            }));
        } catch (RuntimeException ignored) { finish("El motor de voz no está disponible."); }
    }

    private String summary() {
        int spain = 0, other = 0;
        Set<Voice> voices = probe.getVoices();
        if (voices != null) for (Voice v : voices) {
            if (!VoiceSpeaker.offlineSpanish(v)) continue;
            if ("ES".equalsIgnoreCase(v.getLocale().getCountry())) spain++;
            else other++;
        }
        String counts = voices == null ? "Android no indica el número de voces." :
                "Español de España · " + spain + "\nOtros acentos del español · " + other;
        if (!VoiceSpeaker.selectOfflineVoice(probe)) {
            return counts + "\n\nNo se pudo seleccionar una voz sin Internet. Comprueba en Android que haya una voz en español descargada.";
        }
        Voice effective = probe.getVoice();
        String id = effective.getName();
        if (id == null || !id.matches("(?i)es[-_][a-z]{2}[-_][a-z0-9_-]{1,36}")) id = "";
        return counts + "\n\nVoz seleccionada · " + effective.getLocale().toLanguageTag()
                + (id.isEmpty() ? "" : "\n" + id)
                + "\n\nEsta voz lee nombres y horas. El reconocimiento del micrófono se comprueba por separado.";
    }

    private void finish(String text) {
        if (closed) return;
        closed = true;
        main.removeCallbacksAndMessages(null);
        if (probe != null) try { probe.shutdown(); } catch (RuntimeException ignored) {}
        probe = null;
        if (dialog.isShowing()) message.setText(text);
    }
}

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
        LinearLayout box = HelpDesk.layout(host, AppText.get(R.string.voice_offline));
        dialog = HelpDesk.dialog(host, box);
        message = FamilyPanelViews.paragraph(host, AppText.get(R.string.voice_testing));
        box.addView(message);
        box.addView(Lines.button(host, AppText.get(R.string.back_action), 0xff184b73, dialog::dismiss));
        host.showTracked(dialog);
        main.postDelayed(() -> finish(AppText.get(R.string.voice_timeout)), 8000);
        try {
            probe = new TextToSpeech(host.getApplicationContext(), status -> main.post(() -> {
                if (closed) return;
                try {
                    if (status == TextToSpeech.SUCCESS) { finish(summary()); return; }
                } catch (RuntimeException ignored) {}
                finish(AppText.get(R.string.voice_check_failed));
            }));
        } catch (RuntimeException ignored) { finish(AppText.get(R.string.voice_unavailable)); }
    }

    private String summary() {
        int preferred = 0, other = 0;
        Set<Voice> voices = probe.getVoices();
        if (voices != null) for (Voice v : voices) {
            if (!VoiceSpeaker.offlineForLanguage(v)) continue;
            if (Language.locale().getCountry().equalsIgnoreCase(v.getLocale().getCountry())) preferred++;
            else other++;
        }
        String counts = voices == null ? AppText.get(R.string.voice_unknown) :
                AppText.get(R.string.voice_local) + preferred + AppText.get(R.string.voice_other) + other;
        if (!VoiceSpeaker.selectOfflineVoice(probe)) {
            return counts + AppText.get(R.string.voice_missing);
        }
        Voice effective = probe.getVoice();
        String id = effective.getName();
        if (id == null || !id.matches("(?i)" + Language.locale().getLanguage() + "[-_][a-z]{2}[-_][a-z0-9_-]{1,36}")) id = "";
        return counts + AppText.get(R.string.voice_chosen) + effective.getLocale().toLanguageTag()
                + (id.isEmpty() ? "" : "\n" + id)
                + AppText.get(R.string.voice_info);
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

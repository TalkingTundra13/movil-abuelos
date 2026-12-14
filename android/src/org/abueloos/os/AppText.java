package org.abueloos.os;

import android.app.Application;
import android.content.res.Configuration;
import android.content.res.Resources;

/** Read the same language Android resolved for the UI, including per-app preferences. */
public final class AppText extends Application {
    private static volatile Resources resources;

    @Override public void onCreate() {
        super.onCreate();
        refresh();
    }

    @Override public void onConfigurationChanged(Configuration config) {
        super.onConfigurationChanged(config);
        refresh();
    }

    private void refresh() {
        resources = getResources();
        Language.select(resources.getString(R.string.content_language));
    }

    static String get(int id) { return resources.getString(id); }
    static String get(int id, Object... args) { return resources.getString(id, args); }
}

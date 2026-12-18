package dev.xt.real;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;
import android.view.ContextThemeWrapper;

/** Android 13+ owns the app locale. Older releases use the same override for
 * activities, service windows and background messages without changing the device locale. */
final class AppLanguage {
    static final String CHINESE = "zh-Hans", ENGLISH = "en";
    private static final String KEY = "ui_language";

    private AppLanguage() {}

    static Context localized(Context base) {
        if (Build.VERSION.SDK_INT >= 33) return base;
        String tag = base.getSharedPreferences("translator", Context.MODE_PRIVATE).getString(KEY, "");
        if (tag.isEmpty()) return base;
        Configuration config = new Configuration();
        config.setLocales(LocaleList.forLanguageTags(tag));
        // Keep the accessibility service's WindowManager and its window token.
        ContextThemeWrapper wrapper = new ContextThemeWrapper(base, 0);
        wrapper.applyOverrideConfiguration(config);
        return wrapper;
    }

    static String current(Context context) {
        return context.getString(R.string.app_language_tag);
    }

    static void choose(Activity activity, String tag) {
        if (Build.VERSION.SDK_INT >= 33) {
            LocaleManager manager = activity.getSystemService(LocaleManager.class);
            LocaleList requested = LocaleList.forLanguageTags(tag);
            if (!requested.equals(manager.getApplicationLocales())) manager.setApplicationLocales(requested);
        } else {
            var prefs = activity.getSharedPreferences("translator", Context.MODE_PRIVATE);
            if (tag.equals(prefs.getString(KEY, ""))) return;
            prefs.edit().putString(KEY, tag).apply();
            activity.recreate();
        }
    }
}

package lol.develover.tvlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Everything the user changes on the TV: dock, hidden apps, wallpaper and screensaver. */
final class LauncherPrefs {

    private static final String FILE = "launcher";
    private static final String KEY_DOCK = "dock";
    private static final String KEY_HIDDEN = "hidden";
    private static final String KEY_WALLPAPER = "wallpaper_enabled";
    private static final String KEY_ROTATION = "rotation_minutes";
    private static final String KEY_SCREENSAVER = "screensaver_minutes";
    /** Package names never contain a comma. */
    private static final String SEPARATOR = ",";

    private final SharedPreferences prefs;
    private final Resources res;

    LauncherPrefs(Context context) {
        prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        res = context.getResources();
    }

    /** Dock packages in order; the defaults from config until the user first edits the dock. */
    List<String> dock() {
        String stored = prefs.getString(KEY_DOCK, null);
        if (stored == null) {
            return new ArrayList<>(Arrays.asList(res.getStringArray(R.array.top_shelf_packages)));
        }
        if (stored.isEmpty()) {
            return new ArrayList<>();
        }
        return new ArrayList<>(Arrays.asList(stored.split(SEPARATOR)));
    }

    void setDock(List<String> packages) {
        prefs.edit().putString(KEY_DOCK, TextUtils.join(SEPARATOR, packages)).apply();
    }

    Set<String> hidden() {
        return new HashSet<>(prefs.getStringSet(KEY_HIDDEN, Collections.emptySet()));
    }

    void setHidden(Set<String> packages) {
        prefs.edit().putStringSet(KEY_HIDDEN, new HashSet<>(packages)).apply();
    }

    boolean wallpaperEnabled() {
        return prefs.getBoolean(KEY_WALLPAPER, false);
    }

    void setWallpaperEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_WALLPAPER, enabled).apply();
    }

    int rotationMinutes() {
        return prefs.getInt(KEY_ROTATION, res.getInteger(R.integer.default_rotation_minutes));
    }

    void setRotationMinutes(int minutes) {
        prefs.edit().putInt(KEY_ROTATION, minutes).apply();
    }

    /** 0 means the screensaver is off. */
    int screensaverMinutes() {
        return prefs.getInt(KEY_SCREENSAVER, res.getInteger(R.integer.default_screensaver_minutes));
    }

    void setScreensaverMinutes(int minutes) {
        prefs.edit().putInt(KEY_SCREENSAVER, minutes).apply();
    }

    /** The choice after {@code current} in {@code choices}, wrapping round to the first. */
    static int next(int[] choices, int current) {
        for (int i = 0; i < choices.length; i++) {
            if (choices[i] == current) {
                return choices[(i + 1) % choices.length];
            }
        }
        return choices[0];
    }
}

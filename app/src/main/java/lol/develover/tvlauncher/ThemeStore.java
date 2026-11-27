package lol.develover.tvlauncher;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import androidx.annotation.Nullable;

import org.json.JSONException;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Themes live in {@code <external files>/themes/<id>/theme.json}, pushed there by adb-tv-studio
 * (adb can write to the app's external files dir without any storage permission). The active id
 * is kept in preferences and mirrored to {@code themes/active} so adb-tv-studio can read it.
 */
final class ThemeStore {

    /** Extra on the launcher's own intent that switches theme: {@code am start ... --es <extra> <id>}. */
    static final String EXTRA_THEME = "lol.develover.tvlauncher.extra.THEME";

    private static final String TAG = "ThemeStore";
    private static final String DIR = "themes";
    private static final String FILE = "theme.json";
    private static final String ACTIVE_MARKER = "active";
    private static final String PREFS = "theme";
    private static final String KEY_ACTIVE = "active";
    /** theme.json is small; anything bigger is not a theme. */
    private static final long MAX_JSON_BYTES = 64 * 1024;

    private final SharedPreferences prefs;
    @Nullable
    private final File root;

    ThemeStore(Context context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        // Creates the folder, so adb push has somewhere to land on a fresh install.
        root = context.getExternalFilesDir(DIR);
    }

    String activeId() {
        String id = prefs.getString(KEY_ACTIVE, Theme.DEFAULT_ID);
        return Theme.isValidId(id) ? id : Theme.DEFAULT_ID;
    }

    /** Folder of a theme, or null when the id is invalid or storage is unavailable. */
    @Nullable
    File folder(String id) {
        return root == null || !Theme.isValidId(id) ? null : new File(root, id);
    }

    /** Last change to the active theme's file, to notice a theme pushed again while away. */
    long activeStamp() {
        File folder = folder(activeId());
        return folder == null ? 0 : new File(folder, FILE).lastModified();
    }

    /** The built-in theme first, then every readable theme on the TV, by id. */
    List<String> installedIds() {
        List<String> ids = new ArrayList<>();
        ids.add(Theme.DEFAULT_ID);
        File[] folders = root == null ? null : root.listFiles(File::isDirectory);
        if (folders == null) {
            return ids;
        }
        List<String> found = new ArrayList<>();
        for (File folder : folders) {
            String id = folder.getName();
            if (!Theme.DEFAULT_ID.equals(id) && read(id) != null) {
                found.add(id);
            }
        }
        Collections.sort(found);
        ids.addAll(found);
        return ids;
    }

    /** Switches theme. Returns false (and keeps the current one) when the theme is not on the TV. */
    boolean activate(String id) {
        if (!Theme.DEFAULT_ID.equals(id) && read(id) == null) {
            return false;
        }
        prefs.edit().putString(KEY_ACTIVE, id).apply();
        writeMarker(id);
        return true;
    }

    /** The active theme, or the built-in look when it is missing or unreadable. */
    Theme active() {
        String id = activeId();
        if (Theme.DEFAULT_ID.equals(id)) {
            writeMarker(id);
            return Theme.defaults();
        }
        Theme theme = read(id);
        if (theme == null) {
            prefs.edit().putString(KEY_ACTIVE, Theme.DEFAULT_ID).apply();
            writeMarker(Theme.DEFAULT_ID);
            return Theme.defaults();
        }
        writeMarker(id);
        return theme;
    }

    @Nullable
    private Theme read(String id) {
        File folder = folder(id);
        if (folder == null) {
            return null;
        }
        File file = new File(folder, FILE);
        if (!file.isFile() || file.length() > MAX_JSON_BYTES) {
            return null;
        }
        try {
            Theme theme = Theme.parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            // The folder name decides the id, so a copied folder cannot impersonate another theme.
            return id.equals(theme.id) ? theme : null;
        } catch (IOException | JSONException e) {
            Log.w(TAG, "unreadable theme " + id, e);
            return null;
        }
    }

    private void writeMarker(String id) {
        if (root == null) {
            return;
        }
        try {
            Files.write(new File(root, ACTIVE_MARKER).toPath(), id.getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            Log.w(TAG, "could not write the active marker", e);
        }
    }
}

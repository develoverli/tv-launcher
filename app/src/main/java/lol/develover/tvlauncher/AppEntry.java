package lol.develover.tvlauncher;

import android.content.Intent;
import android.graphics.Bitmap;

/** One launchable tile: an installed app, or a shortcut such as Inputs or Settings. */
final class AppEntry {
    final String key;
    final CharSequence label;
    final Intent launchIntent;
    /** Sharp 16:9 artwork for the card and the top shelf. */
    final Bitmap banner;
    /** Most vivid colour of the banner; tints the whole screen while the tile is focused. */
    final int accentColor;

    AppEntry(String key, CharSequence label, Intent launchIntent, Bitmap banner, int accentColor) {
        this.key = key;
        this.label = label;
        this.launchIntent = launchIntent;
        this.banner = banner;
        this.accentColor = accentColor;
    }
}

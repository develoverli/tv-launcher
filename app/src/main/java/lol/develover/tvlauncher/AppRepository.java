package lol.develover.tvlauncher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;
import android.text.TextPaint;
import android.text.TextUtils;

import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;
import androidx.core.graphics.ColorUtils;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Builds the tiles from the package manager (off the main thread) and splits them into dock and grid. */
final class AppRepository {

    static final class Result {
        final List<AppEntry> dock;
        final List<AppEntry> others;

        Result(List<AppEntry> dock, List<AppEntry> others) {
            this.dock = dock;
            this.others = others;
        }
    }

    private static final int BANNER_WIDTH = 640;
    private static final int BANNER_HEIGHT = 360;
    private static final int ACCENT_SAMPLE_WIDTH = 32;
    private static final int ACCENT_SAMPLE_HEIGHT = 18;
    private static final float ACCENT_MIN_SATURATION = 0.25f;
    private static final float ACCENT_MIN_VALUE = 0.15f;
    private static final float ICON_SIZE_RATIO = 0.4f;
    private static final float LABEL_TEXT_SIZE = 40f;
    private static final float LABEL_GAP = 24f;
    private static final float LABEL_MAX_WIDTH = 0.9f;
    private static final int SAMPLE_SIZE = 16;
    private static final int OPAQUE_ALPHA = 128;
    private static final float GRADIENT_DARKEN = 0.45f;
    private static final float ICON_DARKEN = 0.2f;
    private static final String PACKAGE_SCHEME = "package";
    static final int LAUNCH_FLAGS =
            Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED;

    private final Context context;
    private final PackageManager pm;
    private final Resources res;

    AppRepository(Context context) {
        this.context = context;
        this.pm = context.getPackageManager();
        this.res = context.getResources();
    }

    /** Every launchable app keyed by package, including the ones the user hid. */
    Map<String, AppEntry> loadAll() {
        Set<String> excluded = new HashSet<>(Arrays.asList(res.getStringArray(R.array.hidden_packages)));
        excluded.add(context.getPackageName());

        // Leanback entries first so a package that has both keeps its TV activity.
        Map<String, AppEntry> byPackage = new LinkedHashMap<>();
        collect(Intent.CATEGORY_LEANBACK_LAUNCHER, excluded, byPackage);
        collect(Intent.CATEGORY_LAUNCHER, excluded, byPackage);
        return byPackage;
    }

    /** Dock in the user's order, capped at {@code capacity}; everything else alphabetical. */
    static Result arrange(Map<String, AppEntry> all, List<String> dockOrder, Set<String> hidden, int capacity) {
        List<AppEntry> dock = new ArrayList<>();
        Set<String> inDock = new HashSet<>();
        for (String pkg : dockOrder) {
            AppEntry entry = all.get(pkg);
            if (entry != null && !hidden.contains(pkg) && inDock.add(pkg)) {
                dock.add(entry);
                if (dock.size() == capacity) {
                    break;
                }
            }
        }

        List<AppEntry> others = new ArrayList<>();
        for (AppEntry entry : all.values()) {
            if (!inDock.contains(entry.key) && !hidden.contains(entry.key)) {
                others.add(entry);
            }
        }
        sortByLabel(others);
        return new Result(dock, others);
    }

    static void sortByLabel(List<AppEntry> entries) {
        Collator collator = Collator.getInstance();
        entries.sort((a, b) -> collator.compare(a.label.toString(), b.label.toString()));
    }

    /** Hidden apps that are still installed, alphabetical. */
    static List<AppEntry> hiddenEntries(Map<String, AppEntry> all, Collection<String> hidden) {
        List<AppEntry> out = new ArrayList<>();
        for (String pkg : hidden) {
            AppEntry entry = all.get(pkg);
            if (entry != null) {
                out.add(entry);
            }
        }
        sortByLabel(out);
        return out;
    }

    @Nullable
    static Intent inputsIntent(Context context) {
        Intent launch = new Intent(context.getString(R.string.action_view_inputs)).addFlags(LAUNCH_FLAGS);
        return context.getPackageManager().resolveActivity(launch, 0) == null ? null : launch;
    }

    static Intent settingsIntent(Context context) {
        String settingsPackage = context.getString(R.string.settings_package);
        Intent launch = context.getPackageManager().getLeanbackLaunchIntentForPackage(settingsPackage);
        if (launch == null || context.getPackageManager().resolveActivity(launch, 0) == null) {
            launch = new Intent(Settings.ACTION_SETTINGS);
        }
        return launch.addFlags(LAUNCH_FLAGS);
    }

    /** Network screens to try in order; Android TV builds differ in which one they ship. */
    static Intent[] networkIntents() {
        return new Intent[] {
                new Intent(Settings.ACTION_WIFI_SETTINGS).addFlags(LAUNCH_FLAGS),
                new Intent(Settings.ACTION_WIRELESS_SETTINGS).addFlags(LAUNCH_FLAGS),
                new Intent(Settings.ACTION_SETTINGS).addFlags(LAUNCH_FLAGS),
        };
    }

    static Intent appInfoIntent(String pkg) {
        return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts(PACKAGE_SCHEME, pkg, null)).addFlags(LAUNCH_FLAGS);
    }

    private void collect(String category, Set<String> excluded, Map<String, AppEntry> out) {
        Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
        for (ResolveInfo info : pm.queryIntentActivities(query, 0)) {
            ActivityInfo activity = info.activityInfo;
            if (excluded.contains(activity.packageName) || out.containsKey(activity.packageName)) {
                continue;
            }
            Intent launch = new Intent(Intent.ACTION_MAIN)
                    .addCategory(category)
                    .setClassName(activity.packageName, activity.name)
                    .addFlags(LAUNCH_FLAGS);
            Drawable artwork = activity.loadBanner(pm);
            CharSequence label = info.loadLabel(pm);
            Bitmap banner;
            int accent;
            if (artwork != null) {
                banner = render(artwork);
                accent = accentColor(banner);
            } else {
                accent = dominantColor(activity.loadIcon(pm));
                banner = composeBanner(activity.loadIcon(pm), accent, label);
            }
            out.put(activity.packageName, new AppEntry(activity.packageName, label, launch, banner, accent));
        }
    }

    private static Bitmap render(Drawable drawable) {
        Bitmap out = Bitmap.createBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888);
        Drawable copy = drawable.mutate();
        copy.setBounds(0, 0, BANNER_WIDTH, BANNER_HEIGHT);
        copy.draw(new Canvas(out));
        return out;
    }

    /** Apps without a TV banner get their icon and name on a gradient of the icon's own colour. */
    private Bitmap composeBanner(Drawable icon, int baseColor, CharSequence label) {
        Bitmap out = Bitmap.createBitmap(BANNER_WIDTH, BANNER_HEIGHT, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int darkColor = ColorUtils.blendARGB(baseColor, Color.BLACK, GRADIENT_DARKEN);
        paint.setShader(new LinearGradient(0, 0, 0, BANNER_HEIGHT, baseColor, darkColor, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, BANNER_WIDTH, BANNER_HEIGHT, paint);

        Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(Color.WHITE);
        text.setTextSize(LABEL_TEXT_SIZE);
        text.setTextAlign(Paint.Align.CENTER);
        Typeface outfit = ResourcesCompat.getFont(context, R.font.outfit_medium);
        text.setTypeface(outfit != null ? outfit : Typeface.DEFAULT_BOLD);
        String name = TextUtils.ellipsize(label, new TextPaint(text), BANNER_WIDTH * LABEL_MAX_WIDTH,
                TextUtils.TruncateAt.END).toString();

        int size = (int) (BANNER_HEIGHT * ICON_SIZE_RATIO);
        float blockHeight = size + LABEL_GAP + LABEL_TEXT_SIZE;
        int left = (BANNER_WIDTH - size) / 2;
        int top = (int) ((BANNER_HEIGHT - blockHeight) / 2);
        Drawable copy = icon.mutate();
        copy.setBounds(left, top, left + size, top + size);
        copy.draw(canvas);
        canvas.drawText(name, BANNER_WIDTH / 2f, top + size + LABEL_GAP + LABEL_TEXT_SIZE * 0.8f, text);
        return out;
    }

    private int dominantColor(Drawable icon) {
        Bitmap sample = Bitmap.createBitmap(SAMPLE_SIZE, SAMPLE_SIZE, Bitmap.Config.ARGB_8888);
        Drawable copy = icon.mutate();
        copy.setBounds(0, 0, SAMPLE_SIZE, SAMPLE_SIZE);
        copy.draw(new Canvas(sample));

        long red = 0;
        long green = 0;
        long blue = 0;
        int count = 0;
        for (int x = 0; x < SAMPLE_SIZE; x++) {
            for (int y = 0; y < SAMPLE_SIZE; y++) {
                int pixel = sample.getPixel(x, y);
                if (Color.alpha(pixel) < OPAQUE_ALPHA) {
                    continue;
                }
                red += Color.red(pixel);
                green += Color.green(pixel);
                blue += Color.blue(pixel);
                count++;
            }
        }
        sample.recycle();
        if (count == 0) {
            return context.getColor(R.color.tile_default);
        }
        int average = Color.rgb((int) (red / count), (int) (green / count), (int) (blue / count));
        return ColorUtils.blendARGB(average, Color.BLACK, ICON_DARKEN);
    }

    /**
     * Averages the saturated pixels only, so a white Netflix or YouTube banner gives red rather than
     * the grey a plain average would.
     */
    private int accentColor(Bitmap banner) {
        Bitmap sample = Bitmap.createScaledBitmap(banner, ACCENT_SAMPLE_WIDTH, ACCENT_SAMPLE_HEIGHT, true);
        float[] hsv = new float[3];
        double red = 0;
        double green = 0;
        double blue = 0;
        double weight = 0;
        for (int x = 0; x < ACCENT_SAMPLE_WIDTH; x++) {
            for (int y = 0; y < ACCENT_SAMPLE_HEIGHT; y++) {
                int pixel = sample.getPixel(x, y);
                Color.colorToHSV(pixel, hsv);
                if (hsv[1] < ACCENT_MIN_SATURATION || hsv[2] < ACCENT_MIN_VALUE) {
                    continue;
                }
                double w = hsv[1] * hsv[2];
                red += Color.red(pixel) * w;
                green += Color.green(pixel) * w;
                blue += Color.blue(pixel) * w;
                weight += w;
            }
        }
        sample.recycle();
        if (weight == 0) {
            return context.getColor(R.color.tile_default);
        }
        return Color.rgb((int) (red / weight), (int) (green / weight), (int) (blue / weight));
    }
}

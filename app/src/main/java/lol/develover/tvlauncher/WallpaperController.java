package lol.develover.tvlauncher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.os.Handler;
import android.view.View;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

/**
 * Shows the photos pushed into the app's wallpaper folder, cross-fading to the next one on a timer.
 * The folder needs no storage permission: {@code adb push} can write to it directly.
 */
final class WallpaperController {

    private static final long FADE_MS = 1200;
    private static final long MINUTE_MS = 60_000L;
    private static final List<String> EXTENSIONS = Arrays.asList(".jpg", ".jpeg", ".png", ".webp");

    private final ImageView layerA;
    private final ImageView layerB;
    private final View veil;
    private final ExecutorService loader;
    private final Handler mainHandler;
    private final int maxPx;
    @Nullable
    private final File dir;
    private final Runnable rotate = this::showNext;

    private ImageView front;
    private List<File> photos = new ArrayList<>();
    private int nextIndex;
    private boolean enabled;
    private long intervalMs;
    private boolean showing;

    WallpaperController(Context context, ImageView layerA, ImageView layerB, View veil,
            ExecutorService loader, Handler mainHandler) {
        this.layerA = layerA;
        this.layerB = layerB;
        this.veil = veil;
        this.loader = loader;
        this.mainHandler = mainHandler;
        this.maxPx = context.getResources().getInteger(R.integer.wallpaper_max_px);
        // Creates the folder, so adb push has somewhere to land on a fresh install.
        this.dir = context.getExternalFilesDir(context.getString(R.string.wallpaper_dir));
        this.front = layerB;
    }

    @Nullable
    String folderPath() {
        return dir == null ? null : dir.getAbsolutePath();
    }

    boolean isShowing() {
        return showing;
    }

    /** Re-reads the folder and starts or stops the slideshow. */
    void apply(boolean enabled, int rotationMinutes) {
        this.enabled = enabled;
        this.intervalMs = rotationMinutes * MINUTE_MS;
        mainHandler.removeCallbacks(rotate);
        List<File> previous = photos;
        photos = enabled ? listPhotos() : new ArrayList<>();
        if (photos.isEmpty()) {
            clear();
            return;
        }
        if (showing && photos.equals(previous)) {
            // Same folder as before (e.g. back from an app): keep the photo, just restart the timer.
            if (photos.size() > 1) {
                mainHandler.postDelayed(rotate, intervalMs);
            }
            return;
        }
        nextIndex %= photos.size();
        showNext();
    }

    /** Colour laid over photos so text stays legible; the theme sets it. */
    void setVeil(int color) {
        veil.setBackgroundColor(color);
    }

    /**
     * Shows one image from a theme instead of the slideshow, optionally blurred (Android 12+;
     * older TVs show it sharp).
     */
    void showImage(File file, float blurPx) {
        enabled = false;
        mainHandler.removeCallbacks(rotate);
        photos = new ArrayList<>();
        loader.execute(() -> {
            Bitmap bitmap = decode(file, maxPx);
            mainHandler.post(() -> {
                if (bitmap == null) {
                    return;
                }
                if (blurPx > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    layerA.setRenderEffect(RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
                }
                layerA.animate().cancel();
                layerB.animate().cancel();
                layerB.setAlpha(0f);
                layerB.setImageDrawable(null);
                layerA.setImageBitmap(bitmap);
                layerA.setAlpha(1f);
                front = layerA;
                veil.setVisibility(View.VISIBLE);
                showing = true;
            });
        });
    }

    /** Stops the slideshow timer while the home screen is not visible; {@link #apply} restarts it. */
    void pause() {
        mainHandler.removeCallbacks(rotate);
    }

    private List<File> listPhotos() {
        List<File> out = new ArrayList<>();
        File[] files = dir == null ? null : dir.listFiles();
        if (files == null) {
            return out;
        }
        for (File file : files) {
            String name = file.getName().toLowerCase(Locale.ROOT);
            for (String extension : EXTENSIONS) {
                if (file.isFile() && name.endsWith(extension)) {
                    out.add(file);
                    break;
                }
            }
        }
        out.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
        return out;
    }

    private void showNext() {
        if (!enabled || photos.isEmpty()) {
            return;
        }
        File file = photos.get(nextIndex);
        nextIndex = (nextIndex + 1) % photos.size();
        loader.execute(() -> {
            Bitmap bitmap = decode(file, maxPx);
            mainHandler.post(() -> {
                if (enabled && bitmap != null) {
                    crossfadeTo(bitmap);
                }
                if (enabled && photos.size() > 1) {
                    mainHandler.removeCallbacks(rotate);
                    mainHandler.postDelayed(rotate, intervalMs);
                }
            });
        });
    }

    /** Layer B always sits above layer A, so only the upper layer's alpha ever animates. */
    private void crossfadeTo(Bitmap bitmap) {
        ImageView incoming = front == layerA ? layerB : layerA;
        ImageView outgoing = front;
        boolean firstPhoto = outgoing.getDrawable() == null;
        incoming.animate().cancel();
        outgoing.animate().cancel();
        incoming.setImageBitmap(bitmap);
        if (incoming == layerB || firstPhoto) {
            incoming.setAlpha(0f);
            incoming.animate().alpha(1f).setDuration(FADE_MS).withEndAction(() -> {
                outgoing.setAlpha(0f);
                outgoing.setImageDrawable(null);
            }).start();
        } else {
            incoming.setAlpha(1f);
            outgoing.animate().alpha(0f).setDuration(FADE_MS)
                    .withEndAction(() -> outgoing.setImageDrawable(null)).start();
        }
        front = incoming;
        veil.setVisibility(View.VISIBLE);
        showing = true;
    }

    private void clear() {
        showing = false;
        veil.setVisibility(View.GONE);
        for (ImageView layer : new ImageView[] {layerA, layerB}) {
            layer.animate().cancel();
            layer.animate().alpha(0f).setDuration(FADE_MS)
                    .withEndAction(() -> layer.setImageDrawable(null)).start();
        }
    }

    /** Decodes at the smallest power-of-two downscale that still covers {@code maxPx}. */
    @Nullable
    private static Bitmap decode(File file, int maxPx) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        int longest = Math.max(bounds.outWidth, bounds.outHeight);
        int sample = 1;
        while (longest / (sample * 2) >= maxPx) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }
}

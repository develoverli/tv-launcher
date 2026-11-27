package lol.develover.tvlauncher;

import android.content.Context;
import android.os.Handler;
import android.view.View;

import java.util.Random;

/** Full-screen clock that drifts to a new spot every minute so it never burns into the panel. */
final class Screensaver {

    private static final long FADE_MS = 600;
    private static final long MOVE_EVERY_MS = 60_000L;

    private final View root;
    private final View glow;
    private final View clock;
    private final Handler mainHandler;
    private final int margin;
    private final int veilColor;
    private final int blackColor;
    private final Random random = new Random();
    private final Runnable move = this::moveClock;
    private boolean showing;

    Screensaver(Context context, View root, View glow, View clock, Handler mainHandler) {
        this.root = root;
        this.glow = glow;
        this.clock = clock;
        this.mainHandler = mainHandler;
        this.margin = context.getResources().getDimensionPixelSize(R.dimen.screensaver_margin);
        this.veilColor = context.getColor(R.color.screensaver_veil);
        this.blackColor = context.getColor(android.R.color.black);
    }

    boolean isShowing() {
        return showing;
    }

    /** Over a photo wallpaper the screen is veiled rather than blacked out, so the photo shows. */
    void show(int accent, boolean overWallpaper) {
        if (showing) {
            return;
        }
        showing = true;
        root.setBackgroundColor(overWallpaper ? veilColor : blackColor);
        glow.setBackground(Glow.radial(accent, root.getResources().getDisplayMetrics().widthPixels));
        root.animate().cancel();
        root.setAlpha(0f);
        root.setVisibility(View.VISIBLE);
        clock.setAlpha(0f);
        root.post(() -> {
            placeClock();
            clock.animate().alpha(1f).setDuration(FADE_MS).start();
        });
        root.animate().alpha(1f).setDuration(FADE_MS).start();
        mainHandler.postDelayed(move, MOVE_EVERY_MS);
    }

    void hide() {
        if (!showing) {
            return;
        }
        showing = false;
        mainHandler.removeCallbacks(move);
        root.animate().cancel();
        root.animate().alpha(0f).setDuration(FADE_MS / 2)
                .withEndAction(() -> root.setVisibility(View.GONE)).start();
    }

    private void moveClock() {
        clock.animate().alpha(0f).setDuration(FADE_MS).withEndAction(() -> {
            placeClock();
            clock.animate().alpha(1f).setDuration(FADE_MS).start();
        }).start();
        mainHandler.postDelayed(move, MOVE_EVERY_MS);
    }

    private void placeClock() {
        int rangeX = Math.max(0, root.getWidth() - clock.getWidth() - 2 * margin);
        int rangeY = Math.max(0, root.getHeight() - clock.getHeight() - 2 * margin);
        clock.setTranslationX(margin + random.nextInt(rangeX + 1));
        clock.setTranslationY(margin + random.nextInt(rangeY + 1));
    }
}

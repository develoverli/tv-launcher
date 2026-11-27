package lol.develover.tvlauncher;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;

import androidx.core.graphics.ColorUtils;

/** Soft radial light in an app's accent colour, fading to nothing towards the edges. */
final class Glow {

    private static final float CENTER_X = 0.32f;
    private static final float CENTER_Y = 0.42f;
    /** Radius as a share of the screen width. */
    private static final float RADIUS = 0.8f;
    private static final float CORE_DARKEN = 0.6f;
    private static final float EDGE_DARKEN = 0.88f;

    private Glow() {
    }

    static GradientDrawable radial(int accent, int screenWidth) {
        GradientDrawable glow = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] {
                ColorUtils.blendARGB(accent, Color.BLACK, CORE_DARKEN),
                ColorUtils.blendARGB(accent, Color.BLACK, EDGE_DARKEN),
                Color.TRANSPARENT,
        });
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setGradientCenter(CENTER_X, CENTER_Y);
        glow.setGradientRadius(screenWidth * RADIUS);
        return glow;
    }
}

package lol.develover.tvlauncher;

import android.view.animation.Interpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;

/** Shared easing: ease-out-quart, quick to respond and soft to settle. The theme picks the style. */
final class Motion {

    static final Interpolator EASE_OUT = new PathInterpolator(0.25f, 1f, 0.5f, 1f);
    /** Slight overshoot on focus for the "springy" motion style. */
    private static final Interpolator SPRING = new OvershootInterpolator(1.2f);

    private static Theme.MotionStyle style = Theme.MotionStyle.SMOOTH;

    private Motion() {
    }

    static void configure(Theme.MotionStyle motion) {
        style = motion;
    }

    /** {@code ms}, or 0 when the theme turns motion off. */
    static long duration(long ms) {
        return style == Theme.MotionStyle.NONE ? 0 : ms;
    }

    /** Easing for focus changes (scale and lift). */
    static Interpolator focus() {
        return style == Theme.MotionStyle.SPRINGY ? SPRING : EASE_OUT;
    }
}

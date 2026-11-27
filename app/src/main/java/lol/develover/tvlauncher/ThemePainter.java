package lol.develover.tvlauncher;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

/** Turns a {@link Theme} into drawables, colours, sizes and typefaces for the views. */
final class ThemePainter {

    private static final int WEIGHT_LIGHT = 300;
    private static final int WEIGHT_REGULAR = 400;
    private static final int WEIGHT_MEDIUM = 500;

    final Theme theme;
    private final Context context;
    private final Resources res;

    ThemePainter(Context context, Theme theme) {
        this.context = context;
        this.theme = theme;
        this.res = context.getResources();
    }

    float dp(float value) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, res.getDisplayMetrics());
    }

    float cardRadius() {
        switch (theme.shape) {
            case SQUARE:
                return dp(4);
            case ROUND:
                return dp(24);
            default:
                return res.getDimension(R.dimen.card_radius);
        }
    }

    float dockRadius() {
        switch (theme.shape) {
            case SQUARE:
                return dp(8);
            case ROUND:
                return dp(38);
            default:
                return res.getDimension(R.dimen.dock_radius);
        }
    }

    float pillRadius() {
        return theme.shape == Theme.Shape.SQUARE ? dp(8) : res.getDimension(R.dimen.pill_height);
    }

    /** Fill of trays and pills at rest, by material. */
    int surfaceFill() {
        switch (theme.material) {
            case GLASS:
                return Theme.withAlpha(theme.text, 0.12f);
            case CLEAR:
                return Color.TRANSPARENT;
            default:
                return theme.surface;
        }
    }

    int surfaceStroke() {
        switch (theme.material) {
            case GLASS:
                return Theme.withAlpha(theme.text, 0.16f);
            case CLEAR:
                return Theme.withAlpha(theme.text, 0.24f);
            default:
                return Theme.withAlpha(theme.text, 0.08f);
        }
    }

    /** Ring and glow colour: the theme accent; for "auto", white on dark pages and the text colour on light ones. */
    int focusColor() {
        if (theme.accent != null) {
            return theme.accent;
        }
        return theme.isLight() ? opaque(theme.text) : context.getColor(R.color.card_ring);
    }

    /** Shadow under app names: dark on dark pages, none on light ones (a dark halo looks smudged there). */
    int labelShadow() {
        return theme.isLight() ? Color.TRANSPARENT : context.getColor(R.color.text_shadow);
    }

    float focusScale() {
        switch (theme.focus) {
            case SCALE:
                return 1.1f;
            case GLOW:
                return 1.06f;
            case OUTLINE:
                return 1f;
            default:
                return 1.12f;
        }
    }

    /** Elevation of the focused card; its shadow is the glow. 0 for styles without one. */
    float focusLift() {
        switch (theme.focus) {
            case LIFT:
                return res.getDimension(R.dimen.card_focus_lift) * 1.5f;
            case GLOW:
                return res.getDimension(R.dimen.card_focus_lift);
            default:
                return 0f;
        }
    }

    boolean showsRing() {
        return theme.focus != Theme.Focus.SCALE;
    }

    Drawable cardShape() {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(context.getColor(R.color.card_placeholder));
        shape.setCornerRadius(cardRadius());
        return shape;
    }

    Drawable cardRing() {
        GradientDrawable ring = new GradientDrawable();
        ring.setColor(Color.TRANSPARENT);
        int width = Math.round(theme.focus == Theme.Focus.OUTLINE ? dp(3) : res.getDimension(R.dimen.card_ring));
        ring.setStroke(width, focusColor());
        ring.setCornerRadius(cardRadius());
        return ring;
    }

    /** Header pill: surface at rest, solid text colour when focused. */
    Drawable pillBackground() {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(theme.text);
        focused.setCornerRadius(pillRadius());
        GradientDrawable rest = new GradientDrawable();
        rest.setColor(theme.material == Theme.Material.SOLID ? theme.surface : surfaceFill());
        rest.setStroke(Math.round(res.getDimension(R.dimen.dock_stroke)), surfaceStroke());
        rest.setCornerRadius(pillRadius());
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[] {android.R.attr.state_focused}, focused);
        states.addState(new int[] {}, rest);
        return states;
    }

    /** Pill icon and label: text colour at rest, background colour on the focused (text-coloured) pill. */
    ColorStateList pillContent() {
        return new ColorStateList(
                new int[][] {{android.R.attr.state_focused}, {}},
                new int[] {opaque(theme.background), theme.text});
    }

    /** Typeface of the theme's family at a CSS weight (300, 400, 500...). */
    Typeface typeface(int weight) {
        if (theme.font == Theme.Font.OUTFIT) {
            int font = weight <= WEIGHT_LIGHT ? R.font.outfit_light
                    : weight >= WEIGHT_MEDIUM ? R.font.outfit_medium : R.font.outfit_regular;
            return res.getFont(font);
        }
        String family;
        switch (theme.font) {
            case SERIF:
                family = "serif";
                break;
            case MONO:
                family = "monospace";
                break;
            case CONDENSED:
                family = "sans-serif-condensed";
                break;
            default:
                family = "sans-serif";
                break;
        }
        return Typeface.create(Typeface.create(family, Typeface.NORMAL), weight, false);
    }

    /** Re-applies the theme family to every text under {@code root}, keeping each text's weight. */
    void applyFonts(View root) {
        if (theme.font == Theme.Font.OUTFIT) {
            return;
        }
        if (root instanceof TextView) {
            TextView text = (TextView) root;
            Typeface current = text.getTypeface();
            text.setTypeface(typeface(current == null ? WEIGHT_REGULAR : current.getWeight()));
        } else if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyFonts(group.getChildAt(i));
            }
        }
    }

    /** Page background for the solid and gradient types. */
    Drawable pageBackground() {
        if (theme.backgroundType == Theme.BackgroundType.GRADIENT) {
            GradientDrawable gradient = new GradientDrawable(orientation(theme.gradientAngle), theme.gradient);
            gradient.setGradientType(GradientDrawable.LINEAR_GRADIENT);
            return gradient;
        }
        GradientDrawable solid = new GradientDrawable();
        solid.setColor(theme.background);
        return solid;
    }

    private static GradientDrawable.Orientation orientation(int angle) {
        // CSS-style angle: 0 points up, 90 to the right. Snapped to the 8 orientations Android has.
        int step = Math.round(((angle % 360) + 360) % 360 / 45f) % 8;
        GradientDrawable.Orientation[] byStep = {
                GradientDrawable.Orientation.BOTTOM_TOP,
                GradientDrawable.Orientation.BL_TR,
                GradientDrawable.Orientation.LEFT_RIGHT,
                GradientDrawable.Orientation.TL_BR,
                GradientDrawable.Orientation.TOP_BOTTOM,
                GradientDrawable.Orientation.TR_BL,
                GradientDrawable.Orientation.RIGHT_LEFT,
                GradientDrawable.Orientation.BR_TL,
        };
        return byStep[step];
    }

    private static int opaque(int color) {
        return color | 0xFF000000;
    }
}

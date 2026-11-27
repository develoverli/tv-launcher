package lol.develover.tvlauncher;

import android.graphics.Color;

import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A theme read from {@code theme.json} (contract: tv-launcher-themes/schema/theme.schema.json).
 * Every field has a default and every value is clamped, so a hand-edited or partial file still
 * gives a usable home screen. Unknown values fall back to the default instead of failing.
 */
final class Theme {

    /** Contract version this launcher understands. Newer files are read with the same rules. */
    static final int SCHEMA_VERSION = 1;
    static final String DEFAULT_ID = "default";

    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]{0,39}");
    private static final Pattern ASSET = Pattern.compile("[a-z0-9_-]{1,40}\\.(png|jpg|jpeg|webp)");
    private static final Pattern HEX = Pattern.compile("#[0-9a-fA-F]{6}");

    enum Layout { CLASSIC, ROWS, GRID, MINIMAL, SIDEBAR }

    enum Material { SOLID, GLASS, CLEAR }

    enum Shape { SQUARE, ROUNDED, ROUND }

    enum Focus { SCALE, LIFT, GLOW, OUTLINE }

    enum Font { OUTFIT, SANS, SERIF, MONO, CONDENSED }

    enum MotionStyle { NONE, SMOOTH, SPRINGY }

    enum ClockSize { SMALL, NORMAL, LARGE }

    enum Labels { FOCUS, ALWAYS, NEVER }

    enum BackgroundType { SOLID, GRADIENT, IMAGE, PHOTOS }

    String id = DEFAULT_ID;
    String name = "Clásico";
    Layout layout = Layout.CLASSIC;

    int background = Color.BLACK;
    int surface = 0xFF151517;
    int text = Color.WHITE;
    /** Null means "auto": the focused app's banner colour. */
    @Nullable
    Integer accent;

    BackgroundType backgroundType = BackgroundType.PHOTOS;
    int[] gradient = {0xFF000000, 0xFF000000};
    int gradientAngle = 90;
    /** File name inside the theme folder, already validated. */
    @Nullable
    String backgroundImage;
    int blur;
    float veil = 0.55f;

    Material material = Material.SOLID;
    Shape shape = Shape.ROUNDED;
    Focus focus = Focus.LIFT;
    Font font = Font.OUTFIT;
    MotionStyle motion = MotionStyle.SMOOTH;
    boolean clockVisible = true;
    ClockSize clockSize = ClockSize.NORMAL;
    Labels labels = Labels.FOCUS;
    int columns = 4;
    boolean glow = true;

    static boolean isValidId(@Nullable String id) {
        return id != null && ID.matcher(id).matches();
    }

    /** The built-in look, also used when a theme cannot be read. */
    static Theme defaults() {
        return new Theme();
    }

    static Theme parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        Theme theme = new Theme();
        String id = root.optString("id", "");
        if (!isValidId(id)) {
            throw new JSONException("invalid id");
        }
        theme.id = id;
        theme.name = limit(root.optString("name", id), 40);
        theme.layout = pick(Layout.class, root.optString("layout"), Layout.CLASSIC);
        theme.material = pick(Material.class, root.optString("material"), theme.material);
        theme.shape = pick(Shape.class, root.optString("shape"), theme.shape);
        theme.focus = pick(Focus.class, root.optString("focus"), theme.focus);
        theme.font = pick(Font.class, root.optString("font"), theme.font);
        theme.motion = pick(MotionStyle.class, root.optString("motion"), theme.motion);
        theme.labels = pick(Labels.class, root.optString("labels"), theme.labels);
        theme.columns = clamp(root.optInt("columns", theme.columns), 3, 6);
        theme.glow = root.optBoolean("glow", theme.glow);

        JSONObject colors = root.optJSONObject("colors");
        if (colors != null) {
            theme.background = color(colors.optString("background"), theme.background);
            theme.surface = color(colors.optString("surface"), theme.surface);
            theme.text = color(colors.optString("text"), theme.text);
            String accent = colors.optString("accent", "auto");
            theme.accent = "auto".equals(accent) ? null : color(accent, Color.WHITE);
        }

        JSONObject background = root.optJSONObject("background");
        if (background != null) {
            theme.backgroundType = pick(BackgroundType.class, background.optString("type"), theme.backgroundType);
            JSONArray stops = background.optJSONArray("colors");
            if (stops != null && stops.length() >= 2) {
                theme.gradient = new int[] {
                        color(stops.optString(0), theme.background),
                        color(stops.optString(1), theme.background),
                };
            }
            theme.gradientAngle = clamp(background.optInt("angle", theme.gradientAngle), 0, 359);
            String image = background.optString("image", "");
            theme.backgroundImage = ASSET.matcher(image).matches() ? image : null;
            theme.blur = clamp(background.optInt("blur", 0), 0, 25);
            theme.veil = (float) Math.max(0, Math.min(0.9, background.optDouble("veil", theme.veil)));
        }
        if (theme.backgroundType == BackgroundType.IMAGE && theme.backgroundImage == null) {
            theme.backgroundType = BackgroundType.SOLID;
        }

        JSONObject clock = root.optJSONObject("clock");
        if (clock != null) {
            theme.clockVisible = clock.optBoolean("visible", true);
            theme.clockSize = pick(ClockSize.class, clock.optString("size"), theme.clockSize);
        }
        return theme;
    }

    /** Light page (e.g. a paper theme): shadows and glows switch to dark so they stay visible. */
    boolean isLight() {
        return androidx.core.graphics.ColorUtils.calculateLuminance(background) > 0.5;
    }

    /** Secondary text: the text colour at 70%. */
    int textSecondary() {
        return withAlpha(text, 0.7f);
    }

    int textTertiary() {
        return withAlpha(text, 0.55f);
    }

    static int withAlpha(int color, float alpha) {
        return (Math.round(alpha * 255) << 24) | (color & 0x00FFFFFF);
    }

    private static <E extends Enum<E>> E pick(Class<E> type, @Nullable String value, E fallback) {
        if (value == null || value.isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    private static int color(@Nullable String value, int fallback) {
        return value != null && HEX.matcher(value).matches() ? Color.parseColor(value) : fallback;
    }

    private static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static String limit(String value, int max) {
        return value.length() > max ? value.substring(0, max) : value;
    }
}

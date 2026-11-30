package com.limelight.pocket.ui;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;

import com.limelight.R;
import com.limelight.pocket.PocketPrefs;

/**
 * The accent color (Settings > System > Accent) applied to the console's focus and highlight
 * drawables. White keeps the original mono glass look.
 */
public final class PocketTheme {
    private PocketTheme() {}

    /** Accent presets: white, ice, mint, lilac, rose, amber. */
    public static final int[] ACCENTS = {0xFFFFFFFF, 0xFF9FD8FF, 0xFF86F0C8, 0xFFC3B2FF, 0xFFFF9EBE, 0xFFFFC978,
            0xFFFF8F7A, 0xFFC8F27A, 0xFF6FE6F0, 0xFF9E8CFF, 0xFF4CFF8F, 0xFF3D8BFF};

    /** A whole look in one choice: accent, background, material and sound set. */
    public static final class Preset {
        public final int name;
        public final int accent;
        public final String backdrop;
        public final boolean frost;
        public final String sounds;
        /** Home's layout that comes with it (null: leave it as it is). */
        public final String layout;
        /** How the focused card shows (null: leave it as it is). */
        public final String focus;

        Preset(int name, int accent, String backdrop, boolean frost, String sounds) {
            this(name, accent, backdrop, frost, sounds, null, null);
        }

        Preset(int name, int accent, String backdrop, boolean frost, String sounds, String layout) {
            this(name, accent, backdrop, frost, sounds, layout, null);
        }

        Preset(int name, int accent, String backdrop, boolean frost, String sounds, String layout, String focus) {
            this.name = name;
            this.accent = accent;
            this.backdrop = backdrop;
            this.frost = frost;
            this.sounds = sounds;
            this.layout = layout;
            this.focus = focus;
        }
    }

    public static final Preset[] THEMES = {
            new Preset(R.string.pocket_theme_nexus, 0xFFFFFFFF, PocketPrefs.BACKDROP_AMBIENT, true, "aurora"),
            new Preset(R.string.pocket_theme_midnight, 0xFF9FD8FF, PocketPrefs.BACKDROP_BLACK, true, "crystal"),
            new Preset(R.string.pocket_theme_aurora, 0xFF86F0C8, PocketPrefs.BACKDROP_GLOW, true, "aurora"),
            new Preset(R.string.pocket_theme_sakura, 0xFFFF9EBE, PocketPrefs.BACKDROP_AMBIENT, true, "soft"),
            new Preset(R.string.pocket_theme_ember, 0xFFFFC978, PocketPrefs.BACKDROP_GLOW, true, "glass"),
            new Preset(R.string.pocket_theme_neon, 0xFF4CFF8F, PocketPrefs.BACKDROP_BLACK, false, "tactile"),
            new Preset(R.string.pocket_theme_arcade, 0xFF9E8CFF, PocketPrefs.BACKDROP_ART, false, "retro"),
            new Preset(R.string.pocket_theme_ocean, 0xFF6FE6F0, PocketPrefs.BACKDROP_ART, true, "crystal"),
            new Preset(R.string.pocket_theme_mono, 0xFFFFFFFF, PocketPrefs.BACKDROP_BLACK, false, "crisp"),
            // PlayStation Portal: its blue, the game's art behind everything, and Home laid out
            // its way (the tiles at the top, the game at the bottom)
            new Preset(R.string.pocket_theme_portal, 0xFF3D8BFF, PocketPrefs.BACKDROP_ART, true, "crystal", "portal"),
            // Glass, as Apple TV: wide cards under the game's own art, frosted glass, and a focus
            // that lifts the card (no ring around it)
            new Preset(R.string.pocket_theme_glass_tv, 0xFFF5F5F7, PocketPrefs.BACKDROP_ART, true, "glass", "wide",
                    PocketPrefs.FOCUS_ZOOM),
            // Console, as a PS5: a row of small tiles, the game's art filling the screen
            new Preset(R.string.pocket_theme_console, 0xFFE6EEFA, PocketPrefs.BACKDROP_ART, false, "crystal", "tiles",
                    PocketPrefs.FOCUS_RING_ZOOM),
            // Grid, as an Xbox: covers in a grid, its green
            new Preset(R.string.pocket_theme_grid, 0xFF2ECC40, PocketPrefs.BACKDROP_AMBIENT, true, "tactile", "grid_covers",
                    PocketPrefs.FOCUS_RING_ZOOM),
            // Minimal, as a Switch: plain black, round tiles, a thin ring
            new Preset(R.string.pocket_theme_minimal, 0xFFFF4D5A, PocketPrefs.BACKDROP_BLACK, false, "crisp", "tiles",
                    PocketPrefs.FOCUS_RING),
            // Deck, as a Steam Deck: covers on a shelf, its blue
            new Preset(R.string.pocket_theme_deck, 0xFF1A9FFF, PocketPrefs.BACKDROP_AMBIENT, true, "soft", "covers",
                    PocketPrefs.FOCUS_RING_ZOOM),
    };

    /** Which theme the current settings match, or -1 when they've been mixed by hand. */
    public static int themeIndex(Context context) {
        return matchingPreset(PocketPrefs.lookAccent(context), PocketPrefs.backdrop(context),
                PocketPrefs.frost(context),
                PocketPrefs.prefs(context).getString(PocketPrefs.KEY_SOUND_STYLE, PocketPrefs.DEFAULT_SOUND_STYLE),
                Layouts.home(context).id, PocketPrefs.focusStyle(context));
    }

    /**
     * The preset a look matches (Theme Studio): colour, backdrop and glass, and the sound, layout
     * and focus where the preset sets them; the most specific match wins. -1: a custom mix.
     */
    public static int matchingPreset(int accent, String backdrop, boolean frost, String sound,
                                     String layout, String focus) {
        int match = -1;
        int best = -1;
        for (int i = 0; i < THEMES.length; i++) {
            Preset t = THEMES[i];
            if (t.accent != accent || !t.backdrop.equals(backdrop) || t.frost != frost
                    || (sound != null && !t.sounds.equals(sound))
                    || (t.layout != null && !t.layout.equals(layout))
                    || (t.focus != null && !t.focus.equals(focus))) {
                continue;
            }
            int specificity = (t.layout != null ? 1 : 0) + (t.focus != null ? 1 : 0);
            if (specificity > best) {
                best = specificity;
                match = i;
            }
        }
        return match;
    }

    public static void applyTheme(Context context, int index) {
        Preset t = THEMES[index];
        PocketPrefs.prefs(context).edit()
                .putInt(PocketPrefs.KEY_ACCENT, t.accent)
                .putString(PocketPrefs.KEY_BACKDROP, t.backdrop)
                .putString(PocketPrefs.KEY_SOUND_STYLE, t.sounds)
                .apply();
        PocketPrefs.setFrost(context, t.frost);
        if (t.layout != null) {
            Layouts.setHome(context, t.layout);
        }
        if (t.focus != null) {
            PocketPrefs.prefs(context).edit().putString(PocketPrefs.KEY_FOCUS_STYLE, t.focus).apply();
        }
    }

    public static int accent(Context context) {
        return PocketPrefs.accentColor(context);
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    private static GradientDrawable shape(float radiusPx, int fill, int strokePx, int strokeColor) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.RECTANGLE);
        d.setCornerRadius(radiusPx);
        d.setColor(fill);
        if (strokePx > 0) {
            d.setStroke(strokePx, strokeColor);
        }
        return d;
    }

    /** Settings row: glass when idle, filled with the accent when focused. */
    public static Drawable row(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        float r = 14 * d;
        int accent = accent(context);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(r, withAlpha(accent, 0xF2), 0, 0));
        s.addState(new int[]{android.R.attr.state_pressed}, shape(r, 0x33FFFFFF, 0, 0));
        s.addState(new int[]{}, new LayerDrawable(new Drawable[]{
                shape(r, 0x12FFFFFF, 0, 0),
                shape(r, 0x00000000, Math.max(1, Math.round(d)), 0x1AFFFFFF)}));
        return s;
    }

    /** A settings row under a FocusGlider: the glider draws the focus, the row only its glass. */
    public static Drawable rowGlide(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        float r = 14 * d;
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(r, 0x00000000, 0, 0));
        s.addState(new int[]{android.R.attr.state_pressed}, shape(r, 0x33FFFFFF, 0, 0));
        s.addState(new int[]{}, new LayerDrawable(new Drawable[]{
                shape(r, 0x12FFFFFF, 0, 0),
                shape(r, 0x00000000, Math.max(1, Math.round(d)), 0x1AFFFFFF)}));
        s.setEnterFadeDuration(160);
        s.setExitFadeDuration(220);
        return s;
    }

    /** A settings tab under a FocusGlider. */
    public static Drawable tabGlide(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        float r = 100 * d;
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(r, 0x00000000, 0, 0));
        s.addState(new int[]{android.R.attr.state_selected}, shape(r, 0x2EFFFFFF, Math.max(1, Math.round(d)), 0x33FFFFFF));
        s.addState(new int[]{}, shape(r, 0x00000000, 0, 0));
        s.setEnterFadeDuration(180);
        s.setExitFadeDuration(180);
        return s;
    }

    /** Settings tab pill. */
    public static Drawable tab(Context context) {
        float d = context.getResources().getDisplayMetrics().density;
        float r = 100 * d;
        int accent = accent(context);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(r, accent, 0, 0));
        s.addState(new int[]{android.R.attr.state_selected}, shape(r, 0x2EFFFFFF, Math.max(1, Math.round(d)), 0x33FFFFFF));
        s.addState(new int[]{}, shape(r, 0x00000000, 0, 0));
        return s;
    }

    /** "On" toggle pill (black when its row is focused, so it stands out on the accent). */
    public static Drawable toggleOn(Context context) {
        float r = 100 * context.getResources().getDisplayMetrics().density;
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(r, 0xFF000000, 0, 0));
        s.addState(new int[]{}, shape(r, accent(context), 0, 0));
        return s;
    }
}

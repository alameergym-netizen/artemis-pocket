package com.limelight.pocket.global;

import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.text.TextUtils;

import com.limelight.R;
import com.limelight.pocket.PocketPrefs;

/**
 * The buttons that work in every game, not just while streaming (an Android game, an
 * emulator): Back and Guide, each with a press, a double press and a hold, set to open Pocket
 * Nexus's Home, Quick Resume, the radial menu, and a few of Android's own things. Read by
 * GlobalButtonEngine, in Pocket Nexus's accessibility service (the only way an app can see
 * the buttons while another app is in front).
 */
public final class GlobalButtons {
    private GlobalButtons() {}

    public static final int BACK = 0;
    public static final int GUIDE = 1;
    public static final int BUTTON_COUNT = 2;

    public static final int TAP = 0;
    public static final int DOUBLE = 1;
    public static final int HOLD = 2;
    public static final int GESTURE_COUNT = 3;

    public static final int RADIAL_SLOTS = 8;

    /** What a button does. */
    public enum Action {
        /** What it does anyway (Back goes back). */
        PASS("pass", R.string.pocket_gb_pass),
        NONE("none", R.string.pocket_act_none),
        HOME("home", R.string.pocket_gb_home),
        QUICK_RESUME("quick", R.string.pocket_launcher_quick),
        RADIAL("radial", R.string.pocket_act_radial),
        LAST_GAME("last", R.string.pocket_gb_last_game),
        RECENTS("recents", R.string.pocket_gb_recents),
        ANDROID_HOME("androidhome", R.string.pocket_act_androidhome),
        BACK("back", R.string.pocket_button_back),
        SCREENSHOT("screenshot", R.string.pocket_gb_screenshot),
        NOTIFICATIONS("notifications", R.string.pocket_gb_notifications),
        QUICK_SETTINGS("qs", R.string.pocket_gb_quick_settings),
        PLAY_PAUSE("playpause", R.string.pocket_act_playpause),
        NEXT_TRACK("next", R.string.pocket_gb_next_track),
        VOLUME_UP("volup", R.string.pocket_act_volup),
        VOLUME_DOWN("voldown", R.string.pocket_act_voldown),
        SETTINGS("settings", R.string.pocket_launcher_settings),
        SEARCH("search", R.string.pocket_search_title),
        FILES("files", R.string.pocket_files_title),
        BROWSER("browser", R.string.pocket_browser_title),
        MUSIC("music", R.string.pocket_music_title),
        /** Alt+Tab: the open apps in a small row, on the one before this; it switches by itself. */
        QUICK_SWITCH("switch", R.string.pocket_qswitch_title),
        /** Answers the newest message (Discord, WhatsApp...) with the controller's keyboard. */
        REPLY("reply", R.string.pocket_gb_reply),
        /** Nexus Control: Wi-Fi, Bluetooth, sleep, brightness, volume, battery... over anything. */
        CONTROL("control", R.string.pocket_gb_control),
        /** RetroArch (its network commands): a state saved / loaded, the slot, speed, pause... */
        RA_SAVE("ra_save", R.string.pocket_ra_save),
        RA_LOAD("ra_load", R.string.pocket_ra_load),
        RA_SLOT_NEXT("ra_slot_next", R.string.pocket_ra_slot_next),
        RA_SLOT_PREV("ra_slot_prev", R.string.pocket_ra_slot_prev),
        RA_FAST_FORWARD("ra_ff", R.string.pocket_ra_ff),
        RA_PAUSE("ra_pause", R.string.pocket_ra_pause),
        RA_MENU("ra_menu", R.string.pocket_ra_menu),
        RA_RESET("ra_reset", R.string.pocket_ra_reset);

        public final String id;
        public final int label;

        Action(String id, int label) {
            this.id = id;
            this.label = label;
        }

        static Action of(String id, Action fallback) {
            if (id != null) {
                for (Action a : values()) {
                    if (a.id.equals(id)) {
                        return a;
                    }
                }
            }
            return fallback;
        }
    }

    /** The actions a button can have (a radial slot: all but the pass-through). */
    public static Action[] choices(boolean radial) {
        if (!radial) {
            return Action.values();
        }
        Action[] all = Action.values();
        Action[] out = new Action[all.length - 1];
        int i = 0;
        for (Action a : all) {
            if (a != Action.PASS) {
                out[i++] = a;
            }
        }
        return out;
    }

    private static final String[] BUTTON_KEYS = {"back", "guide"};
    private static final String[] GESTURE_KEYS = {"tap", "double", "hold"};

    private static final Action[][] DEFAULTS = {
            // Back: goes back; twice: Quick Switch (the app before); held: Nexus Control
            {Action.PASS, Action.QUICK_SWITCH, Action.CONTROL},
            // Guide: Pocket Nexus's Home; twice: Quick Resume; held: the radial menu
            {Action.HOME, Action.QUICK_RESUME, Action.RADIAL},
    };

    private static final Action[] RADIAL_DEFAULTS = {
            Action.HOME,
            Action.QUICK_RESUME,
            Action.SCREENSHOT,
            Action.PLAY_PAUSE,
            Action.NOTIFICATIONS,
            Action.RECENTS,
            Action.CONTROL,
            Action.LAST_GAME,
    };

    public static final String KEY_ENABLED = "pocket_gb_enabled";
    public static final String KEY_DOUBLE_MS = "pocket_gb_double_ms";

    /** On (and the service running): the buttons work in every game. */
    public static boolean enabled(Context c) {
        return PocketPrefs.prefs(c).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context c, boolean on) {
        PocketPrefs.prefs(c).edit().putBoolean(KEY_ENABLED, on).apply();
    }

    /** How quick a double press must be (ms). */
    public static int doubleMs(Context c) {
        return PocketPrefs.prefs(c).getInt(KEY_DOUBLE_MS, 300);
    }

    public static Action get(Context c, int button, int gesture) {
        return Action.of(PocketPrefs.prefs(c).getString("pocket_gb_" + BUTTON_KEYS[button] + "_" + GESTURE_KEYS[gesture],
                null), DEFAULTS[button][gesture]);
    }

    public static void set(Context c, int button, int gesture, Action a) {
        PocketPrefs.prefs(c).edit().putString("pocket_gb_" + BUTTON_KEYS[button] + "_" + GESTURE_KEYS[gesture], a.id).apply();
    }

    public static Action radial(Context c, int slot) {
        return Action.of(PocketPrefs.prefs(c).getString("pocket_gb_radial_" + slot, null), RADIAL_DEFAULTS[slot]);
    }

    public static void setRadial(Context c, int slot, Action a) {
        PocketPrefs.prefs(c).edit().putString("pocket_gb_radial_" + slot, a.id).apply();
    }

    // ---- Each app its own (a game that uses Back or Guide itself: DroidDeck...) ------------

    private static final String KEY_APPS = "pocket_gb_apps";

    private static String appKey(String pkg) {
        return "pocket_gb_app_" + pkg + "_";
    }

    /** The buttons do Pocket Nexus's things while this app is in front (else it gets them all). */
    public static boolean appOn(Context c, String pkg) {
        return pkg == null || PocketPrefs.prefs(c).getBoolean(appKey(pkg) + "on", true);
    }

    public static void setAppOn(Context c, String pkg, boolean on) {
        remember(c, pkg);
        PocketPrefs.prefs(c).edit().putBoolean(appKey(pkg) + "on", on).apply();
    }

    /** This app's own action for the gesture (null: as everywhere). */
    public static Action appOverride(Context c, String pkg, int button, int gesture) {
        if (pkg == null) {
            return null;
        }
        return Action.of(PocketPrefs.prefs(c).getString(appKey(pkg) + BUTTON_KEYS[button] + "_" + GESTURE_KEYS[gesture],
                null), null);
    }

    public static void setAppOverride(Context c, String pkg, int button, int gesture, Action a) {
        remember(c, pkg);
        String k = appKey(pkg) + BUTTON_KEYS[button] + "_" + GESTURE_KEYS[gesture];
        if (a == null) {
            PocketPrefs.prefs(c).edit().remove(k).apply();
        }
        else {
            PocketPrefs.prefs(c).edit().putString(k, a.id).apply();
        }
    }

    /** What the gesture does while pkg is in front (its own, else as everywhere). */
    public static Action get(Context c, String pkg, int button, int gesture) {
        Action own = appOverride(c, pkg, button, gesture);
        return own != null ? own : get(c, button, gesture);
    }

    public static Action appRadialOverride(Context c, String pkg, int slot) {
        if (pkg == null) {
            return null;
        }
        return Action.of(PocketPrefs.prefs(c).getString(appKey(pkg) + "radial_" + slot, null), null);
    }

    public static void setAppRadial(Context c, String pkg, int slot, Action a) {
        remember(c, pkg);
        String k = appKey(pkg) + "radial_" + slot;
        if (a == null) {
            PocketPrefs.prefs(c).edit().remove(k).apply();
        }
        else {
            PocketPrefs.prefs(c).edit().putString(k, a.id).apply();
        }
    }

    /** A slice of the ring opened over pkg (its own, else as everywhere). */
    public static Action radial(Context c, String pkg, int slot) {
        Action own = appRadialOverride(c, pkg, slot);
        return own != null ? own : radial(c, slot);
    }

    /** How many things this app has of its own (0: all as everywhere). */
    public static int appChanges(Context c, String pkg) {
        int n = 0;
        for (int b = 0; b < BUTTON_COUNT; b++) {
            for (int g = 0; g < GESTURE_COUNT; g++) {
                n += appOverride(c, pkg, b, g) != null ? 1 : 0;
            }
        }
        for (int i = 0; i < RADIAL_SLOTS; i++) {
            n += appRadialOverride(c, pkg, i) != null ? 1 : 0;
        }
        return n;
    }

    /** "Off here", "3 changes" or "As everywhere". */
    public static String appSummary(Context c, String pkg) {
        if (!appOn(c, pkg)) {
            return c.getString(R.string.pocket_gba_off_here);
        }
        int n = appChanges(c, pkg);
        return n == 0 ? c.getString(R.string.pocket_gba_as_everywhere) : c.getString(R.string.pocket_gba_changes, n);
    }

    /** The ring RetroArch gets with one press: its states, slots, speed, pause, menu and reset. */
    public static final Action[] RETROARCH_RING = {
            Action.RA_SAVE, Action.RA_SLOT_NEXT, Action.RA_FAST_FORWARD, Action.RA_PAUSE,
            Action.RA_LOAD, Action.RA_SLOT_PREV, Action.RA_RESET, Action.RA_MENU,
    };

    /** Back to as everywhere. */
    public static void resetApp(Context c, String pkg) {
        android.content.SharedPreferences.Editor e = PocketPrefs.prefs(c).edit();
        String prefix = appKey(pkg);
        for (String k : PocketPrefs.prefs(c).getAll().keySet()) {
            if (k.startsWith(prefix)) {
                e.remove(k);
            }
        }
        java.util.Set<String> apps = new java.util.HashSet<>(PocketPrefs.prefs(c).getStringSet(KEY_APPS,
                java.util.Collections.<String>emptySet()));
        apps.remove(pkg);
        e.putStringSet(KEY_APPS, apps).apply();
    }

    /** The apps given rules of their own. */
    public static java.util.Set<String> apps(Context c) {
        return new java.util.HashSet<>(PocketPrefs.prefs(c).getStringSet(KEY_APPS, java.util.Collections.<String>emptySet()));
    }

    private static void remember(Context c, String pkg) {
        java.util.Set<String> apps = apps(c);
        if (apps.add(pkg)) {
            PocketPrefs.prefs(c).edit().putStringSet(KEY_APPS, apps).apply();
        }
    }

    /** Which gesture opens Nexus Control (button * GESTURE_COUNT + gesture; -1: none). */
    public static int controlGesture(Context c) {
        for (int b = 0; b < BUTTON_COUNT; b++) {
            for (int g = 0; g < GESTURE_COUNT; g++) {
                if (get(c, b, g) == Action.CONTROL) {
                    return b * GESTURE_COUNT + g;
                }
            }
        }
        return -1;
    }

    /** Nexus Control on that gesture (-1: on none); the one it was on goes back to its usual. */
    public static void setControlGesture(Context c, int which) {
        for (int b = 0; b < BUTTON_COUNT; b++) {
            for (int g = 0; g < GESTURE_COUNT; g++) {
                int here = b * GESTURE_COUNT + g;
                if (here == which) {
                    set(c, b, g, Action.CONTROL);
                }
                else if (get(c, b, g) == Action.CONTROL) {
                    set(c, b, g, DEFAULTS[b][g] == Action.CONTROL ? (g == HOLD ? Action.RADIAL : Action.NONE) : DEFAULTS[b][g]);
                }
            }
        }
    }

    public static int buttonLabel(int button) {
        return button == BACK ? R.string.pocket_button_back : R.string.pocket_gb_guide;
    }

    public static int gestureLabel(int gesture) {
        switch (gesture) {
            case TAP: return R.string.pocket_gesture_tap;
            case DOUBLE: return R.string.pocket_gesture_double;
            default: return R.string.pocket_gesture_hold;
        }
    }

    /** True when Android has the service switched on (Settings, Accessibility). */
    public static boolean serviceOn(Context c) {
        try {
            String on = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (on == null) {
                return false;
            }
            ComponentName me = new ComponentName(c, com.limelight.KeyboardAccessibilityService.class);
            TextUtils.SimpleStringSplitter split = new TextUtils.SimpleStringSplitter(':');
            split.setString(on);
            for (String s : split) {
                ComponentName cn = ComponentName.unflattenFromString(s);
                if (me.equals(cn)) {
                    return true;
                }
            }
        } catch (RuntimeException ignored) {
        }
        return false;
    }

    /** The icon (a PocketIcons name) of an action, for the ring. */
    public static String icon(Action a) {
        switch (a) {
            case HOME:
                return "GUIDE";
            case QUICK_RESUME:
                return "QUICK_MENU";
            case RADIAL:
                return "RADIAL";
            case LAST_GAME:
                return "RESTART";
            case RECENTS:
                return "ALT_TAB";
            case ANDROID_HOME:
                return "ANDROID_HOME";
            case BACK:
                return "ESC";
            case SCREENSHOT:
                return "SCREENSHOT";
            case NOTIFICATIONS:
                return "LIST";
            case QUICK_SETTINGS:
            case SETTINGS:
            case CONTROL:
                return "SLIDERS";
            case PLAY_PAUSE:
                return "PLAY_PAUSE";
            case SEARCH:
                return "SEARCH";
            case FILES:
                return "FOLDER";
            case BROWSER:
                return "GLOBE";
            case MUSIC:
                return "MUSIC";
            case QUICK_SWITCH:
                return "SWAP";
            case REPLY:
                return "KEYBOARD";
            case NEXT_TRACK:
                return "PLAY";
            case RA_SAVE:
                return "FOLDER";
            case RA_LOAD:
                return "RESTART";
            case RA_SLOT_NEXT:
                return "NEXT";
            case RA_SLOT_PREV:
                return "PREV";
            case RA_FAST_FORWARD:
                return "SPEED";
            case RA_PAUSE:
                return "PAUSE";
            case RA_MENU:
                return "LIST";
            case RA_RESET:
                return "DISCONNECT";
            case VOLUME_UP:
                return "VOLUME_UP";
            case VOLUME_DOWN:
                return "VOLUME_DOWN";
            default:
                return "NONE";
        }
    }
}

package com.limelight.pocket.library;

import android.content.Context;

import com.limelight.pocket.PocketPrefs;
import com.limelight.pocket.home.HomeItem;
import com.limelight.pocket.retro.RetroLibrary;
import com.limelight.pocket.retro.RomScanner;

import java.io.File;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * One favourite mark for a game, whichever way it's played (from Pocket Nexus 2.0). The mark
 * lives where each place already keeps it, so the PC game page, the Retro screen and the Library
 * agree: a PC game in the PC favourites, a ROM in the Retro favourites (ES-DE's own count until
 * unmarked here), and anything else (Android, cloud, GameNative...) in the Library's own.
 */
public final class LibraryFavorites {
    private LibraryFavorites() {
    }

    static final String KEY = "pocket_ul_favorites";

    /** One way's mark. lib: the scanned ROM folder (for ES-DE's favourites; may be null). */
    public static boolean marked(Context c, HomeItem item, RetroLibrary.Library lib) {
        switch (item.kind) {
            case HomeItem.PC:
                return PocketPrefs.isFavorite(c, item.a, item.n);
            case HomeItem.RETRO: {
                RomScanner.Rom rom = rom(item);
                if (lib != null) {
                    return RetroLibrary.isFavorite(c, lib, rom);
                }
                return own(c).contains(item.key()) || retroMarked(c, rom);
            }
            default:
                return own(c).contains(item.key());
        }
    }

    /** A game is a favourite when any of its ways is. */
    public static boolean any(Context c, UniversalLibrary.Game g, RetroLibrary.Library lib) {
        for (UniversalLibrary.Way w : g.ways) {
            if (marked(c, w.item, lib)) {
                return true;
            }
        }
        return false;
    }

    /** Marks (or unmarks) every way of the game, each in its own place. */
    public static void set(Context c, UniversalLibrary.Game g, boolean on) {
        Set<String> own = new HashSet<>(own(c));
        boolean changed = false;
        for (UniversalLibrary.Way w : g.ways) {
            HomeItem i = w.item;
            switch (i.kind) {
                case HomeItem.PC:
                    PocketPrefs.setFavorite(c, i.a, i.n, on);
                    break;
                case HomeItem.RETRO:
                    RetroLibrary.setFavorite(c, rom(i), on);
                    break;
                default:
                    changed |= on ? own.add(i.key()) : own.remove(i.key());
                    break;
            }
        }
        if (changed) {
            PocketPrefs.prefs(c).edit().putStringSet(KEY, own).apply();
        }
        g.favorite = on;
    }

    private static boolean retroMarked(Context c, RomScanner.Rom rom) {
        Set<String> favs = PocketPrefs.prefs(c).getStringSet("pocket_retro_favs", Collections.<String>emptySet());
        return favs.contains(rom.key());
    }

    private static Set<String> own(Context c) {
        return PocketPrefs.prefs(c).getStringSet(KEY, Collections.<String>emptySet());
    }

    private static RomScanner.Rom rom(HomeItem i) {
        return new RomScanner.Rom(i.a, i.b, new File(i.b), false);
    }
}

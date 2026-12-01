package com.limelight.pocket.global;

import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import com.limelight.R;
import com.limelight.pocket.ConsoleActivity;
import com.limelight.pocket.PocketSounds;
import com.limelight.pocket.ui.StreamMenuView;

import java.util.ArrayList;
import java.util.List;

/**
 * One game's (one app's) own rules for Back and Guide outside the stream: off altogether while
 * it's in front (a game, or a tool like DroidDeck, that uses those buttons for its own things),
 * or what each press, double press and hold does there, and the slices of its radial menu.
 * Everything not set here works as it does everywhere.
 */
public final class AppButtonsPanel {
    private AppButtonsPanel() {
    }

    /** "Pocket Nexus buttons" in the app's options, opening its page. */
    public static StreamMenuView.Item item(final ConsoleActivity a, final String pkg, final String label) {
        return StreamMenuView.Item.submenu(a.getString(R.string.pocket_gba_title),
                        () -> a.pushConsolePage(label, page(a, pkg)))
                .withValue(GlobalButtons.appSummary(a, pkg))
                .withIcon("RADIAL");
    }

    /** The page on its own (from Settings). */
    public static void show(ConsoleActivity a, String pkg, String label) {
        PocketSounds.play(a, PocketSounds.OPEN);
        a.showConsolePanel(label, a.getString(R.string.pocket_gba_title), null, page(a, pkg));
    }

    public static List<StreamMenuView.Item> page(final ConsoleActivity a, final String pkg) {
        List<StreamMenuView.Item> items = new ArrayList<>();
        items.add(StreamMenuView.Item.value(a.getString(R.string.pocket_gba_on), onLabel(a, pkg), direction -> {
            boolean on = !GlobalButtons.appOn(a, pkg);
            GlobalButtons.setAppOn(a, pkg, on);
            PocketSounds.play(a, on ? PocketSounds.TOGGLE_ON : PocketSounds.TOGGLE_OFF);
            return onLabel(a, pkg);
        }).withIcon("GAMEPAD"));
        items.add(StreamMenuView.Item.note(a.getString(R.string.pocket_gba_on_note)));

        items.add(StreamMenuView.Item.header(a.getString(R.string.pocket_gba_buttons)));
        final GlobalButtons.Action[] all = GlobalButtons.choices(false);
        for (int b = 0; b < GlobalButtons.BUTTON_COUNT; b++) {
            final int button = b;
            for (int g = 0; g < GlobalButtons.GESTURE_COUNT; g++) {
                final int gesture = g;
                String title = a.getString(GlobalButtons.buttonLabel(button)) + " · "
                        + a.getString(GlobalButtons.gestureLabel(gesture));
                items.add(StreamMenuView.Item.value(title, gestureLabel(a, pkg, button, gesture), direction -> {
                    GlobalButtons.Action now = GlobalButtons.appOverride(a, pkg, button, gesture);
                    GlobalButtons.setAppOverride(a, pkg, button, gesture, step(all, now, direction));
                    PocketSounds.play(a, PocketSounds.NAV);
                    return gestureLabel(a, pkg, button, gesture);
                }));
            }
        }

        items.add(StreamMenuView.Item.header(a.getString(R.string.pocket_gba_radial)));
        if (com.limelight.pocket.retro.RetroArchCommands.isRetroArch(pkg)) {
            items.add(StreamMenuView.Item.action(a.getString(R.string.pocket_ra_ring), () -> {
                for (int i = 0; i < GlobalButtons.RADIAL_SLOTS && i < GlobalButtons.RETROARCH_RING.length; i++) {
                    GlobalButtons.setAppRadial(a, pkg, i, GlobalButtons.RETROARCH_RING[i]);
                }
                PocketSounds.play(a, PocketSounds.TOGGLE_ON);
                android.widget.Toast.makeText(a, R.string.pocket_ra_ring_done, android.widget.Toast.LENGTH_LONG).show();
            }).withIcon("GAMEPAD"));
        }
        final GlobalButtons.Action[] slices = GlobalButtons.choices(true);
        for (int i = 0; i < GlobalButtons.RADIAL_SLOTS; i++) {
            final int slot = i;
            items.add(StreamMenuView.Item.value(a.getString(R.string.pocket_gba_slice, slot + 1),
                    sliceLabel(a, pkg, slot), direction -> {
                        GlobalButtons.Action now = GlobalButtons.appRadialOverride(a, pkg, slot);
                        GlobalButtons.setAppRadial(a, pkg, slot, step(slices, now, direction));
                        PocketSounds.play(a, PocketSounds.NAV);
                        return sliceLabel(a, pkg, slot);
                    }));
        }

        items.add(StreamMenuView.Item.confirm(a.getString(R.string.pocket_gba_reset), () -> {
            GlobalButtons.resetApp(a, pkg);
            PocketSounds.play(a, PocketSounds.TOGGLE_OFF);
        }).withIcon("RESTART"));
        return items;
    }

    /** The next one along (null, "as everywhere", sits before the first). */
    private static GlobalButtons.Action step(GlobalButtons.Action[] list, GlobalButtons.Action now, int direction) {
        int i = -1;
        for (int k = 0; k < list.length; k++) {
            if (list[k] == now) {
                i = k;
            }
        }
        int n = list.length + 1; // index 0 is "as everywhere"
        int pos = ((i + 1) + (direction < 0 ? -1 : 1) + n) % n;
        return pos == 0 ? null : list[pos - 1];
    }

    private static String onLabel(ConsoleActivity a, String pkg) {
        return a.getString(GlobalButtons.appOn(a, pkg) ? R.string.pocket_gba_on_yes : R.string.pocket_gba_on_no);
    }

    private static String gestureLabel(ConsoleActivity a, String pkg, int button, int gesture) {
        GlobalButtons.Action own = GlobalButtons.appOverride(a, pkg, button, gesture);
        if (own != null) {
            return a.getString(own.label);
        }
        return a.getString(R.string.pocket_gba_usual, a.getString(GlobalButtons.get(a, button, gesture).label));
    }

    private static String sliceLabel(ConsoleActivity a, String pkg, int slot) {
        GlobalButtons.Action own = GlobalButtons.appRadialOverride(a, pkg, slot);
        if (own != null) {
            return a.getString(own.label);
        }
        return a.getString(R.string.pocket_gba_usual, a.getString(GlobalButtons.radial(a, slot).label));
    }

    /** An app's name, from its package. */
    public static String labelOf(android.content.Context c, String pkg) {
        try {
            PackageManager pm = c.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            return l != null ? l.toString() : pkg;
        } catch (Exception e) {
            return pkg;
        }
    }
}

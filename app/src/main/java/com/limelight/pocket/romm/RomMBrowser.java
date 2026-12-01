package com.limelight.pocket.romm;

import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.pocket.ConsoleActivity;
import com.limelight.pocket.PocketSounds;
import com.limelight.pocket.ui.StreamMenuView;
import com.limelight.pocket.ui.TextPrompt;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Your RomM server's games, with the controller: its platforms, each one's games (a page at a
 * time, or searched), and a game's page, where A downloads it into the ROM folder.
 */
public final class RomMBrowser {

    private final ConsoleActivity screen;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean busy;

    public RomMBrowser(ConsoleActivity screen) {
        this.screen = screen;
    }

    /** Asks for the server, the user and the password, then opens it. */
    public void signIn() {
        TextPrompt.show(screen, screen.getString(R.string.pocket_romm_server), screen.getString(R.string.pocket_romm_server_help),
                RomMServer.url(screen), "http://192.168.1.10:8080", address -> {
                    final String url = RomMServer.normalize(address);
                    if (url == null) {
                        Toast.makeText(screen, R.string.pocket_romm_bad_server, Toast.LENGTH_LONG).show();
                        return;
                    }
                    TextPrompt.show(screen, screen.getString(R.string.pocket_romm_user), screen.getString(R.string.pocket_romm_user_help),
                            RomMServer.user(screen), null, user ->
                                    TextPrompt.show(screen, screen.getString(R.string.pocket_romm_pass), null, "", null, true, pass -> {
                                        RomMServer.save(screen, url, user.trim(), pass);
                                        open();
                                    }));
                });
    }

    /** The platforms (asks to sign in first if there's no server yet). */
    public void open() {
        if (!RomMServer.configured(screen)) {
            signIn();
            return;
        }
        if (busy) {
            return;
        }
        busy = true;
        Toast.makeText(screen, R.string.pocket_romm_loading, Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            List<RomMServer.Platform> list = null;
            RomMServer.Failed failed = null;
            try {
                list = RomMServer.platforms(screen);
            } catch (RomMServer.Failed f) {
                failed = f;
            }
            final List<RomMServer.Platform> got = list;
            final RomMServer.Failed error = failed;
            main.post(() -> {
                busy = false;
                if (screen.isFinishing()) {
                    return;
                }
                if (error != null) {
                    fail(error);
                    return;
                }
                showPlatforms(got);
            });
        }, "pocket-romm").start();
    }

    private void showPlatforms(List<RomMServer.Platform> list) {
        List<StreamMenuView.Item> items = new ArrayList<>();
        items.add(StreamMenuView.Item.submenu(screen.getString(R.string.pocket_romm_search), () -> search(0, null))
                .withIcon("SEARCH"));
        items.add(StreamMenuView.Item.header(screen.getString(R.string.pocket_romm_platforms)));
        if (list.isEmpty()) {
            items.add(StreamMenuView.Item.note(screen.getString(R.string.pocket_romm_empty)));
        }
        for (final RomMServer.Platform p : list) {
            StreamMenuView.Item it = StreamMenuView.Item.submenu(p.name, () -> load(p.id, p.name, null, 0));
            if (p.count > 0) {
                it.withValue(Integer.toString(p.count));
            }
            items.add(it);
        }
        items.add(StreamMenuView.Item.header(screen.getString(R.string.pocket_romm_server_header)));
        items.add(StreamMenuView.Item.action(screen.getString(R.string.pocket_romm_change), this::signIn).withIcon("GEAR"));
        PocketSounds.play(screen, PocketSounds.OPEN);
        screen.showConsolePanel(screen.getString(R.string.pocket_romm_title), RomMServer.url(screen), null, items);
    }

    private void search(final long platform, final String platformName) {
        TextPrompt.show(screen, screen.getString(R.string.pocket_romm_search), null, "", null, text -> {
            String q = text.trim();
            if (!q.isEmpty()) {
                load(platform, platformName != null ? platformName + " · " + q : q, q, 0);
            }
        });
    }

    /** A page of games, pushed once it's read. */
    private void load(final long platform, final String title, final String search, final int offset) {
        if (busy) {
            return;
        }
        busy = true;
        new Thread(() -> {
            RomMServer.Page page = null;
            RomMServer.Failed failed = null;
            try {
                page = RomMServer.roms(screen, platform, search, offset);
            } catch (RomMServer.Failed f) {
                failed = f;
            }
            final RomMServer.Page got = page;
            final RomMServer.Failed error = failed;
            main.post(() -> {
                busy = false;
                if (screen.isFinishing()) {
                    return;
                }
                if (error != null) {
                    fail(error);
                    return;
                }
                showPage(platform, title, search, got);
            });
        }, "pocket-romm").start();
    }

    private void showPage(final long platform, final String title, final String search, final RomMServer.Page page) {
        List<StreamMenuView.Item> items = new ArrayList<>();
        if (search == null && platform > 0 && page.offset == 0) {
            items.add(StreamMenuView.Item.submenu(screen.getString(R.string.pocket_romm_search_here), () -> search(platform, title))
                    .withIcon("SEARCH"));
        }
        if (page.roms.isEmpty()) {
            items.add(StreamMenuView.Item.note(screen.getString(R.string.pocket_romm_none)));
        }
        else {
            items.add(StreamMenuView.Item.note(screen.getString(R.string.pocket_romm_count,
                    page.offset + 1, page.offset + page.roms.size(), page.total)));
        }
        for (final RomMServer.Rom r : page.roms) {
            File t = RomMDownloads.target(screen, r);
            boolean have = t != null && t.exists();
            items.add(StreamMenuView.Item.submenu((have ? "✓  " : "") + r.name, () -> showRom(r))
                    .withValue(r.bytes > 0 ? Formatter.formatShortFileSize(screen, r.bytes) : null));
        }
        if (page.more()) {
            items.add(StreamMenuView.Item.submenu(screen.getString(R.string.pocket_romm_more),
                    () -> load(platform, title, search, page.offset + page.roms.size())).withIcon("NEXT"));
        }
        PocketSounds.play(screen, PocketSounds.NAV);
        if (screen.isConsolePanelShowing()) {
            screen.pushConsolePage(title, items);
        }
        else {
            screen.showConsolePanel(screen.getString(R.string.pocket_romm_title), title, null, items);
        }
    }

    private void showRom(final RomMServer.Rom r) {
        List<StreamMenuView.Item> items = new ArrayList<>();
        if (!r.platform.isEmpty()) {
            items.add(StreamMenuView.Item.info(screen.getString(R.string.pocket_romm_platform), r.platform));
        }
        items.add(StreamMenuView.Item.info(screen.getString(R.string.pocket_romm_file), r.saveName()));
        if (r.bytes > 0) {
            items.add(StreamMenuView.Item.info(screen.getString(R.string.pocket_romm_size),
                    Formatter.formatShortFileSize(screen, r.bytes)));
        }
        final File t = RomMDownloads.target(screen, r);
        if (t == null) {
            items.add(StreamMenuView.Item.note(screen.getString(R.string.pocket_romm_no_root)));
        }
        else if (t.exists()) {
            items.add(StreamMenuView.Item.note(screen.getString(R.string.pocket_romm_have, t.getParentFile().getName())));
        }
        else {
            items.add(StreamMenuView.Item.info(screen.getString(R.string.pocket_romm_goes_to),
                    t.getParentFile().getName() + "/"));
        }
        if (r.multi) {
            items.add(StreamMenuView.Item.note(screen.getString(R.string.pocket_romm_multi)));
        }
        if (t == null || !t.exists()) {
            items.add(StreamMenuView.Item.action(screen.getString(R.string.pocket_romm_download), () -> {
                boolean ok = RomMDownloads.start(screen, r);
                PocketSounds.play(screen, ok ? PocketSounds.SELECT : PocketSounds.ERROR);
                Toast.makeText(screen, ok ? screen.getString(R.string.pocket_romm_downloading, r.name)
                        : screen.getString(R.string.pocket_romm_dl_failed, r.name), Toast.LENGTH_LONG).show();
            }).withIcon("FOLDER"));
        }
        if (!r.summary.isEmpty()) {
            items.add(StreamMenuView.Item.note(r.summary.length() > 400 ? r.summary.substring(0, 400) + "…" : r.summary));
        }
        screen.pushConsolePage(r.name, items);
    }

    private void fail(RomMServer.Failed f) {
        int msg = f.status == 401 || f.status == 403 ? R.string.pocket_romm_refused
                : f.status == 0 ? R.string.pocket_romm_unreachable : R.string.pocket_romm_odd;
        PocketSounds.play(screen, PocketSounds.ERROR);
        Toast.makeText(screen, screen.getString(msg, f.status), Toast.LENGTH_LONG).show();
    }
}

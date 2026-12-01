package com.limelight.pocket.romm;

import android.app.DownloadManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.limelight.R;
import com.limelight.pocket.PocketPrefs;
import com.limelight.pocket.retro.RetroLibrary;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * A game from RomM onto the handheld: Android's downloader fetches it (its progress in the
 * notifications, and it carries on if Pocket Nexus closes), then it moves into the ROM folder,
 * in the platform's own folder (gba, psx, ps2...), where the Retro section finds it.
 */
public final class RomMDownloads extends BroadcastReceiver {

    private static final String KEY_PENDING = "pocket_romm_pending";
    private static final String SUB = "PocketNexus RomM";

    /** Starts the download; false if it couldn't. */
    public static boolean start(Context context, RomMServer.Rom r) {
        Context c = context.getApplicationContext();
        try {
            String name = r.saveName();
            DownloadManager.Request q = new DownloadManager.Request(Uri.parse(RomMServer.contentUrl(c, r)))
                    .setTitle(r.name)
                    .setDescription(r.platform.isEmpty() ? "RomM" : "RomM · " + r.platform)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, SUB + "/" + name);
            String auth = RomMServer.auth(c);
            if (auth != null) {
                q.addRequestHeader("Authorization", auth);
            }
            DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
            if (dm == null) {
                return false;
            }
            long id = dm.enqueue(q);
            Set<String> pending = new HashSet<>(PocketPrefs.prefs(c).getStringSet(KEY_PENDING, Collections.<String>emptySet()));
            pending.add(id + "\t" + r.folder + "\t" + name);
            PocketPrefs.prefs(c).edit().putStringSet(KEY_PENDING, pending).apply();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** Where the game goes in the ROM folder (null: no ROM folder). */
    public static File target(Context c, RomMServer.Rom r) {
        File root = RetroLibrary.romRoot(c);
        if (root == null || r.folder.isEmpty()) {
            return null;
        }
        return new File(folder(root, r.folder), r.saveName());
    }

    /** The platform's folder in the ROM folder (an existing one in any case, else a new one). */
    private static File folder(File root, String name) {
        File[] dirs = root.listFiles(File::isDirectory);
        if (dirs != null) {
            for (File d : dirs) {
                if (d.getName().equalsIgnoreCase(name)) {
                    return d;
                }
            }
        }
        return new File(root, name);
    }

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) {
            return;
        }
        final long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
        final Context c = context.getApplicationContext();
        Set<String> pending = PocketPrefs.prefs(c).getStringSet(KEY_PENDING, Collections.<String>emptySet());
        String mine = null;
        for (String p : pending) {
            if (p.startsWith(id + "\t")) {
                mine = p;
            }
        }
        if (mine == null) {
            return;
        }
        Set<String> left = new HashSet<>(pending);
        left.remove(mine);
        PocketPrefs.prefs(c).edit().putStringSet(KEY_PENDING, left).apply();
        final String[] parts = mine.split("\t", -1);
        if (parts.length < 3) {
            return;
        }
        final PendingResult result = goAsync();
        new Thread(() -> {
            String message;
            try {
                message = finish(c, id, parts[1], parts[2]);
            } catch (RuntimeException e) {
                message = c.getString(R.string.pocket_romm_dl_failed, parts[2]);
            }
            final String m = message;
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(c, m, Toast.LENGTH_LONG).show());
            result.finish();
        }, "pocket-romm-move").start();
    }

    private static String finish(Context c, long id, String platformFolder, String name) {
        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        if (dm == null) {
            return c.getString(R.string.pocket_romm_dl_failed, name);
        }
        int status = -1;
        try (Cursor cur = dm.query(new DownloadManager.Query().setFilterById(id))) {
            if (cur != null && cur.moveToFirst()) {
                status = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
            }
        }
        if (status != DownloadManager.STATUS_SUCCESSFUL) {
            return c.getString(R.string.pocket_romm_dl_failed, name);
        }
        File got = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), SUB + "/" + name);
        File root = RetroLibrary.romRoot(c);
        if (root == null || platformFolder.isEmpty() || !got.isFile()) {
            return c.getString(R.string.pocket_romm_dl_in_downloads, name);
        }
        File dir = folder(root, platformFolder);
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        File to = new File(dir, name);
        if (got.renameTo(to) || copy(got, to)) {
            //noinspection ResultOfMethodCallIgnored
            got.delete();
            return c.getString(R.string.pocket_romm_dl_done, name, dir.getName());
        }
        return c.getString(R.string.pocket_romm_dl_in_downloads, name);
    }

    private static boolean copy(File from, File to) {
        File part = new File(to.getPath() + ".part");
        try (InputStream in = new FileInputStream(from); OutputStream out = new FileOutputStream(part)) {
            byte[] buf = new byte[1 << 20];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            part.delete();
            return false;
        }
        return part.renameTo(to);
    }
}

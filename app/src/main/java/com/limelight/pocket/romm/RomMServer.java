package com.limelight.pocket.romm;

import android.content.Context;
import android.util.Base64;

import com.limelight.pocket.PocketPrefs;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Your own RomM server (a self-hosted ROM library): its platforms, its games, and the address
 * a game's file downloads from. Signs in with your RomM user (HTTP Basic, as RomM's API allows);
 * the address and the user are kept in Pocket Nexus's private settings. Never on the main thread.
 */
public final class RomMServer {

    static final String KEY_URL = "pocket_romm_url";
    static final String KEY_USER = "pocket_romm_user";
    static final String KEY_PASS = "pocket_romm_pass";
    static final int PAGE = 50;
    private static final int MAX_JSON = 8 * 1024 * 1024;

    public static final class Failed extends Exception {
        private static final long serialVersionUID = 1L;
        /** 0: can't reach it; 401/403: the user is refused; else the HTTP status. */
        public final int status;

        Failed(int status) {
            this.status = status;
        }
    }

    public static final class Platform {
        public final long id;
        public final String name;
        public final String folder;
        public final int count;

        Platform(long id, String name, String folder, int count) {
            this.id = id;
            this.name = name;
            this.folder = folder;
            this.count = count;
        }
    }

    public static final class Rom {
        public final long id;
        public final String name;
        /** The file's name on the server (what it's saved as). */
        public final String file;
        public final String folder;
        public final String platform;
        public final long bytes;
        /** Several files: the server gives them as one zip. */
        public final boolean multi;
        public final String summary;

        Rom(long id, String name, String file, String folder, String platform, long bytes, boolean multi, String summary) {
            this.id = id;
            this.name = name;
            this.file = file;
            this.folder = folder;
            this.platform = platform;
            this.bytes = bytes;
            this.multi = multi;
            this.summary = summary;
        }

        /** What it's saved as in the ROM folder. */
        public String saveName() {
            return multi && !file.toLowerCase(Locale.ROOT).endsWith(".zip") ? file + ".zip" : file;
        }
    }

    public static final class Page {
        public final List<Rom> roms;
        public final int offset;
        public final int total;

        Page(List<Rom> roms, int offset, int total) {
            this.roms = roms;
            this.offset = offset;
            this.total = total;
        }

        public boolean more() {
            return offset + roms.size() < total;
        }
    }

    private RomMServer() {
    }

    // ---- The sign-in ----------------------------------------------------------------------------

    public static boolean configured(Context c) {
        return !url(c).isEmpty();
    }

    public static String url(Context c) {
        return PocketPrefs.prefs(c).getString(KEY_URL, "");
    }

    public static String user(Context c) {
        return PocketPrefs.prefs(c).getString(KEY_USER, "");
    }

    /** "http(s)://host[:port][/path]", without a trailing slash; null if it isn't one. */
    public static String normalize(String address) {
        String a = address == null ? "" : address.trim();
        if (a.isEmpty()) {
            return null;
        }
        if (!a.startsWith("http://") && !a.startsWith("https://")) {
            a = "http://" + a;
        }
        while (a.endsWith("/")) {
            a = a.substring(0, a.length() - 1);
        }
        try {
            URL u = new URL(a);
            if (u.getHost() == null || u.getHost().isEmpty() || u.getQuery() != null) {
                return null;
            }
        } catch (IOException e) {
            return null;
        }
        return a;
    }

    public static void save(Context c, String url, String user, String pass) {
        PocketPrefs.prefs(c).edit().putString(KEY_URL, url).putString(KEY_USER, user).putString(KEY_PASS, pass).apply();
    }

    public static void forget(Context c) {
        PocketPrefs.prefs(c).edit().remove(KEY_URL).remove(KEY_USER).remove(KEY_PASS).apply();
    }

    /** The Authorization header (null: no user given). */
    public static String auth(Context c) {
        String u = user(c);
        if (u.isEmpty()) {
            return null;
        }
        String p = PocketPrefs.prefs(c).getString(KEY_PASS, "");
        return "Basic " + Base64.encodeToString((u + ":" + p).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    // ---- Reading --------------------------------------------------------------------------------

    public static List<Platform> platforms(Context c) throws Failed {
        Object json = get(c, "/api/platforms");
        JSONArray a = json instanceof JSONArray ? (JSONArray) json
                : ((JSONObject) json).optJSONArray("items");
        List<Platform> out = new ArrayList<>();
        if (a == null) {
            return out;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONObject p = a.optJSONObject(i);
            if (p == null) {
                continue;
            }
            int count = p.optInt("rom_count", -1);
            if (count == 0) {
                continue;
            }
            String name = text(p, "display_name");
            if (name.isEmpty()) {
                name = text(p, "custom_name");
            }
            if (name.isEmpty()) {
                name = text(p, "name");
            }
            String folder = text(p, "fs_slug");
            if (folder.isEmpty()) {
                folder = text(p, "slug");
            }
            out.add(new Platform(p.optLong("id"), name.isEmpty() ? folder : name, folder, count));
        }
        java.util.Collections.sort(out, (x, y) -> String.CASE_INSENSITIVE_ORDER.compare(x.name, y.name));
        return out;
    }

    /** One page of a platform's games (platform 0: all), optionally searched. */
    public static Page roms(Context c, long platform, String search, int offset) throws Failed {
        StringBuilder q = new StringBuilder("/api/roms?limit=").append(PAGE).append("&offset=").append(offset)
                .append("&order_by=name&order_dir=asc");
        if (platform > 0) {
            q.append("&platform_id=").append(platform).append("&platform_ids=").append(platform);
        }
        if (search != null && !search.isEmpty()) {
            try {
                q.append("&search_term=").append(URLEncoder.encode(search, "UTF-8"));
            } catch (IOException ignored) {
            }
        }
        Object json = get(c, q.toString());
        JSONArray a;
        int total;
        if (json instanceof JSONArray) {
            // Older RomM: the whole list at once
            a = (JSONArray) json;
            total = offset + a.length();
        }
        else {
            JSONObject o = (JSONObject) json;
            a = o.optJSONArray("items");
            total = o.optInt("total", a != null ? offset + a.length() : 0);
        }
        List<Rom> out = new ArrayList<>();
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject r = a.optJSONObject(i);
                if (r == null) {
                    continue;
                }
                String file = text(r, "fs_name");
                if (file.isEmpty() || file.contains("/") || file.contains("\\") || file.startsWith(".")) {
                    continue; // nothing safe to save it as
                }
                String name = text(r, "name");
                if (name.isEmpty()) {
                    name = text(r, "fs_name_no_ext");
                }
                long bytes = r.optLong("fs_size_bytes", r.optLong("file_size_bytes", 0));
                boolean multi = r.optBoolean("multi", r.optBoolean("has_multiple_files", false));
                String folder = text(r, "platform_fs_slug");
                if (folder.isEmpty()) {
                    folder = text(r, "platform_slug");
                }
                String platformName = text(r, "platform_display_name");
                if (platformName.isEmpty()) {
                    platformName = text(r, "platform_name");
                }
                out.add(new Rom(r.optLong("id"), name.isEmpty() ? file : name, file, folder, platformName,
                        bytes, multi, text(r, "summary")));
            }
        }
        return new Page(out, offset, total);
    }

    /** Where a game's file downloads from. */
    public static String contentUrl(Context c, Rom r) {
        String name;
        try {
            name = URLEncoder.encode(r.file, "UTF-8").replace("+", "%20");
        } catch (IOException e) {
            name = r.file;
        }
        return url(c) + "/api/roms/" + r.id + "/content/" + name;
    }

    private static Object get(Context c, String path) throws Failed {
        HttpURLConnection h = null;
        try {
            h = (HttpURLConnection) new URL(url(c) + path).openConnection();
            h.setConnectTimeout(8000);
            h.setReadTimeout(20000);
            h.setRequestProperty("Accept", "application/json");
            String auth = auth(c);
            if (auth != null) {
                h.setRequestProperty("Authorization", auth);
            }
            int status = h.getResponseCode();
            if (status != 200) {
                throw new Failed(status);
            }
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (InputStream in = h.getInputStream()) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (bytes.size() + n > MAX_JSON) {
                        throw new Failed(-1);
                    }
                    bytes.write(buf, 0, n);
                }
            }
            String s = new String(bytes.toByteArray(), StandardCharsets.UTF_8).trim();
            return s.startsWith("[") ? new JSONArray(s) : new JSONObject(s);
        } catch (IOException e) {
            throw new Failed(0);
        } catch (JSONException e) {
            throw new Failed(-1);
        } finally {
            if (h != null) {
                h.disconnect();
            }
        }
    }

    private static String text(JSONObject o, String key) {
        if (o.isNull(key)) {
            return "";
        }
        Object v = o.opt(key);
        return v instanceof String ? ((String) v).replaceAll("[\\p{Cc}]", " ").trim() : "";
    }
}

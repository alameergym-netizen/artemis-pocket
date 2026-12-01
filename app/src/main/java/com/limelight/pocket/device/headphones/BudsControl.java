package com.limelight.pocket.device.headphones;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import com.limelight.R;
import com.limelight.pocket.device.HorizonBudsPolicy;

import java.util.Set;

/**
 * Huawei FreeBuds 7i in Nexus Control: their battery (each bud and the case) and the noise
 * control (off, awareness, or noise cancelling: adaptive, light, balanced, deep), over the buds'
 * own Bluetooth channel, the way Huawei's AI Life app does it (the protocol work of Pocket Nexus
 * 2.0, from LibreBuds and HuaweiPods; see docs/HEADPHONES_PROTOCOL.md). Nothing is sent unless
 * Nexus Control is open; a change is read back from the buds before it's shown as done.
 */
public final class BudsControl {

    public interface Listener {
        void onBudsChanged();
    }

    /** The noise modes offered, in order (left / right steps through them). */
    public static final HeadphonesNoiseControl.Selection[] MODES = {
            HeadphonesNoiseControl.Selection.OFF,
            HeadphonesNoiseControl.Selection.AWARENESS,
            HeadphonesNoiseControl.Selection.ADAPTIVE,
            HeadphonesNoiseControl.Selection.LIGHT,
            HeadphonesNoiseControl.Selection.BALANCED,
            HeadphonesNoiseControl.Selection.DEEP,
    };

    public static final int REQUEST_CODE = 0x6b1;

    private final Context app;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());

    private HeadphonesBluetooth.Session session;
    private boolean writing;
    private BluetoothDevice device;
    private String name;
    /** What's known from the buds themselves (null: not read yet). */
    private HeadphonesReadback.Battery battery;
    private HeadphonesReadback.Noise noise;
    /** A word on what happened last ("Reading…", "Didn't take"...), null when all's well. */
    private String note;

    public BudsControl(Context c, Listener listener) {
        this.app = c.getApplicationContext();
        this.listener = listener;
    }

    // ---- Whether there are FreeBuds 7i at all ---------------------------------------------------

    /** Android 12+: talking to the buds needs "Nearby devices" (Bluetooth connect). */
    public static boolean permitted(Context c) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
                && c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    /** FreeBuds 7i are paired (or, before the permission is given, playing right now). */
    public static boolean present(Context c) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return false;
        }
        Context app = c.getApplicationContext();
        if (permitted(app)) {
            try {
                BluetoothManager bm = (BluetoothManager) app.getSystemService(Context.BLUETOOTH_SERVICE);
                BluetoothAdapter adapter = bm != null ? bm.getAdapter() : null;
                Set<BluetoothDevice> bonded = adapter != null && adapter.isEnabled() ? adapter.getBondedDevices() : null;
                if (bonded != null) {
                    for (BluetoothDevice d : bonded) {
                        if (HorizonBudsPolicy.matches7i(d.getName())) {
                            return true;
                        }
                    }
                }
            } catch (RuntimeException ignored) {
            }
            return false;
        }
        return playingName(app) != null;
    }

    /** The name of FreeBuds 7i Android is playing to (needs no permission). */
    private static String playingName(Context app) {
        try {
            AudioManager am = (AudioManager) app.getSystemService(Context.AUDIO_SERVICE);
            if (am == null) {
                return null;
            }
            for (AudioDeviceInfo o : am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
                int t = o.getType();
                if ((t == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || t == AudioDeviceInfo.TYPE_BLE_HEADSET)
                        && o.getProductName() != null && HorizonBudsPolicy.matches7i(o.getProductName().toString())) {
                    return o.getProductName().toString();
                }
            }
        } catch (RuntimeException ignored) {
        }
        return null;
    }

    // ---- Reading and changing -------------------------------------------------------------------

    /** Reads the battery and the noise mode (a second or two; nothing if busy). */
    public void read() {
        if (session != null || !permitted(app)) {
            listener.onBudsChanged();
            return;
        }
        if (!find()) {
            listener.onBudsChanged();
            return;
        }
        note = app.getString(R.string.pocket_buds_reading);
        writing = false;
        session = HeadphonesBluetooth.start(app, device);
        listener.onBudsChanged();
        main.postDelayed(poll, 150);
    }

    /** Asks the buds for this mode, then reads back what they took. */
    public void set(HeadphonesNoiseControl.Selection s) {
        if (session != null || !permitted(app) || !find()) {
            return;
        }
        note = app.getString(R.string.pocket_buds_setting);
        writing = true;
        session = HeadphonesBluetooth.startNoiseChange(app, device, s);
        listener.onBudsChanged();
        main.postDelayed(poll, 150);
    }

    public void stop() {
        main.removeCallbacks(poll);
        if (session != null) {
            session.cancel();
            session = null;
        }
    }

    public boolean busy() {
        return session != null;
    }

    private boolean find() {
        try {
            HeadphonesDiscovery.Inventory inv = HeadphonesDiscovery.read(app);
            HeadphonesDiscovery.Candidate c = inv.automatic();
            if (c == null) {
                // Paired but not connected (in the case, or with another phone)
                for (HeadphonesDiscovery.Candidate k : inv.candidates) {
                    if (HorizonBudsPolicy.matches7i(k.name)) {
                        name = k.name;
                    }
                }
                device = null;
                battery = null;
                noise = null;
                note = app.getString(R.string.pocket_buds_not_connected);
                return false;
            }
            device = c.device;
            name = c.name;
            return true;
        } catch (RuntimeException e) {
            device = null;
            note = app.getString(R.string.pocket_buds_unavailable);
            return false;
        }
    }

    private final Runnable poll = new Runnable() {
        @Override
        public void run() {
            HeadphonesBluetooth.Session s = session;
            if (s == null) {
                return;
            }
            HeadphonesBluetooth.Result r = s.result();
            if (r.status == HeadphonesBluetooth.Status.READING) {
                main.postDelayed(this, 150);
                return;
            }
            session = null;
            if (r.battery != null) {
                battery = r.battery;
            }
            if (r.noise != null) {
                noise = r.noise;
            }
            switch (r.status) {
                case OBSERVED:
                case WRITE_CONFIRMED:
                case ALREADY_SELECTED:
                    note = null;
                    break;
                case PARTIAL:
                    note = app.getString(R.string.pocket_buds_partial);
                    break;
                case MODEL_UNCONFIRMED:
                    note = app.getString(R.string.pocket_buds_not_7i);
                    break;
                case PERMISSION_REQUIRED:
                    note = app.getString(R.string.pocket_buds_allow);
                    break;
                case WRITE_UNCONFIRMED:
                    note = app.getString(R.string.pocket_buds_not_taken);
                    break;
                case TIMEOUT:
                    note = app.getString(R.string.pocket_buds_timeout);
                    break;
                case BUSY:
                case CANCELLED:
                    note = null;
                    break;
                default:
                    note = app.getString(R.string.pocket_buds_unavailable);
                    break;
            }
            listener.onBudsChanged();
        }
    };

    // ---- In words -------------------------------------------------------------------------------

    public String title() {
        if (name != null) {
            return name;
        }
        String playing = playingName(app);
        return playing != null ? playing : app.getString(R.string.pocket_buds_title);
    }

    /** "L 80% · R 75% · Case 60%", or what's going on. */
    public String detail() {
        if (!permitted(app)) {
            return app.getString(R.string.pocket_buds_allow);
        }
        if (battery == null) {
            return note != null ? note : app.getString(R.string.pocket_buds_press_to_read);
        }
        StringBuilder b = new StringBuilder();
        part(b, "L", battery.left, battery.leftCharging);
        part(b, "R", battery.right, battery.rightCharging);
        part(b, app.getString(R.string.pocket_buds_case), battery.caseLevel, battery.caseCharging);
        if (b.length() == 0 && battery.overall != null) {
            part(b, "", battery.overall, null);
        }
        if (note != null) {
            b.append("  ·  ").append(note);
        }
        return b.toString();
    }

    private static void part(StringBuilder b, String label, Integer level, Boolean charging) {
        if (level == null) {
            return;
        }
        if (b.length() > 0) {
            b.append("  ");
        }
        b.append(label.isEmpty() ? "" : label + " ").append(level).append('%');
        if (Boolean.TRUE.equals(charging)) {
            b.append(" ⚡");
        }
    }

    /** Which of MODES the buds are in now (-1: not known). */
    public int modeIndex() {
        if (noise == null) {
            return -1;
        }
        for (int i = 0; i < MODES.length; i++) {
            if (MODES[i].matches(noise)) {
                return i;
            }
        }
        return -1;
    }

    /** The noise mode they're in, in words ("—" not known yet). */
    public String modeLabel() {
        if (noise == null) {
            return "—";
        }
        int i = modeIndex();
        if (i >= 0) {
            return label(app, MODES[i]);
        }
        return app.getString(noise.mode == HeadphonesReadback.NoiseMode.ANC ? R.string.pocket_buds_anc
                : noise.mode == HeadphonesReadback.NoiseMode.AWARENESS ? R.string.pocket_buds_mode_awareness
                : R.string.pocket_buds_mode_off);
    }

    public boolean connected() {
        return device != null;
    }

    public static String label(Context c, HeadphonesNoiseControl.Selection s) {
        switch (s) {
            case OFF:
                return c.getString(R.string.pocket_buds_mode_off);
            case AWARENESS:
                return c.getString(R.string.pocket_buds_mode_awareness);
            case ADAPTIVE:
                return c.getString(R.string.pocket_buds_mode_adaptive);
            case LIGHT:
                return c.getString(R.string.pocket_buds_mode_light);
            case BALANCED:
                return c.getString(R.string.pocket_buds_mode_balanced);
            case DEEP:
                return c.getString(R.string.pocket_buds_mode_deep);
            default:
                return c.getString(R.string.pocket_buds_anc);
        }
    }
}

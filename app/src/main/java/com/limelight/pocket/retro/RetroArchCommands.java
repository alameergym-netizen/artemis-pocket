package com.limelight.pocket.retro;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import com.limelight.R;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

/**
 * RetroArch, from the radial menu over it: save and load a state, change the slot, fast
 * forward, pause, its menu, reset. RetroArch takes these as "network commands" on its own
 * port (55355, this handheld only) once Settings › Network › Network Commands is on; it's asked
 * first whether a game is running, so a press never goes nowhere without saying why.
 */
public final class RetroArchCommands {

    private static final int PORT = 55355;

    private RetroArchCommands() {
    }

    /** Sends a command (SAVE_STATE, LOAD_STATE...) and says what happened. */
    public static void run(Context context, final String command, final int doneText) {
        final Context c = context.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(() -> {
            String status = ask("GET_STATUS");
            final int msg;
            if (status == null) {
                msg = R.string.pocket_ra_off;
            }
            else if (status.contains("CONTENTLESS")) {
                msg = R.string.pocket_ra_no_game;
            }
            else {
                msg = send(command) ? doneText : R.string.pocket_ra_failed;
            }
            if (msg != 0) {
                main.post(() -> Toast.makeText(c, msg, msg == R.string.pocket_ra_off ? Toast.LENGTH_LONG
                        : Toast.LENGTH_SHORT).show());
            }
        }, "pocket-retroarch").start();
    }

    private static boolean send(String command) {
        try (DatagramSocket s = new DatagramSocket()) {
            byte[] b = command.getBytes(StandardCharsets.US_ASCII);
            s.send(new DatagramPacket(b, b.length, InetAddress.getByName("127.0.0.1"), PORT));
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** A command with an answer (null: RetroArch didn't answer). */
    private static String ask(String command) {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setSoTimeout(450);
            byte[] b = command.getBytes(StandardCharsets.US_ASCII);
            s.send(new DatagramPacket(b, b.length, InetAddress.getByName("127.0.0.1"), PORT));
            byte[] buf = new byte[1024];
            DatagramPacket in = new DatagramPacket(buf, buf.length);
            s.receive(in);
            return new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8);
        } catch (SocketTimeoutException e) {
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    /** RetroArch's app (any of its builds). */
    public static boolean isRetroArch(String pkg) {
        return pkg != null && (pkg.startsWith("com.retroarch") || pkg.equals("org.libretro.retroarch"));
    }
}

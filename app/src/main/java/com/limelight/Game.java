package com.limelight;


import static com.limelight.StartExternalDisplayControlReceiver.requestFocusToExternalDisplayControl;
import static com.limelight.binding.input.KeyboardTranslator.getModifier;
import static com.limelight.utils.ExternalDisplayControlActivity.SECONDARY_SCREEN_NOTIFICATION_ID;
import static com.limelight.utils.ExternalDisplayControlActivity.closeExternalDisplayControl;
import static com.limelight.utils.ServerHelper.getActiveDisplay;
import static com.limelight.utils.ServerHelper.getSecondaryDisplay;

import com.limelight.binding.PlatformBinding;
import com.limelight.binding.audio.AndroidAudioRenderer;
import com.limelight.binding.input.ControllerHandler;
import com.limelight.binding.input.GameInputDevice;
import com.limelight.binding.input.KeyboardTranslator;
import com.limelight.pocket.PocketPrefs;
import com.limelight.pocket.UsbLink;
import com.limelight.pocket.ButtonActions;
import com.limelight.pocket.ButtonGestures;
import com.limelight.pocket.PocketAction;
import com.limelight.pocket.ui.RadialMenuView;
import com.limelight.pocket.PocketSounds;
import com.limelight.pocket.ConsoleActivity;
import com.limelight.pocket.ui.StreamMenuView;
import com.limelight.pocket.ResumeTicket;
import com.limelight.pocket.PocketAdaptive;
import com.limelight.pocket.PcCompanion;
import com.limelight.pocket.PocketMic;
import com.limelight.pocket.PcPower;
import com.limelight.pocket.StreamScreenshot;
import com.limelight.binding.input.capture.InputCaptureManager;
import com.limelight.binding.input.capture.InputCaptureProvider;
import com.limelight.binding.input.touch.AbsoluteTouchContext;
import com.limelight.binding.input.touch.RelativeTouchContext;
import com.limelight.binding.input.driver.UsbDriverService;
import com.limelight.binding.input.evdev.EvdevListener;
import com.limelight.binding.input.touch.TouchContext;
import com.limelight.binding.input.touch.TrackpadContext;
import com.limelight.binding.input.virtual_controller.VirtualController;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardController;
import com.limelight.binding.input.virtual_controller.keyboard.KeyBoardLayoutController;
import com.limelight.binding.video.CrashListener;
import com.limelight.binding.video.MediaCodecDecoderRenderer;
import com.limelight.binding.video.MediaCodecHelper;
import com.limelight.binding.video.PerfOverlayListener;
import com.limelight.nvstream.NvConnection;
import com.limelight.nvstream.NvConnectionListener;
import com.limelight.nvstream.StreamConfiguration;
import com.limelight.nvstream.http.ComputerDetails;
import com.limelight.nvstream.http.NvApp;
import com.limelight.nvstream.http.NvHTTP;
import com.limelight.nvstream.input.KeyboardPacket;
import com.limelight.nvstream.input.MouseButtonPacket;
import com.limelight.nvstream.jni.MoonBridge;
import com.limelight.preferences.GlPreferences;
import com.limelight.preferences.PreferenceConfiguration;
import com.limelight.profiles.ProfilesManager;
import com.limelight.ui.ExternalControllerView;
import com.limelight.ui.GameGestures;
import com.limelight.ui.StreamContainer;
import com.limelight.utils.Dialog;
import com.limelight.utils.ExternalDisplayControlActivity;
import com.limelight.utils.MouseModeOption;
import com.limelight.utils.PanZoomHandler;
import com.limelight.utils.PerformanceDataTracker;
import com.limelight.utils.ServerHelper;
import com.limelight.utils.ShortcutHelper;
import com.limelight.utils.SpinnerDialog;
import com.limelight.utils.UiHelper;

import android.annotation.SuppressLint;
import android.annotation.TargetApi;
import android.app.AlertDialog;
import android.app.PictureInPictureParams;
import android.app.Service;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Outline;
import android.graphics.Point;
import android.graphics.Rect;
import android.hardware.display.DisplayManager;
import android.hardware.input.InputManager;
import android.media.AudioManager;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.PersistableBundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Rational;
import android.view.Display;
import android.view.Gravity;
import android.util.TypedValue;
import android.view.InputDevice;
import android.view.KeyCharacterMap;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.View;
import android.view.View.OnGenericMotionListener;
import android.view.View.OnSystemUiVisibilityChangeListener;
import android.view.View.OnTouchListener;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.view.inputmethod.InputMethodManager;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ImageButton;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.NotificationManagerCompat;
import androidx.preference.PreferenceManager;

import android.os.Looper;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Queue;
import java.util.ArrayDeque;

import java.io.ByteArrayInputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import android.view.SurfaceView;
import android.view.ViewGroup;


public class Game extends AppCompatActivity implements SurfaceHolder.Callback,
        OnGenericMotionListener, OnTouchListener, NvConnectionListener, EvdevListener,
        OnSystemUiVisibilityChangeListener, GameGestures, StreamContainer.InputCallbacks,
        com.limelight.utils.SpinnerDialog.Host,
        ExternalControllerView.InputCallbacks,
        PerfOverlayListener, UsbDriverService.UsbDriverStateListener, View.OnKeyListener {
    public static Game instance;

    private int lastButtonState = 0;

    // Only 2 touches are supported
    private final TouchContext[] touchContextMap = new TouchContext[2];
    private final TouchContext[] trackpadContextMap = new TouchContext[2];
    private PanZoomHandler panZoomHandler;
    private long threeFingerDownTime = 0;
    private long fourFingerDownTime = 0;
    private long fiveFingerDownTime = 0;

    private static final int REFERENCE_HORIZ_RES = 1280;
    private static final int REFERENCE_VERT_RES = 720;

    private static final int STYLUS_DOWN_DEAD_ZONE_DELAY = 100;
    private static final int STYLUS_DOWN_DEAD_ZONE_RADIUS = 20;

    private static final int STYLUS_UP_DEAD_ZONE_DELAY = 150;
    private static final int STYLUS_UP_DEAD_ZONE_RADIUS = 50;

    private static final int THREE_FINGER_TAP_THRESHOLD = 300;
    private static final int FOUR_FINGER_TAP_THRESHOLD = 300;
    private static final int FIVE_FINGER_TAP_THRESHOLD = 300;

    private Handler timerHandler;

    private ControllerHandler controllerHandler;
    private KeyboardTranslator keyboardTranslator;
    private VirtualController virtualController;

    private KeyBoardController keyBoardController;

    private KeyBoardLayoutController keyBoardLayoutController;

    private PreferenceConfiguration prefConfig;
    private SharedPreferences tombstonePrefs;

    private int displayWidth;
    private int displayHeight;
    private int currentOrientation;

    public NvConnection conn;
    private SpinnerDialog spinner;
    private boolean displayedFailureDialog = false;
    private boolean connecting = false;
    public boolean connected = false;
    private boolean autoEnterPip = false;
    private boolean surfaceCreated = false;
    private boolean attemptedConnection = false;
    private int suppressPipRefCount = 0;
    private String pcName;
    private String appName;
    private NvApp app;
    private float desiredRefreshRate;

    private InputCaptureProvider inputCaptureProvider;
    private int modifierFlags = 0;
    private boolean grabbedInput = true;
    private boolean cursorVisible = false;
    private boolean isPanZoomMode = false;
    private boolean synthClickPending = false;
    private boolean pointerSwiping = false;
    private boolean waitingForAllModifiersUp = false;
    private int specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
    private StreamContainer streamContainer;
    private long synthTouchDownTime = 0;

    private boolean pendingDrag = false;
    private boolean isDragging = false;
    private float lastTouchDownX, lastTouchDownY;

    private long lastAbsTouchUpTime = 0;
    private long lastAbsTouchDownTime = 0;
    private float lastAbsTouchUpX, lastAbsTouchUpY;
    private float lastAbsTouchDownX, lastAbsTouchDownY;

    private boolean quitOnStop = false;
    private boolean isHidingOverlays;
    private boolean floatingButtonShown;
    private boolean overlayToggleZoomButtonShown;
    private TextView notificationOverlayView;
    private int requestedNotificationOverlayVisibility = View.GONE;
    private View performanceOverlayView;

    private TextView performanceOverlayLite;

    private TextView performanceOverlayBig;

    private MediaCodecDecoderRenderer decoderRenderer;
    private boolean reportedCrash;

    private WifiManager.WifiLock highPerfWifiLock;
    private WifiManager.WifiLock lowLatencyWifiLock;

    private boolean connectedToUsbDriverService = false;
    private ServiceConnection usbDriverServiceConnection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName componentName, IBinder iBinder) {
            UsbDriverService.UsbDriverBinder binder = (UsbDriverService.UsbDriverBinder) iBinder;
            binder.setListener(controllerHandler);
            binder.setStateListener(Game.this);
            binder.start();
            connectedToUsbDriverService = true;
        }

        @Override
        public void onServiceDisconnected(ComponentName componentName) {
            connectedToUsbDriverService = false;
        }
    };

    public static final String EXTRA_HOST = "Host";
    public static final String EXTRA_PORT = "Port";
    public static final String EXTRA_HTTPS_PORT = "HttpsPort";
    public static final String EXTRA_APP_NAME = "AppName";
    public static final String EXTRA_APP_UUID = "AppUUID";
    public static final String EXTRA_APP_ID = "AppId";
    public static final String EXTRA_UNIQUEID = "UniqueId";
    public static final String EXTRA_PC_UUID = "UUID";
    public static final String EXTRA_PC_NAME = "PcName";
    public static final String EXTRA_APP_HDR = "HDR";
    public static final String EXTRA_SERVER_CERT = "ServerCert";
    public static final String EXTRA_VDISPLAY = "VirtualDisplay";
    /** Artemis Pocket: started at the Windows sign-in screen (main screen now, virtual display after sign-in). */
    public static final String EXTRA_POCKET_SIGNIN = "PocketSignIn";
    public static final String EXTRA_SERVER_COMMANDS = "ServerCommands";
    public static final String EXTRA_DISPLAY_ID = "DisplayID";

    public static final String CLIPBOARD_IDENTIFIER = "ArtemisStreaming";

    private String appUUID;
    private String host;
    private int port;
    private int httpsPort;
    private int appId;
    private String uniqueId;
    private X509Certificate serverCert;
    private boolean vDisplay;
    private ArrayList<String> serverCommands;

    private ViewParent rootView;
    private ClipboardManager clipboardManager;
    private boolean clipboardSyncRunning = false;

    private NvHTTP httpConn;

    // Artemis Pocket: Back / Home / menu button gestures and the radial menu
    private String pocketMenuHotkey;
    private String pocketM2Hotkey;
    private boolean pocketGuideDown;
    private ButtonGestures[] pocketGestures;
    private RadialMenuView radialMenu;
    private TextView pocketActionToast;
    private int radialHeldBy = -1;
    private final java.util.HashSet<Integer> radialConsumedKeys = new java.util.HashSet<>();
    private String pocketBackKey = PocketPrefs.KEY_AUTO;
    private String pocketHomeKey = PocketPrefs.KEY_AUTO;
    private StreamMenuView streamMenu;
    private final java.util.HashSet<Integer> streamMenuConsumedKeys = new java.util.HashSet<>();
    private long pocketKeyMonitorUntil;
    private long pocketSessionStartMs;
    private int pocketLastBatteryAlert = 101;
    // v2: adaptive stream, seamless resume, mic, playtime
    private int pocketStreamBitrate;
    private long pocketPoorSince;
    private final java.util.ArrayDeque<Long> pocketPoorEvents = new java.util.ArrayDeque<>();
    private boolean pocketSwitching;
    private boolean pocketFrameGen;
    private int pocketProfileBitrate;
    private int pocketProfileFrameGen;
    /** LSFG-Android (external overlay app) makes the in-between frames. */
    private boolean pocketLsfg;
    /** Lossless Scaling, built in: Android 10+ and a Lossless.dll loaded (else the stream plays without). */
    private boolean pocketLsfgBuiltIn;
    /** PyroWave asked of the host (it decides: without it, the usual codecs). */
    private boolean pocketPyroWave;
    private boolean pocketLsfgPaused;
    private boolean pocketWarned24;
    private com.limelight.pocket.ui.LaunchOverlay pocketLaunchOverlay;

    // ---- SpinnerDialog.Host: the console "Starting..." screen ------------------------------

    @Override
    public void onSpinnerShow(String title, String message) {
        if (pocketLaunchOverlay != null) {
            return;
        }
        String host = getIntent().getStringExtra(EXTRA_HOST);
        String pc = getIntent().getStringExtra(EXTRA_PC_NAME);
        String detail = (pc != null ? pc + "  \u00b7  " : "")
                + getString(UsbLink.isUsbAddress(host) ? R.string.pocket_link_usb : R.string.pocket_link_wifi);
        String name = getIntent().getStringExtra(EXTRA_APP_NAME);
        pocketLaunchOverlay = new com.limelight.pocket.ui.LaunchOverlay(this, name != null ? name : title, detail,
                ConsoleActivity.hintB(this, R.string.pocket_hint_cancel));
        pocketLaunchOverlay.setStatus(message);
        ViewGroup content = findViewById(android.R.id.content);
        content.addView(pocketLaunchOverlay, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    public void onSpinnerMessage(String message) {
        if (pocketLaunchOverlay != null) {
            pocketLaunchOverlay.setStatus(message);
        }
    }

    @Override
    public void onSpinnerHide() {
        if (pocketLaunchOverlay != null) {
            pocketLaunchOverlay.dismiss();
            pocketLaunchOverlay = null;
        }
    }
    private final PocketMic pocketMic = new PocketMic();
    private static final int POCKET_MIC_PERMISSION_REQUEST = 4711;
    private final Runnable pocketPoorCheck = () -> pocketMaybeStepDown(false);

    public interface GameMenuCallbacks {
        void showMenu(GameInputDevice devic);
        void hideMenu();
        boolean isMenuOpen();
    }

    public GameMenuCallbacks gameMenuCallbacks;

    public boolean isInputOnly = true;
    public boolean allowChangeMouseMode = true;
    private boolean onExternelDisplay = false;
    private ImageButton floatingMenuButton;
    private ImageButton overlayToggleButton;
    private float floatingButtonDX, floatingButtonDY;
    private boolean isButtonMoving = false;
    private static final float CLICK_ACTION_THRESHOLD = 5;
    private float floatingButtonStartX, floatingButtonStartY;

    // Zoom button drag state
    private float zoomButtonDX, zoomButtonDY;
    private boolean isZoomButtonMoving = false;
    private float zoomButtonStartX, zoomButtonStartY;

    // Queue for batching commitText payloads
    private static final int UTF8_CHUNK_SIZE = 512;
    private final Queue<String> commitTextQueue = new ArrayDeque<>();
    private final Handler commitTextHandler = new Handler(Looper.getMainLooper());

    private final Runnable flushCommitTextQueue = new Runnable() {
        @Override
        public void run() {
            if (commitTextQueue.isEmpty()) {
                return;
            }
            String chunk = commitTextQueue.poll();
            if (conn != null) {
                conn.sendUtf8Text(chunk);
            }
            if (!commitTextQueue.isEmpty()) {
                commitTextHandler.postDelayed(this, 15);
            }
        }
    };

    private final Runnable backgroundPing = () -> {
        if (connected) {
            timerHandler.postDelayed(Game.this.backgroundPing, 20);
            MoonBridge.sendEmptyPayload();
        }
    };

    @SuppressLint({"MissingInflatedId", "ClickableViewAccessibility"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        instance = this;
        timerHandler = new Handler(Looper.getMainLooper());

        UiHelper.setLocale(this);

        // We don't want a title bar
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        // Pocket Nexus as the home screen: Home brings the stream back instead of closing it
        com.limelight.pocket.apps.HomeScreen.streaming = true;

        // Read the stream preferences
        prefConfig = PreferenceConfiguration.readPreferences(this);
        applyPocketBatterySaver();
        // Artemis Pocket: this game's own settings win over the normal ones
        String pocketProfileUuid = getIntent().getStringExtra(EXTRA_PC_UUID);
        int pocketProfileApp = getIntent().getIntExtra(EXTRA_APP_ID, 0);
        // A game from the PC games streamed through Desktop: its own settings, not Desktop's
        int pocketTicketProfile = com.limelight.pocket.pclib.PcLaunchTicket.profileFor(pocketProfileUuid, pocketProfileApp);
        if (pocketTicketProfile != 0) {
            pocketProfileApp = pocketTicketProfile;
        }
        if (pocketProfileUuid != null && pocketProfileApp != 0) {
            int profileFps = com.limelight.pocket.GameProfile.fps(this, pocketProfileUuid, pocketProfileApp);
            if (profileFps > 0) {
                prefConfig.fps = profileFps;
            }
            int[] profileRes = com.limelight.pocket.GameProfile.parseResolution(
                    com.limelight.pocket.GameProfile.resolution(this, pocketProfileUuid, pocketProfileApp));
            if (profileRes != null) {
                prefConfig.width = profileRes[0];
                prefConfig.height = profileRes[1];
            }
            pocketProfileBitrate = com.limelight.pocket.GameProfile.bitrateKbps(this, pocketProfileUuid, pocketProfileApp);
            pocketProfileFrameGen = com.limelight.pocket.GameProfile.frameGen(this, pocketProfileUuid, pocketProfileApp);
        }
        // Artemis Pocket: a quality switch comes back with its own frame rate
        int pocketFpsOverride = getIntent().getIntExtra(ResumeTicket.EXTRA_FPS, 0);
        if (pocketFpsOverride > 0) {
            prefConfig.fps = pocketFpsOverride;
        }
        // Frame generation: stream at half the screen's refresh rate, show at the full rate
        pocketFrameGen = pocketProfileFrameGen == com.limelight.pocket.GameProfile.FRAME_GEN_ON
                || (pocketProfileFrameGen == com.limelight.pocket.GameProfile.FRAME_GEN_DEFAULT && PocketPrefs.frameGenEnabled(this));
        pocketLsfg = pocketProfileFrameGen == com.limelight.pocket.GameProfile.FRAME_GEN_LSFG
                || (pocketProfileFrameGen == com.limelight.pocket.GameProfile.FRAME_GEN_DEFAULT && PocketPrefs.frameGenLsfg(this));
        // PyroWave (Vibepollo): every frame decoded with Vulkan straight to the stream's surface,
        // so nothing may sit between them (frame generation draws there too); 8-bit SDR
        pocketPyroWave = PocketPrefs.pyroWave(this) && com.limelight.pyrowave.PyroWave.supported();
        if (pocketPyroWave) {
            pocketFrameGen = false;
            pocketLsfg = false;
            prefConfig.enableHdr = false;
        }
        if (pocketFrameGen || pocketLsfg) {
            float maxHz = pocketMaxRefreshRate();
            if (maxHz >= 89) {
                int half = Math.round(maxHz / 2f);
                if (prefConfig.fps > half) {
                    prefConfig.fps = half;
                }
            }
            // The generated frames are 8-bit
            prefConfig.enableHdr = false;
        }
        pocketLsfgBuiltIn = pocketLsfg && Build.VERSION.SDK_INT >= 29
                && com.limelight.pocket.video.LsfgSetup.ready(this);
        if (pocketLsfgBuiltIn) {
            // x2, x3 or x4: the stream comes at the screen's rate divided by that
            int m = com.limelight.pocket.video.LsfgSetup.multiplier(this);
            int target = Math.max(20, Math.round(pocketMaxRefreshRate() / m));
            if (prefConfig.fps > target) {
                prefConfig.fps = target;
            }
        }
        tombstonePrefs = Game.this.getSharedPreferences("DecoderTombstone", 0);

        if (prefConfig.fullScreen) {
            // Full-screen
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

            // If we're going to use immersive mode, we want to have
            // the entire screen
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
        }

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

        // Listen for UI visibility events
        getWindow().getDecorView().setOnSystemUiVisibilityChangeListener(this);

        // Change volume button behavior
        setVolumeControlStream(AudioManager.STREAM_MUSIC);

        // Inflate the content
        setContentView(R.layout.activity_game);
        setupPocketControls();

        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);

        // Start the spinner
        spinner = SpinnerDialog.displayDialog(this, getResources().getString(R.string.conn_establishing_title),
                getResources().getString(R.string.conn_establishing_msg), true);


        Display currentDisplay = null;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int displayId = getIntent().getIntExtra(EXTRA_DISPLAY_ID, Display.DEFAULT_DISPLAY);
            currentDisplay = getSystemService(DisplayManager.class).getDisplay(displayId);
        }

        if (currentDisplay == null) {
            currentDisplay = getWindowManager().getDefaultDisplay();
        }

        onExternelDisplay = currentDisplay.getDisplayId() != Display.DEFAULT_DISPLAY;

        boolean shouldInvertDecoderResolution = false;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M
                && onExternelDisplay
                && prefConfig.renderMode == 0 // For 3D we want to maintain configured resolution
        ) {
            Display.Mode currentMode = currentDisplay.getMode();
            displayWidth = currentMode.getPhysicalWidth();
            displayHeight = currentMode.getPhysicalHeight();
            prefConfig.width = displayWidth;
            prefConfig.height = displayHeight;
            prefConfig.fps = currentMode.getRefreshRate();
            prefConfig.videoScaleMode = PreferenceConfiguration.ScaleMode.STRETCH;
            prefConfig.enableFloatingButton = false;
            prefConfig.showOverlayZoomToggleButton = false;
            prefConfig.enablePip = false;
            currentOrientation = Configuration.ORIENTATION_LANDSCAPE;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        } else {
            if (prefConfig.renderMode != 0) {
                prefConfig.videoScaleMode = PreferenceConfiguration.ScaleMode.STRETCH;
            }

            if (prefConfig.autoOrientation) {
                currentOrientation = getResources().getConfiguration().orientation;
            } else {
                currentOrientation = Configuration.ORIENTATION_LANDSCAPE;
            }

            boolean portraitMode = currentOrientation == Configuration.ORIENTATION_PORTRAIT;
            shouldInvertDecoderResolution = portraitMode && prefConfig.autoInvertVideoResolution;

            displayWidth = shouldInvertDecoderResolution ? prefConfig.height : prefConfig.width;
            displayHeight = shouldInvertDecoderResolution ? prefConfig.width : prefConfig.height;

            // Enter landscape unless we're on a square screen
            setPreferredOrientationForActivity();
        }


        if (
                prefConfig.videoScaleMode == PreferenceConfiguration.ScaleMode.STRETCH ||
                        shouldIgnoreInsetsForResolution(displayWidth, displayHeight)
        ) {
            // Allow the activity to layout under notches if the fill-screen option
            // was turned on by the user or it's a full-screen native resolution
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                getWindow().getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                getWindow().getAttributes().layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
        }

        //光标是否显示
        cursorVisible = prefConfig.enableMouseLocalCursor;

        // Listen for non-touch events on the game surface
        streamContainer = findViewById(R.id.streamContainer);
        if (onExternelDisplay) {
            pocketFrameGen = false;
            pocketLsfgBuiltIn = false;
        }
        streamContainer.setFrameGeneration(pocketFrameGen);
        streamContainer.setLsfg(pocketLsfgBuiltIn, pocketMaxRefreshRate());
        streamContainer.init(this, prefConfig);
        streamContainer.setOnGenericMotionListener(this);
        streamContainer.setOnKeyListener(this);
        streamContainer.setInputCallbacks(this);
        streamContainer.setCommitTextEnabled(prefConfig.enableCommitText);

        rootView = streamContainer.getParent();

        //串流画面 顶部居中显示
        if(prefConfig.alignDisplayTopCenter){
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) streamContainer.getLayoutParams();
            params.gravity = Gravity.CENTER_HORIZONTAL|Gravity.TOP;
        }
        // Listen for touch events on the background touch view to enable trackpad mode
        // to work on areas outside of the StreamView itself. We use a separate View
        // for this rather than just handling it at the Activity level, because that
        // allows proper touch splitting, which the OSC relies upon.
        View backgroundTouchView = findViewById(R.id.backgroundTouchView);
        backgroundTouchView.setOnTouchListener(this);


        panZoomHandler = new PanZoomHandler(
                getApplicationContext(),
                this,
                streamContainer.getSurfaceView(),
                streamContainer,
                prefConfig
        );

        // Restore previous zoom & pan if enabled and saved
        if (prefConfig.rememberZoomPan) {
            streamContainer.post(() -> panZoomHandler.setInitialZoomAndPan(
                    prefConfig.zoomScale,
                    prefConfig.panOffsetX,
                    prefConfig.panOffsetY
            ));
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Request unbuffered input event dispatching for all input classes we handle here.
            // Without this, input events are buffered to be delivered in lock-step with VBlank,
            // artificially increasing input latency while streaming.
            streamContainer.requestUnbufferedDispatch(
                    InputDevice.SOURCE_CLASS_BUTTON | // Keyboards
                            InputDevice.SOURCE_CLASS_JOYSTICK | // Gamepads
                            InputDevice.SOURCE_CLASS_POINTER | // Touchscreens and mice (w/o pointer capture)
                            InputDevice.SOURCE_CLASS_POSITION | // Touchpads
                            InputDevice.SOURCE_CLASS_TRACKBALL // Mice (pointer capture)
            );
            backgroundTouchView.requestUnbufferedDispatch(
                    InputDevice.SOURCE_CLASS_BUTTON | // Keyboards
                            InputDevice.SOURCE_CLASS_JOYSTICK | // Gamepads
                            InputDevice.SOURCE_CLASS_POINTER | // Touchscreens and mice (w/o pointer capture)
                            InputDevice.SOURCE_CLASS_POSITION | // Touchpads
                            InputDevice.SOURCE_CLASS_TRACKBALL // Mice (pointer capture)
            );
        }

        notificationOverlayView = findViewById(R.id.notificationOverlay);

        performanceOverlayView = findViewById(R.id.performanceOverlay);

        performanceOverlayLite = findViewById(R.id.performanceOverlayLite);

        performanceOverlayBig = findViewById(R.id.performanceOverlayBig);

        inputCaptureProvider = InputCaptureManager.getInputCaptureProvider(this, this);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            streamContainer.setOnCapturedPointerListener(new View.OnCapturedPointerListener() {
                @Override
                public boolean onCapturedPointer(View view, MotionEvent motionEvent) {
//                    LimeLog.info("onCapturedPointer="+motionEvent.toString());
//                    LimeLog.info("onCapturedPointer-Device="+motionEvent.getDevice().toString());
                    return handleMotionEvent(view, motionEvent);
                }
            });
        }

        // Warn the user if they're on a metered connection
        ConnectivityManager connMgr = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        // Artemis Pocket: a USB-C cable (or no default network at all) is never a metered link
        boolean isMetered = UsbLink.isStreamMetered(this, getIntent().getStringExtra(EXTRA_HOST));
        pocketMenuHotkey = PocketPrefs.getMenuHotkey(this);
        pocketM2Hotkey = PocketPrefs.getM2Hotkey(this);
        pocketBackKey = PocketPrefs.getBackKey(this);
        pocketHomeKey = PocketPrefs.getHomeKey(this);
        if (isMetered) {
            displayTransientMessage(getResources().getString(R.string.conn_metered));
        }

        // Make sure Wi-Fi is fully powered up
        WifiManager wifiMgr = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        try {
            highPerfWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "Moonlight High Perf Lock");
            highPerfWifiLock.setReferenceCounted(false);
            highPerfWifiLock.acquire();

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                lowLatencyWifiLock = wifiMgr.createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "Moonlight Low Latency Lock");
                lowLatencyWifiLock.setReferenceCounted(false);
                lowLatencyWifiLock.acquire();
            }
        } catch (SecurityException e) {
            // Some Samsung Galaxy S10+/S10e devices throw a SecurityException from
            // WifiLock.acquire() even though we have android.permission.WAKE_LOCK in our manifest.
            e.printStackTrace();
        }

        appName = Game.this.getIntent().getStringExtra(EXTRA_APP_NAME);
        pcName = Game.this.getIntent().getStringExtra(EXTRA_PC_NAME);

        host = Game.this.getIntent().getStringExtra(EXTRA_HOST);
        port = Game.this.getIntent().getIntExtra(EXTRA_PORT, NvHTTP.DEFAULT_HTTP_PORT);
        httpsPort = Game.this.getIntent().getIntExtra(EXTRA_HTTPS_PORT, 0); // 0 is treated as unknown
        appUUID = Game.this.getIntent().getStringExtra(EXTRA_APP_UUID);
        appId = Game.this.getIntent().getIntExtra(EXTRA_APP_ID, StreamConfiguration.INVALID_APP_ID);
        uniqueId = Game.this.getIntent().getStringExtra(EXTRA_UNIQUEID);
        vDisplay = Game.this.getIntent().getBooleanExtra(EXTRA_VDISPLAY, false);
        // Artemis Pocket: with "Virtual display" on, every start AND every resume asks for it.
        // A resume without it makes Apollo join the PC's main screen (a mirror; and on laptops
        // whose screen runs on the integrated GPU the encoder can't even capture it).
        pocketSignInMode = Game.this.getIntent().getBooleanExtra(EXTRA_POCKET_SIGNIN, false);
        if (pocketSignInMode) {
            vDisplay = false; // the sign-in screen is on the main screen; see pocketWatchSignIn
        }
        else if (prefConfig != null && prefConfig.useVirtualDisplay) {
            vDisplay = true;
        }
        serverCommands = Game.this.getIntent().getStringArrayListExtra(EXTRA_SERVER_COMMANDS);
        boolean appSupportsHdr = Game.this.getIntent().getBooleanExtra(EXTRA_APP_HDR, false);
        byte[] derCertData = Game.this.getIntent().getByteArrayExtra(EXTRA_SERVER_CERT);

        app = new NvApp(appName != null ? appName : "app", appUUID, appId, appSupportsHdr);

        try {
            if (derCertData != null) {
                serverCert = (X509Certificate) CertificateFactory.getInstance("X.509")
                        .generateCertificate(new ByteArrayInputStream(derCertData));

                httpConn = new NvHTTP(new ComputerDetails.AddressTuple(host, port), httpsPort, uniqueId, serverCert, PlatformBinding.getCryptoProvider(this));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (appId == StreamConfiguration.INVALID_APP_ID) {
            finish();
            return;
        }

        // Artemis Pocket: remember how to start this stream again (seamless resume)
        ResumeTicket.remember(this, getIntent());

        // Initialize the MediaCodec helper before creating the decoder
        GlPreferences glPrefs = GlPreferences.readPreferences(this);
        MediaCodecHelper.initialize(this, glPrefs.glRenderer);

        // Check if the user has enabled HDR
        boolean willStreamHdr = false;
        if (prefConfig.enableHdr) {
            if (onExternelDisplay) {
                // Enforce HDR on unsupported hardware can still enable 10bit streaming for better quality
                willStreamHdr = true;
            } else {
                // Start our HDR checklist
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    Display.HdrCapabilities hdrCaps = currentDisplay.getHdrCapabilities();

                    // We must now ensure our display is compatible with HDR10
                    if (hdrCaps != null) {
                        // getHdrCapabilities() returns null on Lenovo Lenovo Mirage Solo (vega), Android 8.0
                        for (int hdrType : hdrCaps.getSupportedHdrTypes()) {
                            if (hdrType == Display.HdrCapabilities.HDR_TYPE_HDR10) {
                                willStreamHdr = true;
                                break;
                            }
                        }
                    }

                    if (!willStreamHdr) {
                        // Nope, no HDR for us :(
                        Toast.makeText(this, "Display does not support HDR10", Toast.LENGTH_LONG).show();
                    }
                }
                else {
                    Toast.makeText(this, "HDR requires Android 7.0 or later", Toast.LENGTH_LONG).show();
                }
            }
        }

        // Check if the user has enabled performance stats overlay
        if (prefConfig.enablePerfOverlay && com.limelight.pocket.PocketPrefs.modernHud(this)) {
            // Pocket Nexus: the modern HUD (numbers, what they are, a dot for how they're doing)
            performanceOverlayView.setVisibility(View.VISIBLE);
            pocketShowHud();
        }
        else if (prefConfig.enablePerfOverlay) {
            performanceOverlayView.setVisibility(View.VISIBLE);
            if (prefConfig.enablePerfOverlayLite) {
                performanceOverlayLite.setVisibility(View.VISIBLE);
                if(prefConfig.enablePerfOverlayLiteDialog){
                    performanceOverlayLite.setOnClickListener(v -> showGameMenu(null));
                }
            } else {
                performanceOverlayBig.setVisibility(View.VISIBLE);
            }
            if (prefConfig.enablePerfOverlayBottom) {
                //performanceOverlayView.getLayoutParams().layout_gravity = Gravity.BOTTOM;
                FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) performanceOverlayView.getLayoutParams();
                params.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
                performanceOverlayView.setLayoutParams(params);
            }
        }

        decoderRenderer = new MediaCodecDecoderRenderer(
                this,
                prefConfig,
                new CrashListener() {
                    @Override
                    public void notifyCrash(Exception e) {
                        // The MediaCodec instance is going down due to a crash
                        // let's tell the user something when they open the app again

                        // We must use commit because the app will crash when we return from this function
                        tombstonePrefs.edit().putInt("CrashCount", tombstonePrefs.getInt("CrashCount", 0) + 1).commit();
                        reportedCrash = true;
                    }
                },
                tombstonePrefs.getInt("CrashCount", 0),
                isMetered,
                willStreamHdr,
                shouldInvertDecoderResolution,
                glPrefs.glRenderer,
                this);

// --- Force tight thresholds (prefConfig.forceTightThresholds) ---
        try {
            boolean forceTight = false;
            if (prefConfig != null) {
                try {
                    java.lang.reflect.Field f = prefConfig.getClass().getDeclaredField("forceTightThresholds");
                    f.setAccessible(true);
                    Object v = f.get(prefConfig);
                    if (v instanceof Boolean) forceTight = (Boolean) v;
                } catch (Throwable ignored) {}
            }
            try { decoderRenderer.setForceTightThresholds(forceTight); } catch (Throwable ignored) {}
            if (forceTight) {
                LimeLog.info("ForceTightThresholds enabled: using vsync-based thresholds on all devices");
            }
        } catch (Throwable ignored) {}

// --- latency profile selection ---
        try {
            if (prefConfig != null && prefConfig.preferLowerDelays) {
                // Intermediate: more responsive than Balanced but not 0 µs
                decoderRenderer.setPreferLowerDelays(true);
                decoderRenderer.setPreferLowerDelaysTimeoutUs(500);  // 0.5 ms
                prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                LimeLog.info("PreferLowerDelays: preferLowerDelays=true, timeout=500us, pacing=BALANCED");
            } else {
                // Balanced default
                decoderRenderer.setPreferLowerDelays(false);
                decoderRenderer.setPreferLowerDelaysTimeoutUs(2000); // 2 ms
                prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                LimeLog.info("Balanced: preferLowerDelays=false, timeout=2000us, pacing=BALANCED");
            }
        } catch (Throwable ignored) {}

// Don't stream HDR if the decoder can't support it
        if (willStreamHdr && !decoderRenderer.isHevcMain10Hdr10Supported() && !decoderRenderer.isAv1Main10Supported()) {
            willStreamHdr = false;
            Toast.makeText(this, "Decoder does not support HDR10 profile", Toast.LENGTH_LONG).show();
        }
        // Display a message to the user if HEVC was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_HEVC && !decoderRenderer.isHevcSupported()) {
            Toast.makeText(this, "No HEVC decoder found", Toast.LENGTH_LONG).show();
        }

        // Display a message to the user if AV1 was forced on but we still didn't find a decoder
        if (prefConfig.videoFormat == PreferenceConfiguration.FormatOption.FORCE_AV1 && !decoderRenderer.isAv1Supported()) {
            Toast.makeText(this, "No AV1 decoder found", Toast.LENGTH_LONG).show();
        }

        // H.264 is always supported
        int supportedVideoFormats = MoonBridge.VIDEO_FORMAT_H264;
        if (decoderRenderer.isHevcSupported()) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265;
            if (willStreamHdr && decoderRenderer.isHevcMain10Hdr10Supported()) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_H265_MAIN10;
            }
        }
        if (decoderRenderer.isAv1Supported()) {
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN8;
            if (willStreamHdr && decoderRenderer.isAv1Main10Supported()) {
                supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_AV1_MAIN10;
            }
        }
        if (pocketPyroWave) {
            // Chosen whenever the host offers it (Vibepollo with PyroWave Support on)
            supportedVideoFormats |= MoonBridge.VIDEO_FORMAT_PYROWAVE;
        }

        int gamepadMask = ControllerHandler.getAttachedControllerMask(this);
        if (!prefConfig.multiController) {
            // Always set gamepad 1 present for when multi-controller is
            // disabled for games that don't properly support detection
            // of gamepads removed and replugged at runtime.
            gamepadMask = 1;
        }
        if (prefConfig.onscreenController) {
            // If we're using OSC, always set at least gamepad 1.
            gamepadMask |= 1;
        }

        // Set to the optimal mode for streaming
        float displayRefreshRate = prepareDisplayForRendering(currentDisplay);
        LimeLog.info("Display refresh rate: "+displayRefreshRate);

        // If the user requested frame pacing using a capped FPS, we will need to change our
        // desired FPS setting here in accordance with the active display refresh rate.
        int roundedRefreshRate = Math.round(displayRefreshRate);
        float chosenFrameRate = prefConfig.fps;
        if (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS) {
            if (prefConfig.fps >= roundedRefreshRate) {
                if (prefConfig.fps > roundedRefreshRate + 3) {
                    // Use frame drops when rendering above the screen frame rate
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Using drop mode for FPS > Hz");
                } else if (roundedRefreshRate <= 49) {
                    // Let's avoid clearly bogus refresh rates and fall back to legacy rendering
                    prefConfig.framePacing = PreferenceConfiguration.FRAME_PACING_BALANCED;
                    LimeLog.info("Bogus refresh rate: " + roundedRefreshRate);
                }
                else {
                    chosenFrameRate = roundedRefreshRate - 1;
                    LimeLog.info("Adjusting FPS target for screen to " + chosenFrameRate);
                }
            }
        }

        if (prefConfig.framePacingWarpFactor > 0) {
            chosenFrameRate *= prefConfig.framePacingWarpFactor;
        }

        StreamConfiguration config = new StreamConfiguration.Builder()
                .setResolution(
                        displayWidth,
                        displayHeight
                )
                .setLaunchRefreshRate(prefConfig.fps)
                .setRefreshRate(chosenFrameRate)
                .setVirtualDisplay(vDisplay)
                .setResolutionScaleFactor(prefConfig.resolutionScaleFactor)
                .setApp(app)
                .setEnableUltraLowLatency(prefConfig.enableUltraLowLatency)
                .setBitrate(pocketStreamBitrate = pocketChooseBitrate(isMetered))
                .setEnableSops(prefConfig.enableSops)
                .enableLocalAudioPlayback(prefConfig.playHostAudio)
                .setMaxPacketSize(1392)
                .setRemoteConfiguration(StreamConfiguration.STREAM_CFG_AUTO) // NvConnection will perform LAN and VPN detection
                .setSupportedVideoFormats(supportedVideoFormats)
                .setAttachedGamepadMask(gamepadMask)
                .setClientRefreshRateX100((int)(displayRefreshRate * 100))
                .setAudioConfiguration(prefConfig.audioConfiguration)
                .setColorSpace(decoderRenderer.getPreferredColorSpace())
                .setColorRange(decoderRenderer.getPreferredColorRange())
                .setPersistGamepadsAfterDisconnect(!prefConfig.multiController)
                .build();

        // Initialize the connection
        conn = new NvConnection(getApplicationContext(),
                new ComputerDetails.AddressTuple(host, port),
                httpsPort, uniqueId, config,
                PlatformBinding.getCryptoProvider(this), serverCert);
        controllerHandler = new ControllerHandler(this, conn, this, prefConfig);
        keyboardTranslator = new KeyboardTranslator(prefConfig);

        InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
        inputManager.registerInputDeviceListener(keyboardTranslator, null);

        // Initialize trackpad contexts
        for (int i = 0; i < trackpadContextMap.length; i++) {
            trackpadContextMap[i] = new TrackpadContext(conn, i, prefConfig.trackpadSwapAxis, prefConfig.trackpadSensitivityX, prefConfig.trackpadSensitivityY);
        }

        if (Objects.equals(appUUID, NvApp.REMOTE_INPUT_UUID)) {
            // Force trackpad mode since we won't see anything on the screen
            isInputOnly = true;
            allowChangeMouseMode = false;
            applyMouseMode(2);
        } else {
            if (prefConfig.enableFullExDisplay && onExternelDisplay) {
                requestFocusToExternalDisplayControl(this);
                listenForExternalDisplayRemoval();
            }

            // Initialize touch contexts based on preferences
            // The mouse mode preference is also read in PreferenceConfiguration to set the boolean flags
            initMouseMode();
        }

        if (prefConfig.onscreenController) {
            // create virtual onscreen controller
            if (prefConfig.hideOSCWhenHasGamepad) {
                if (!controllerHandler.hasController()) {
                    initVirtualController();
                }
            } else {
                initVirtualController();
            }
        }

        //特殊按键屏幕布局
        if(prefConfig.enableKeyboard){
            initKeyboardController();
        }

        if (!decoderRenderer.isAvcSupported()) {
            if (spinner != null) {
                spinner.dismiss();
                spinner = null;
            }

            // If we can't find an AVC decoder, we can't proceed
            Dialog.displayDialog(this, getResources().getString(R.string.conn_error_title),
                    "This device or ROM doesn't support hardware accelerated H.264 playback.", true);
            return;
        }

        // The connection will be started when the surface gets created
        //streamContainer.getHolder().addCallback(this);

        streamContainer.setOnSurfaceAvailable(() -> {
            if (!attemptedConnection) {
                LimeLog.info("Surface is available, starting connection...");
                attemptedConnection = true;

                // Der Decoder erhält die jeweils aktive Oberfläche vom Container
                decoderRenderer.setRenderTarget(streamContainer.getSurface());

                // Starten Sie die NvConnection
                conn.start(new AndroidAudioRenderer(Game.this, prefConfig.playHostAudio),
                        decoderRenderer, Game.this);
            }
        });

        gameMenuCallbacks = new GameMenu(this);

        floatingMenuButton = findViewById(R.id.floatingMenuButton);
        updateFloatingButtonVisibility(prefConfig.enableBackMenu && prefConfig.enableFloatingButton);
        initFloatingButton();

        overlayToggleButton = findViewById(R.id.overlayToggleZoomButton);
        setupOverlayToggleButton();

        //fixed size + pacing without back-pressure on MTK
        try {
            View root = findViewById(android.R.id.content);
            // Niente getIdentifier: troviamo la prima SurfaceView nel layout
            SurfaceView streamSurfaceView = findFirstSurfaceViewFrom(root);

            if (streamSurfaceView != null) {
                // Avoid resizes/glitches that break the compositor
                int vw = (prefConfig != null && prefConfig.width > 0) ? prefConfig.width : displayWidth;
                int vh = (prefConfig != null && prefConfig.height > 0) ? prefConfig.height : displayHeight;
                try { streamSurfaceView.getHolder().setFixedSize(vw, vh); } catch (Throwable ignored) {}
                try { streamSurfaceView.setZOrderOnTop(false); } catch (Throwable ignored) {}
                try { streamSurfaceView.setZOrderMediaOverlay(false); } catch (Throwable ignored) {}

                // 2) setFrameRate via reflection (compat < 30)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                    float displayHz = 60f;
                    try {
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
                            displayHz = currentDisplay.getMode().getRefreshRate();
                        } else {
                            displayHz = currentDisplay.getRefreshRate();
                        }
                    } catch (Throwable ignored) {}

                    float targetFps = (prefConfig != null && prefConfig.fps > 0) ? prefConfig.fps : displayHz;

                    boolean isMTKDevice;
                    try {
                        String sum = (android.os.Build.MANUFACTURER + " " + android.os.Build.HARDWARE + " " + android.os.Build.BOARD)
                                .toLowerCase(java.util.Locale.US);
                        isMTKDevice = sum.contains("mtk") || sum.contains("mediatek");
                    } catch (Throwable t) { isMTKDevice = false; }

                    int compat = isMTKDevice
                            ? Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
                            : Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE;

                    try {
                        java.lang.reflect.Method m = SurfaceView.class.getMethod("setFrameRate", float.class, int.class);
                        m.invoke(streamSurfaceView, Math.min(targetFps, displayHz), compat);
                    } catch (Throwable ignored) {}
                }
            }
        } catch (Throwable ignored) {}
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setupOverlayToggleButton() {
        if (overlayToggleButton != null) {
            if (prefConfig.showOverlayZoomToggleButton) {
                overlayToggleButton.setVisibility(View.VISIBLE);

                // Set initial appearance based on current state
                updateZoomButtonAppearance();

                // Touch listener for drag and click
                overlayToggleButton.setOnTouchListener((view, event) -> {
                    switch (event.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            zoomButtonStartX = event.getRawX();
                            zoomButtonStartY = event.getRawY();
                            zoomButtonDX = view.getX() - event.getRawX();
                            zoomButtonDY = view.getY() - event.getRawY();
                            isZoomButtonMoving = false;
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            float newX = event.getRawX() + zoomButtonDX;
                            float newY = event.getRawY() + zoomButtonDY;

                            // Check if it's a move or just a tap
                            if (Math.abs(event.getRawX() - zoomButtonStartX) > CLICK_ACTION_THRESHOLD ||
                                    Math.abs(event.getRawY() - zoomButtonStartY) > CLICK_ACTION_THRESHOLD) {
                                isZoomButtonMoving = true;
                            }

                            // Ensure the button stays within screen bounds
                            if (newX < 0) newX = 0;
                            if (newY < 0) newY = 0;

                            int maxOffsetX = getWindow().getDecorView().getWidth() - view.getWidth();
                            if (newX > maxOffsetX) {
                                newX = maxOffsetX;
                            }

                            int maxOffsetY = getWindow().getDecorView().getHeight() - view.getHeight();
                            if (newY > maxOffsetY) {
                                newY = maxOffsetY;
                            }

                            view.setX(newX);
                            view.setY(newY);
                            return true;
                        case MotionEvent.ACTION_UP:
                            if (!isZoomButtonMoving) {
                                // It's a click event, toggle zoom mode
                                toggleZoomMode();
                                updateZoomButtonAppearance();
                            }
                            isZoomButtonMoving = false;
                            return true;
                        default:
                            return false;
                    }
                });
            } else {
                overlayToggleButton.setVisibility(View.GONE);
            }
        }
    }

    private void updateZoomButtonAppearance() {
        if (overlayToggleButton != null) {
            // Change background based on pan/zoom mode state
            overlayToggleButton.setBackgroundResource(isPanZoomMode ?
                    R.drawable.floating_menu_button_active : R.drawable.floating_menu_button);
            // No need for alpha changes since the color indicates the state
            overlayToggleButton.setAlpha(1.0f);
        }
    }

    private void listenForExternalDisplayRemoval() {
        DisplayManager displayManager = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
        displayManager.registerDisplayListener(new DisplayManager.DisplayListener() {
            @Override
            public void onDisplayAdded(int displayId) {
            }

            @Override
            public void onDisplayRemoved(int displayId) {
                if (getSecondaryDisplay(getBaseContext()) == null) {
                    handleDisplayRemoved();
                    finish();
                }
            }

            @Override
            public void onDisplayChanged(int displayId) {
            }
        }, null);
    }

    private void handleDisplayRemoved() {
        NotificationManagerCompat.from(getBaseContext()).cancel(SECONDARY_SCREEN_NOTIFICATION_ID);
        closeExternalDisplayControl();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void initFloatingButton() {
        // Touch listener for drag and click
        if (floatingMenuButton != null) {
            floatingMenuButton.setOnTouchListener((view, event) -> {
                switch (event.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        floatingButtonStartX = event.getRawX();
                        floatingButtonStartY = event.getRawY();
                        floatingButtonDX = view.getX() - event.getRawX();
                        floatingButtonDY = view.getY() - event.getRawY();
                        isButtonMoving = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float newX = event.getRawX() + floatingButtonDX;
                        float newY = event.getRawY() + floatingButtonDY;

                        // Check if it's a move or just a tap
                        if (Math.abs(event.getRawX() - floatingButtonStartX) > CLICK_ACTION_THRESHOLD ||
                                Math.abs(event.getRawY() - floatingButtonStartY) > CLICK_ACTION_THRESHOLD) {
                            isButtonMoving = true;
                        }

                        // Ensure the button stays within screen bounds
                        if (newX < 0) newX = 0;
                        if (newY < 0) newY = 0;

                        int maxOffsetX = getWindow().getDecorView().getWidth() - view.getWidth();
                        if (newX > maxOffsetX) {
                            newX = maxOffsetX;
                        }

                        int maxOffsetY = getWindow().getDecorView().getHeight() - view.getHeight();
                        if (newY > maxOffsetY) {
                            newY = maxOffsetY;
                        }

                        view.setX(newX);
                        view.setY(newY);
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!isButtonMoving) {
                            // It's a click event, show menu
                            showGameMenu(null);
                        }
                        isButtonMoving = false;
                        return true;
                    default:
                        return false;
                }
            });
        }
    }

    private void initKeyboardController(){
        keyBoardController = new KeyBoardController(conn,(FrameLayout)rootView, this);
        keyBoardController.refreshLayout();
        keyBoardController.show();
    }

    public Boolean isKeyboardLayoutVisible() {
        return keyBoardLayoutController != null && keyBoardLayoutController.shown;
    }

    private void initVirtualController(){
        virtualController = new VirtualController(controllerHandler, (FrameLayout)rootView, this);
        virtualController.refreshLayout();
        virtualController.show();
    }

    private void initkeyBoardLayoutController(){
        keyBoardLayoutController = new KeyBoardLayoutController((FrameLayout)rootView, this, prefConfig);
        keyBoardLayoutController.refreshLayout();
        keyBoardLayoutController.show();
    }

    //显示隐藏虚拟特殊按键
    public void toggleKeyboardController(){
        if (keyBoardController==null) {
            initKeyboardController();
            return;
        }
        keyBoardController.toggleVisibility();
    }

    public void toggleFullKeyboard() {
        if (isOnExternalDisplay()) {
            ExternalDisplayControlActivity.toggleFullKeyboard();
            return;
        }
        if (keyBoardLayoutController == null) {
            initkeyBoardLayoutController();
            return;
        }
        keyBoardLayoutController.toggleVisibility();
    }

    //显示隐藏虚拟手柄控制器
    public void toggleVirtualController(){
        if (virtualController==null) {
            initVirtualController();
            prefConfig.onscreenController=true;
            return;
        }
        prefConfig.onscreenController= virtualController.switchShowHide() != 0;
    }

    private void setPreferredOrientationForActivity() {
        Display display = getActiveDisplay(Game.this, prefConfig);

        // For semi-square displays, we use more complex logic to determine which orientation to use (if any)
        if (PreferenceConfiguration.isSquarishScreen(display)) {
            int desiredOrientation = Configuration.ORIENTATION_UNDEFINED;

            // OSC doesn't properly support portrait displays, so don't use it in portrait mode by default
            if (prefConfig.onscreenController) {
                desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
            }

            // For native resolution, we will lock the orientation to the one that matches the specified resolution
            if (PreferenceConfiguration.isNativeResolution(prefConfig.width, prefConfig.height)) {
                if (displayWidth > displayHeight) {
                    desiredOrientation = Configuration.ORIENTATION_LANDSCAPE;
                }
                else {
                    desiredOrientation = Configuration.ORIENTATION_PORTRAIT;
                }
            }

            if (desiredOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
            }
            else if (desiredOrientation == Configuration.ORIENTATION_PORTRAIT) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
            }
            else {
                // If we don't have a reason to lock to portrait or landscape, allow any orientation
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_USER);
            }
        }
        else {
            // Lock to current orientation
            if (currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
            } else {
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
            }
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);

        // Set requested orientation for possible new screen size
        setPreferredOrientationForActivity();

        if (virtualController != null) {
            // Refresh layout of OSC for possible new screen size
            virtualController.refreshLayout();
        }

        if(keyBoardController != null){
            keyBoardController.refreshLayout();
        }

        if(keyBoardLayoutController != null){
            keyBoardLayoutController.refreshLayout();
        }

        // Hide on-screen overlays in PiP mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (isInPictureInPictureMode()) {
                isHidingOverlays = true;

                floatingButtonShown = floatingMenuButton.isShown();

                if (floatingButtonShown) {
                    floatingMenuButton.setVisibility(View.GONE);
                }

                overlayToggleZoomButtonShown = overlayToggleButton != null && overlayToggleButton.isShown();

                if (overlayToggleZoomButtonShown) {
                    overlayToggleButton.setVisibility(View.GONE);
                }

                if (virtualController != null) {
                    virtualController.hide();
                }

                if (keyBoardController != null && keyBoardController.shown) {
                    keyBoardController.hide(true);
                }

                if (keyBoardLayoutController!=null && keyBoardLayoutController.shown) {
                    keyBoardLayoutController.hide(true);
                }

                hideGameMenu();

                performanceOverlayView.setVisibility(View.GONE);
                notificationOverlayView.setVisibility(View.GONE);

                // Disable sensors while in PiP mode
                controllerHandler.disableSensors();

                // Update GameManager state to indicate we're in PiP (still gaming, but interruptible)
                UiHelper.notifyStreamEnteringPiP(this);
            }
            else {
                isHidingOverlays = false;

                if (floatingButtonShown) {
                    floatingMenuButton.setVisibility(View.VISIBLE);
                }

                if (overlayToggleZoomButtonShown) {
                    overlayToggleButton.setVisibility(View.VISIBLE);
                }

                // Restore overlays to previous state when leaving PiP

                if (virtualController != null) {
                    virtualController.show();
                }

                if (keyBoardController != null && keyBoardController.shown) {
                    keyBoardController.show();
                }

                if(keyBoardLayoutController!=null && keyBoardLayoutController.shown){
                    keyBoardLayoutController.show();
                }

                if (prefConfig.enablePerfOverlay) {
                    performanceOverlayView.setVisibility(View.VISIBLE);
                }

                notificationOverlayView.setVisibility(requestedNotificationOverlayVisibility);

                // Enable sensors again after exiting PiP
                controllerHandler.enableSensors();

                // Update GameManager state to indicate we're out of PiP (gaming, non-interruptible)
                UiHelper.notifyStreamExitingPiP(this);
            }
        }
    }

    @TargetApi(Build.VERSION_CODES.O)
    private PictureInPictureParams getPictureInPictureParams(boolean autoEnter) {
        View view;
        Rect hint;
        if (prefConfig.videoScaleMode == PreferenceConfiguration.ScaleMode.FIT && streamContainer.getScaleX() == 1) {
            view = streamContainer;
        } else {
            view = (View)rootView;
        }

        int[] viewLocation = new int[2];

        view.getLocationOnScreen(viewLocation);

        int left = viewLocation[0];
        int top = viewLocation[1];
        int width = view.getWidth();
        int height = view.getHeight();
        Rational aspectRatio = new Rational(width, height);
        hint = new Rect(left, top, left + width, top + height);

        PictureInPictureParams.Builder builder =
                new PictureInPictureParams.Builder()
                        .setAspectRatio(aspectRatio)
                        .setSourceRectHint(hint);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter);
            builder.setSeamlessResizeEnabled(true);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (appName != null) {
                builder.setTitle(appName);
                if (pcName != null) {
                    builder.setSubtitle(pcName);
                }
            }
            else if (pcName != null) {
                builder.setTitle(pcName);
            }
        }

        return builder.build();
    }

    public void updatePipAutoEnter() {
        if (!prefConfig.enablePip || isOnExternalDisplay()) {
            return;
        }

        boolean autoEnter = connected && suppressPipRefCount == 0;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setPictureInPictureParams(getPictureInPictureParams(autoEnter));
        }
        else {
            autoEnterPip = autoEnter;
        }
    }

    public void setMetaKeyCaptureState(boolean enabled) {
        // This uses custom APIs present on some Samsung devices to allow capture of
        // meta key events while streaming.
        try {
            Class<?> semWindowManager = Class.forName("com.samsung.android.view.SemWindowManager");
            Method getInstanceMethod = semWindowManager.getMethod("getInstance");
            Object manager = getInstanceMethod.invoke(null);

            if (manager != null) {
                Class<?>[] parameterTypes = new Class<?>[2];
                parameterTypes[0] = ComponentName.class;
                parameterTypes[1] = boolean.class;
                Method requestMetaKeyEventMethod = semWindowManager.getDeclaredMethod("requestMetaKeyEvent", parameterTypes);
                requestMetaKeyEventMethod.invoke(manager, this.getComponentName(), enabled);
            }
            else {
                LimeLog.warning("SemWindowManager.getInstance() returned null");
            }
        } catch (ClassNotFoundException | NoSuchMethodException | InvocationTargetException |
                 IllegalAccessException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onUserLeaveHint() {
        super.onUserLeaveHint();

        // PiP is only supported on Oreo and later, and we don't need to manually enter PiP on
        // Android S and later. On Android R, we will use onPictureInPictureRequested() instead.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            if (autoEnterPip && !isOnExternalDisplay()) {
                try {
                    // This has thrown all sorts of weird exceptions on Samsung devices
                    // running Oreo. Just eat them and close gracefully on leave, rather
                    // than crashing.
                    enterPictureInPictureMode(getPictureInPictureParams(false));
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }

    @Override
    @TargetApi(Build.VERSION_CODES.R)
    public boolean onPictureInPictureRequested() {
        // Enter PiP when requested unless we're on Android 12 which supports auto-enter.
        if (autoEnterPip && Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            enterPictureInPictureMode(getPictureInPictureParams(false));
        }
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);

        // We can't guarantee the state of modifiers keys which may have
        // lifted while focus was not on us. Clear the modifier state.
        this.modifierFlags = 0;

        // With Android native pointer capture, capture is lost when focus is lost,
        // so it must be requested again when focus is regained.
        inputCaptureProvider.onWindowFocusChanged(hasFocus);
    }

    private boolean isRefreshRateEqualMatch(float refreshRate) {
        return refreshRate >= prefConfig.fps &&
                refreshRate <= prefConfig.fps + 3;
    }

    private boolean isRefreshRateGoodMatch(float refreshRate) {
        return refreshRate >= prefConfig.fps &&
                Math.round(refreshRate) % prefConfig.fps <= 3;
    }

    private boolean shouldIgnoreInsetsForResolution(int width, int height) {
        // Never ignore insets for non-native resolutions
        if (!PreferenceConfiguration.isNativeResolution(width, height)) {
            return false;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display display = getActiveDisplay(Game.this, prefConfig);
            for (Display.Mode candidate : display.getSupportedModes()) {
                // Ignore insets if this is an exact match for the display resolution
                if ((width == candidate.getPhysicalWidth() && height == candidate.getPhysicalHeight()) ||
                        (height == candidate.getPhysicalWidth() && width == candidate.getPhysicalHeight())) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean mayReduceRefreshRate() {
        if (pocketFrameGen || pocketLsfg) {
            return false; // frame generation needs the screen at its fastest
        }
        return prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_CAP_FPS ||
                prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_MAX_SMOOTHNESS ||
                (prefConfig.framePacing == PreferenceConfiguration.FRAME_PACING_BALANCED && prefConfig.reduceRefreshRate);
    }

    public boolean isOnExternalDisplay() {
        return onExternelDisplay;
    }

    private float prepareDisplayForRendering(Display currentDisplay) {
        WindowManager.LayoutParams windowLayoutParams = getWindow().getAttributes();
        float displayRefreshRate;

        // On M, we can explicitly set the optimal display mode
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Display.Mode bestMode = currentDisplay.getMode();
            boolean isNativeResolutionStream = PreferenceConfiguration.isNativeResolution(prefConfig.width, prefConfig.height);
            boolean refreshRateIsGood = isRefreshRateGoodMatch(bestMode.getRefreshRate());
            boolean refreshRateIsEqual = isRefreshRateEqualMatch(bestMode.getRefreshRate());

            LimeLog.info("Current display mode: "+bestMode.getPhysicalWidth()+"x"+
                    bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

            for (Display.Mode candidate : currentDisplay.getSupportedModes()) {
                boolean refreshRateReduced = candidate.getRefreshRate() < bestMode.getRefreshRate();
                boolean resolutionReduced = candidate.getPhysicalWidth() < bestMode.getPhysicalWidth() ||
                        candidate.getPhysicalHeight() < bestMode.getPhysicalHeight();
                boolean resolutionFitsStream = candidate.getPhysicalWidth() >= prefConfig.width &&
                        candidate.getPhysicalHeight() >= prefConfig.height;

                LimeLog.info("Examining display mode: "+candidate.getPhysicalWidth()+"x"+
                        candidate.getPhysicalHeight()+"x"+candidate.getRefreshRate());

                if (candidate.getPhysicalWidth() > 4096 && prefConfig.width <= 4096) {
                    // Avoid resolutions options above 4K to be safe
                    continue;
                }

                // On non-4K streams, we force the resolution to never change unless it's above
                // 60 FPS, which may require a resolution reduction due to HDMI bandwidth limitations,
                // or it's a native resolution stream.
                if (prefConfig.width < 3840 && prefConfig.fps <= 60 && !isNativeResolutionStream) {
                    if (currentDisplay.getMode().getPhysicalWidth() != candidate.getPhysicalWidth() ||
                            currentDisplay.getMode().getPhysicalHeight() != candidate.getPhysicalHeight()) {
                        continue;
                    }
                }

                // Make sure the resolution doesn't regress unless if it's over 60 FPS
                // where we may need to reduce resolution to achieve the desired refresh rate.
                if (resolutionReduced && !(prefConfig.fps > 60 && resolutionFitsStream)) {
                    continue;
                }

                if (mayReduceRefreshRate() && refreshRateIsEqual && !isRefreshRateEqualMatch(candidate.getRefreshRate())) {
                    // If we had an equal refresh rate and this one is not, skip it. In min latency
                    // mode, we want to always prefer the highest frame rate even though it may cause
                    // microstuttering.
                    continue;
                }
                else if (refreshRateIsGood) {
                    // We've already got a good match, so if this one isn't also good, it's not
                    // worth considering at all.
                    if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                        continue;
                    }

                    if (mayReduceRefreshRate()) {
                        // User asked for the lowest possible refresh rate, so don't raise it if we
                        // have a good match already
                        if (candidate.getRefreshRate() > bestMode.getRefreshRate()) {
                            continue;
                        }
                    }
                    else {
                        // User asked for the highest possible refresh rate, so don't reduce it if we
                        // have a good match already
                        if (refreshRateReduced) {
                            continue;
                        }
                    }
                }
                else if (!isRefreshRateGoodMatch(candidate.getRefreshRate())) {
                    // We didn't have a good match and this match isn't good either, so just don't
                    // reduce the refresh rate.
                    if (refreshRateReduced) {
                        continue;
                    }
                } else {
                    // We didn't have a good match and this match is good. Prefer this refresh rate
                    // even if it reduces the refresh rate. Lowering the refresh rate can be beneficial
                    // when streaming a 60 FPS stream on a 90 Hz device. We want to select 60 Hz to
                    // match the frame rate even if the active display mode is 90 Hz.
                }

                bestMode = candidate;
                refreshRateIsGood = isRefreshRateGoodMatch(candidate.getRefreshRate());
                refreshRateIsEqual = isRefreshRateEqualMatch(candidate.getRefreshRate());
            }

            LimeLog.info("Best display mode: "+bestMode.getPhysicalWidth()+"x"+
                    bestMode.getPhysicalHeight()+"x"+bestMode.getRefreshRate());

            // Only apply new window layout parameters if we've actually changed the display mode
            if (currentDisplay.getMode().getModeId() != bestMode.getModeId()) {
                // If we only changed refresh rate and we're on an OS that supports Surface.setFrameRate()
                // use that instead of using preferredDisplayModeId to avoid the possibility of triggering
                // bugs that can cause the system to switch from 4K60 to 4K24 on Chromecast 4K.
                if (prefConfig.enforceDisplayMode ||
                        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        currentDisplay.getMode().getPhysicalWidth() != bestMode.getPhysicalWidth() ||
                        currentDisplay.getMode().getPhysicalHeight() != bestMode.getPhysicalHeight()) {
                    // Apply the display mode change
                    windowLayoutParams.preferredDisplayModeId = bestMode.getModeId();
                    getWindow().setAttributes(windowLayoutParams);
                }
                else {
                    LimeLog.info("Using setFrameRate() instead of preferredDisplayModeId due to matching resolution");
                }
            }
            else {
                LimeLog.info("Current display mode is already the best display mode");
            }

            displayRefreshRate = bestMode.getRefreshRate();
        }
        // On L, we can at least tell the OS that we want a refresh rate
        else {
            float bestRefreshRate = currentDisplay.getRefreshRate();
            for (float candidate : currentDisplay.getSupportedRefreshRates()) {
                LimeLog.info("Examining refresh rate: "+candidate);

                if (candidate > bestRefreshRate) {
                    // Ensure the frame rate stays around 60 Hz for <= 60 FPS streams
                    if (prefConfig.fps <= 60) {
                        if (candidate >= 63) {
                            continue;
                        }
                    }

                    bestRefreshRate = candidate;
                }
            }

            LimeLog.info("Selected refresh rate: "+bestRefreshRate);
            windowLayoutParams.preferredRefreshRate = bestRefreshRate;
            displayRefreshRate = bestRefreshRate;

            // Apply the refresh rate change
            getWindow().setAttributes(windowLayoutParams);
        }

        // Until Marshmallow, we can't ask for a 4K display mode, so we'll
        // need to hint the OS to provide one.
        boolean aspectRatioMatch = false;
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            // We'll calculate whether we need to scale by aspect ratio. If not, we'll use
            // setFixedSize so we can handle 4K properly. The only known devices that have
            // >= 4K screens have exactly 4K screens, so we'll be able to hit this good path
            // on these devices. On Marshmallow, we can start changing to 4K manually but no
            // 4K devices run 6.0 at the moment.
            Point screenSize = new Point(0, 0);
            currentDisplay.getSize(screenSize);

            double screenAspectRatio = ((double)screenSize.y) / screenSize.x;
            double streamAspectRatio = ((double)displayHeight) / displayWidth;
            if (Math.abs(screenAspectRatio - streamAspectRatio) < 0.001|| isOnExternalDisplay()) {
                LimeLog.info("Stream has compatible aspect ratio with output display");
                aspectRatioMatch = true;
            }
        }

        // Don't do setFixedSize since it might not update the view dimensions correctly when entering PiP mode
        if (!(prefConfig.videoScaleMode == PreferenceConfiguration.ScaleMode.STRETCH || aspectRatioMatch)) {
            // Set the surface to scale based on the aspect ratio of the stream
            streamContainer.setDesiredAspectRatio((double)displayWidth / (double)displayHeight);
            streamContainer.setFillDisplay(prefConfig.videoScaleMode == PreferenceConfiguration.ScaleMode.FILL);
            LimeLog.info("surfaceChanged-->"+(double)displayWidth / (double)displayHeight);
            LimeLog.info("scaleMode-->"+prefConfig.videoScaleMode);
        }

        // Set the desired refresh rate that will get passed into setFrameRate() later
        desiredRefreshRate = displayRefreshRate;

        if (getPackageManager().hasSystemFeature(PackageManager.FEATURE_TELEVISION) ||
                getPackageManager().hasSystemFeature(PackageManager.FEATURE_LEANBACK)
                || isOnExternalDisplay()) {// TVs may take a few moments to switch refresh rates, and we can probably assume
            // it will be eventually activated.
            // external displays cant be compared with displaymanager currents display refreshrate
            // TODO: Improve this
            return displayRefreshRate;
        }
        else {
            // Use the lower of the current refresh rate and the selected refresh rate.
            // The preferred refresh rate may not actually be applied (ex: Battery Saver mode).
            return Math.min(currentDisplay.getRefreshRate(), displayRefreshRate);
        }
    }

    @SuppressLint("InlinedApi")
    private final Runnable hideSystemUi = new Runnable() {
        @Override
        public void run() {
            // TODO: Do we want to use WindowInsetsController here on R+ instead of
            // SYSTEM_UI_FLAG_IMMERSIVE_STICKY? They seem to do the same thing as of S...

            // In multi-window mode on N+, we need to drop our layout flags or we'll
            // be drawing underneath the system UI.
            if (!prefConfig.fullScreen || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInMultiWindowMode())) {
                Game.this.getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
            }
            else {
                // Use immersive mode
                Game.this.getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_LAYOUT_STABLE |
                                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION |
                                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                                View.SYSTEM_UI_FLAG_FULLSCREEN |
                                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            }
        }
    };

    private void hideSystemUi(int delay) {
        Handler h = getWindow().getDecorView().getHandler();
        if (h != null) {
            h.removeCallbacks(hideSystemUi);
            h.postDelayed(hideSystemUi, delay);
        }
    }

    @Override
    @TargetApi(Build.VERSION_CODES.N)
    public void onMultiWindowModeChanged(boolean isInMultiWindowMode) {
        super.onMultiWindowModeChanged(isInMultiWindowMode);

        // In multi-window, we don't want to use the full-screen layout
        // flag. It will cause us to collide with the system UI.
        // This function will also be called for PiP so we can cover
        // that case here too.
        if (isInMultiWindowMode) {
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decoderRenderer.notifyVideoBackground();
        }
        else {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decoderRenderer.notifyVideoForeground();
        }

        // Correct the system UI visibility flags
        hideSystemUi(50);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        com.limelight.pocket.apps.HomeScreen.streaming = false;

        instance = null;
        timerHandler.removeCallbacksAndMessages(null);
        if (streamMenu != null) {
            streamMenu.hide();
        }

        if (prefConfig.enableFullExDisplay) handleDisplayRemoved();

        if (controllerHandler != null) {
            controllerHandler.destroy();
        }
        if (keyboardTranslator != null) {
            InputManager inputManager = (InputManager) getSystemService(Context.INPUT_SERVICE);
            inputManager.unregisterInputDeviceListener(keyboardTranslator);
        }

        if (lowLatencyWifiLock != null) {
            lowLatencyWifiLock.release();
        }
        if (highPerfWifiLock != null) {
            highPerfWifiLock.release();
        }

        // Save zoom/pan before other cleanup
        if (prefConfig != null && prefConfig.rememberZoomPan && panZoomHandler != null) {
            SharedPreferences basePrefs = PreferenceManager.getDefaultSharedPreferences(this);
            basePrefs.edit()
                    .putFloat("number_zoom_scale", panZoomHandler.getScaleFactor())
                    .putFloat("number_pan_offset_x", panZoomHandler.getChildX())
                    .putFloat("number_pan_offset_y", panZoomHandler.getChildY())
                    .apply();
        }

        if (connectedToUsbDriverService) {
            // Unbind from the discovery service
            unbindService(usbDriverServiceConnection);
        }

        // Destroy the capture provider
        inputCaptureProvider.destroy();
        streamContainer.onDestroy();
    }

    @Override
    protected void onPause() {
        // The frame you leave on: the PC's card on Streaming shows it (where you left off)
        if (connected && streamContainer != null) {
            com.limelight.pocket.StreamScreenshot.captureSession(this, streamContainer.getSurfaceView(),
                    pocketPcUuid(), appId);
        }
        if (isFinishing()) {
            // Stop any further input device notifications before we lose focus (and pointer capture)
            if (controllerHandler != null) {
                controllerHandler.stop();
            }

            // Ungrab input to prevent further input device notifications
            setInputGrabState(false);
        }

        super.onPause();
    }

    @Override
    protected void onStop() {
        super.onStop();

        // Artemis Pocket: the screen went off or the app was left mid-game. The game keeps
        // running on the PC; the next console screen brings the stream straight back.
        if (!isFinishing() && connected && !quitOnStop && !pocketSwitching && PocketPrefs.seamlessResume(this)) {
            ResumeTicket.arm(this, ResumeTicket.REASON_SUSPEND, 0, 0, -1);
        }
        pocketRecordPlaytime();
        pocketMic.stop();
        stopPocketMacro();

        SpinnerDialog.closeDialogs(this);
        Dialog.closeDialogs();

        if (virtualController != null) {
            virtualController.hide();
        }
        if (keyBoardController != null) {
            keyBoardController.hide();
        }

        if(keyBoardLayoutController!=null){
            keyBoardLayoutController.hide();
        }

        if (conn != null) {
            int videoFormat = decoderRenderer.getActiveVideoFormat();

            displayedFailureDialog = true;
            stopConnection();
            String message = null;
            String selectedVideoFormat = "";

            int averageEndToEndLat = decoderRenderer.getAverageEndToEndLatency();
            int averageDecoderLat = decoderRenderer.getAverageDecoderLatency();

            if (averageEndToEndLat > 0) {
                message = getResources().getString(R.string.conn_client_latency) + " " + averageEndToEndLat + " ms";
                if (averageDecoderLat > 0) {
                    message += " (" + getResources().getString(R.string.conn_client_latency_hw) + " " + averageDecoderLat + " ms)";
                }
            } else if (averageDecoderLat > 0) {
                message = getResources().getString(R.string.conn_hardware_latency) + " " + averageDecoderLat + " ms";
            }

            // Add the video codec to the post-stream toast
            selectedVideoFormat += " [";

            if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_H264) != 0) {
                selectedVideoFormat += "H.264";
            } else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_H265) != 0) {
                selectedVideoFormat += "HEVC";
            } else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_AV1) != 0) {
                selectedVideoFormat += "AV1";
            } else if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_PYROWAVE) != 0) {
                selectedVideoFormat += "PyroWave";
            }
            else {
                selectedVideoFormat += "UNKNOWN";
            }

            if ((videoFormat & MoonBridge.VIDEO_FORMAT_MASK_10BIT) != 0) {
                selectedVideoFormat += " HDR";
            }

            selectedVideoFormat += "]";

            if (message != null) {
                message += selectedVideoFormat;
            }

            if (message != null) {
                if (prefConfig.enableLatencyToast) {
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                }
            }

            // Clear the tombstone count if we terminated normally
            if (!reportedCrash && tombstonePrefs.getInt("CrashCount", 0) != 0) {
                tombstonePrefs.edit()
                        .putInt("CrashCount", 0)
                        .putInt("LastNotifiedCrashCount", 0)
                        .apply();
            }
            if(prefConfig.enablePerfLogging && decoderRenderer.performanceWasTracked()) {
                new PerformanceDataTracker().savePerformanceStatistics(
                        getBaseContext(),
                        Build.MODEL,
                        Build.VERSION.SDK_INT + "",
                        BuildConfig.VERSION_NAME,
                        selectedVideoFormat,
                        decoderRenderer.getMinDecoderLatency(),
                        decoderRenderer.getMinDecoderLatencyFullLog(),
                        String.valueOf((prefConfig.bitrate / 1000)),
                        displayWidth + "x" + displayHeight,
                        prefConfig.fps + " hz",
                        decoderRenderer.getAverageDecoderLatency() + " ms",
                        PreferenceConfiguration.getSelectedFramePacingName(getBaseContext()),
                        formatCurrentTime(System.currentTimeMillis())
                );
            }

        }

        finish();
    }

    public static String formatCurrentTime(long currentTimeMillis) {
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        Date date = new Date(currentTimeMillis);
        return dateFormat.format(date);
    }

    private void setInputGrabState(boolean grab) {
        // Grab/ungrab the mouse cursor
        if (grab) {
            inputCaptureProvider.enableCapture();

            // Enabling capture may hide the cursor again, so
            // we will need to show it again.
            if (cursorVisible) {
                inputCaptureProvider.showCursor();
            }
        }
        else {
            inputCaptureProvider.disableCapture();
        }

        // Grab/ungrab system keyboard shortcuts
        setMetaKeyCaptureState(grab);

        grabbedInput = grab;
    }

    private final Runnable toggleGrab = new Runnable() {
        @Override
        public void run() {
            setInputGrabState(!grabbedInput);
        }
    };

    // Returns true if the key stroke was consumed
    private boolean handleSpecialKeys(int androidKeyCode, boolean down) {
        int modifierMask = 0;
        int nonModifierKeyCode = KeyEvent.KEYCODE_UNKNOWN;

        if (androidKeyCode == KeyEvent.KEYCODE_CTRL_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_CTRL_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_CTRL;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_SHIFT_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_SHIFT_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_SHIFT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_ALT_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
            if (prefConfig.rightAltAsMeta && androidKeyCode == KeyEvent.KEYCODE_ALT_RIGHT) {
                // Remap Right Alt → Command (VK_LWIN) for Mac streaming
                if (down) {
                    modifierFlags |= KeyboardPacket.MODIFIER_META;
                } else {
                    modifierFlags &= ~KeyboardPacket.MODIFIER_META;
                }
                conn.sendKeyboardInput((short) KeyboardTranslator.VK_LWIN,
                        down ? KeyboardPacket.KEY_DOWN : KeyboardPacket.KEY_UP,
                        (byte) modifierFlags, (byte) 0);
                return true;
            }
            modifierMask = KeyboardPacket.MODIFIER_ALT;
        }
        else if (androidKeyCode == KeyEvent.KEYCODE_META_LEFT ||
                androidKeyCode == KeyEvent.KEYCODE_META_RIGHT) {
            modifierMask = KeyboardPacket.MODIFIER_META;
        }
        else {
            nonModifierKeyCode = androidKeyCode;
        }

        if (down) {
            this.modifierFlags |= modifierMask;
        }
        else {
            this.modifierFlags &= ~modifierMask;
        }

        // Handle the special combos on the key up
        if (waitingForAllModifiersUp || specialKeyCode != KeyEvent.KEYCODE_UNKNOWN) {
            if (specialKeyCode == androidKeyCode) {
                // If this is a key up for the special key itself, eat that because the host never saw the original key down
                return true;
            }
            else if (modifierFlags != 0) {
                // While we're waiting for modifiers to come up, eat all key downs and allow all key ups to pass
                return down;
            }
            else {
                // When all modifiers are up, perform the special action
                switch (specialKeyCode) {
                    // Toggle input grab
                    case KeyEvent.KEYCODE_Z:
                        Handler h = getWindow().getDecorView().getHandler();
                        if (h != null) {
                            h.postDelayed(toggleGrab, 250);
                        }
                        break;

                    // Quit
                    case KeyEvent.KEYCODE_Q:
                        finish();
                        break;

                    // Toggle cursor visibility
                    case KeyEvent.KEYCODE_C:
                        if (!grabbedInput) {
                            inputCaptureProvider.enableCapture();
                            grabbedInput = true;
                        }
                        cursorVisible = !cursorVisible;
                        if (cursorVisible) {
                            inputCaptureProvider.showCursor();
                        } else {
                            inputCaptureProvider.hideCursor();
                        }
                        break;

                    default:
                        break;
                }

                // Reset special key state
                specialKeyCode = KeyEvent.KEYCODE_UNKNOWN;
                waitingForAllModifiersUp = false;
            }
        }
        // Check if Ctrl+Alt+Shift is down when a non-modifier key is pressed
        else if ((modifierFlags & (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT)) ==
                (KeyboardPacket.MODIFIER_CTRL | KeyboardPacket.MODIFIER_ALT | KeyboardPacket.MODIFIER_SHIFT) &&
                (down && nonModifierKeyCode != KeyEvent.KEYCODE_UNKNOWN)) {
            switch (androidKeyCode) {
                case KeyEvent.KEYCODE_Z:
                case KeyEvent.KEYCODE_Q:
                case KeyEvent.KEYCODE_C:
                    // Remember that a special key combo was activated, so we can consume all key
                    // events until the modifiers come up
                    specialKeyCode = androidKeyCode;
                    waitingForAllModifiersUp = true;
                    return true;

                default:
                    // This isn't a special combo that we consume on the client side
                    return false;
            }
        }

        // Not a special combo
        return false;
    }

    // We cannot simply use modifierFlags for all key event processing, because
    // some IMEs will not generate real key events for pressing Shift. Instead
    // they will simply send key events with isShiftPressed() returning true,
    // and we will need to send the modifier flag ourselves.
    private byte getModifierState(KeyEvent event) {
        // Start with the global modifier state to ensure we cover the case
        // detailed in https://github.com/moonlight-stream/moonlight-android/issues/840
        byte modifier = getModifierState();
        if (event.isShiftPressed()) {
            modifier |= KeyboardPacket.MODIFIER_SHIFT;
        }
        if (event.isCtrlPressed()) {
            modifier |= KeyboardPacket.MODIFIER_CTRL;
        }
        if (event.isAltPressed()) {
            // When Right Alt is remapped to Meta, only treat Alt as held if Left Alt is specifically pressed
            if (!prefConfig.rightAltAsMeta || (event.getMetaState() & KeyEvent.META_ALT_LEFT_ON) != 0) {
                modifier |= KeyboardPacket.MODIFIER_ALT;
            }
        }
        if (event.isMetaPressed()) {
            modifier |= KeyboardPacket.MODIFIER_META;
        }
        return modifier;
    }

    private byte getModifierState() {
        return (byte) modifierFlags;
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        return handleKeyDown(event) || super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean handleKeyDown(KeyEvent event) {
        if (pocketKeyMonitorUntil != 0 && event.getRepeatCount() == 0) {
            if (android.os.SystemClock.uptimeMillis() < pocketKeyMonitorUntil) {
                showPocketToast(describeKeyForMonitor(event), true, 1800);
            }
            else {
                pocketKeyMonitorUntil = 0;
            }
        }

        // Artemis Pocket keys first: handheld Home/Back buttons are often flagged as
        // "virtual" keys, which the code below would otherwise pass straight to Android.
        if (handlePocketKey(event, true)) {
            return true;
        }

        // Pass-through virtual navigation keys
        if ((event.getFlags() & KeyEvent.FLAG_VIRTUAL_HARD_KEY) != 0) {
            return false;
        }

        int deviceId = event.getDeviceId();
        if (prefConfig.ignoreSynthEvents && deviceId <= 0) {
            return false;
        }

        // Handle a synthetic back button event that some Android OS versions
        // create as a result of a right-click. This event WILL repeat if
        // the right mouse button is held down, so we ignore those.
        int eventSource = event.getSource();
        if ((eventSource == InputDevice.SOURCE_MOUSE ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE) &&
                event.getKeyCode() == KeyEvent.KEYCODE_BACK) {

            // Send the right mouse button event if mouse back and forward
            // are disabled. If they are enabled, handleMotionEvent() will take
            // care of this.
            if (!prefConfig.mouseNavButtons) {
                conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
            }

            // Always return true, otherwise the back press will be propagated
            // up to the parent and finish the activity.
            return true;
        }

        boolean handled = false;

        if (ControllerHandler.isGameControllerDevice(event.getDevice())) {
            // Always try the controller handler first, unless it's an alphanumeric keyboard device.
            // Otherwise, controller handler will eat keyboard d-pad events.
            handled = controllerHandler.handleButtonDown(event);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            // Let this method take duplicate key down events
            if (handleSpecialKeys(event.getKeyCode(), true)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbedInput) {
                return false;
            }

            // We'll send it as a raw key event if we have a key mapping, otherwise we'll send it
            // as UTF-8 text (if it's a printable character).
            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getScanCode(), deviceId);
            if (translated == 0) {
                if (prefConfig.backAsMeta && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    translated = 0x5b; // Meta key
                } else {
                    // Make sure it has a valid Unicode representation and it's not a dead character
                    // (which we don't support). If those are true, we can send it as UTF-8 text.
                    //
                    // NB: We need to be sure this happens before the getRepeatCount() check because
                    // UTF-8 events don't auto-repeat on the host side.
                    int unicodeChar = event.getUnicodeChar();
                    if ((unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0) {
                        conn.sendUtf8Text(""+(char)unicodeChar);
                        return true;
                    }

                    return false;
                }
            }

            // Eat repeat down events
            if (event.getRepeatCount() > 0) {
                return true;
            }

            conn.sendKeyboardInput(translated, KeyboardPacket.KEY_DOWN, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), deviceId) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
        }

        return true;
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        return handleKeyUp(event) || super.onKeyUp(keyCode, event);
    }

    @Override
    public boolean handleKeyUp(KeyEvent event) {
        if (handlePocketKey(event, false)) {
            return true;
        }

        // Pass-through virtual navigation keys
        if ((event.getFlags() & KeyEvent.FLAG_VIRTUAL_HARD_KEY) != 0) {
            return false;
        }

        int deviceId = event.getDeviceId();
        if (prefConfig.ignoreSynthEvents && deviceId <= 0) {
            return false;
        }

        // Handle a synthetic back button event that some Android OS versions
        // create as a result of a right-click.
        int eventSource = event.getSource();
        if ((eventSource == InputDevice.SOURCE_MOUSE ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE) &&
                event.getKeyCode() == KeyEvent.KEYCODE_BACK) {

            // Send the right mouse button event if mouse back and forward
            // are disabled. If they are enabled, handleMotionEvent() will take
            // care of this.
            if (!prefConfig.mouseNavButtons) {
                conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
            }

            // Always return true, otherwise the back press will be propagated
            // up to the parent and finish the activity.
            return true;
        }

        boolean handled = false;
        if (ControllerHandler.isGameControllerDevice(event.getDevice())) {
            // Always try the controller handler first, unless it's an alphanumeric keyboard device.
            // Otherwise, controller handler will eat keyboard d-pad events.
            handled = controllerHandler.handleButtonUp(event);
        }

        // Try the keyboard handler if it wasn't handled as a game controller
        if (!handled) {
            if (handleSpecialKeys(event.getKeyCode(), false)) {
                return true;
            }

            // Pass through keyboard input if we're not grabbing
            if (!grabbedInput) {
                return false;
            }

            short translated = keyboardTranslator.translate(event.getKeyCode(), event.getScanCode(), deviceId);
            if (translated == 0) {
                if (prefConfig.backAsMeta && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                    translated = 0x5b; // Meta key
                } else {
                    // If we sent this event as UTF-8 on key down, also report that it was handled
                    // when we get the key up event for it.
                    int unicodeChar = event.getUnicodeChar();
                    return (unicodeChar & KeyCharacterMap.COMBINING_ACCENT) == 0 && (unicodeChar & KeyCharacterMap.COMBINING_ACCENT_MASK) != 0;
                }
            }

            conn.sendKeyboardInput(translated, KeyboardPacket.KEY_UP, getModifierState(event),
                    keyboardTranslator.hasNormalizedMapping(event.getKeyCode(), deviceId) ? 0 : MoonBridge.SS_KBE_FLAG_NON_NORMALIZED);
        }

        return true;
    }

    /**
     * Artemis Pocket: on low battery (and not charging), stream at 720p/60 with a lower bitrate
     * so the session lasts longer. Only this session is affected; settings are untouched.
     */
    private void applyPocketBatterySaver() {
        if (!PocketPrefs.autoBatterySaver(this) || prefConfig == null) {
            return;
        }
        Intent battery = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery == null) {
            return;
        }
        int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0);
        if (level < 0 || scale <= 0 || plugged != 0) {
            return;
        }
        int pct = Math.round(level * 100f / scale);
        if (pct > 20) {
            return;
        }
        if (prefConfig.width * prefConfig.height > 1280 * 720) {
            prefConfig.width = 1280;
            prefConfig.height = 720;
        }
        if (prefConfig.fps > 60) {
            prefConfig.fps = 60;
        }
        prefConfig.bitrate = Math.min(prefConfig.bitrate, 15000);
        Toast.makeText(this, getString(R.string.pocket_battery_saver_on, pct), Toast.LENGTH_LONG).show();
    }

    /** Artemis Pocket: tap the Xbox Guide button on the PC (from the quick menu). */
    public void pressGuideButton() {
        if (controllerHandler == null) {
            return;
        }
        // Paced inside the controller handler, so quick repeats stay separate presses
        controllerHandler.pulseFlag(ControllerHandler.POCKET_GUIDE);
    }

    // ---- Artemis Pocket: buttons, actions and the radial menu ---------------------------------

    private void setupPocketControls() {
        ButtonGestures.Callbacks callbacks = new ButtonGestures.Callbacks() {
            @Override
            public void runAction(int button, PocketAction action) {
                performPocketAction(action, button, true);
            }

            @Override
            public void passThrough(int button, boolean down) {
                if (button == ButtonActions.BUTTON_HOME && !down) {
                    goToAndroidHome();
                }
                else if (button == ButtonActions.BUTTON_MENU && down) {
                    toggleQuickMenu();
                }
            }

            @Override
            public void openRadialHeld(int button) {
                openRadial(button);
            }

            @Override
            public void holdAction(int button, PocketAction action, boolean down) {
                pressPocketControllerButton(action, down);
            }

            @Override
            public void releaseRadialHeld(int button) {
                if (radialMenu != null && radialMenu.isShowing() && radialHeldBy == button) {
                    PocketAction chosen = radialMenu.getSelectedAction();
                    closeRadial(chosen != null);
                    if (chosen != null) {
                        performPocketAction(chosen, -1, true);
                    }
                }
            }
        };
        pocketGestures = new ButtonGestures[ButtonActions.BUTTON_COUNT];
        for (int b = 0; b < ButtonActions.BUTTON_COUNT; b++) {
            pocketGestures[b] = new ButtonGestures(b, callbacks);
            pocketGestures[b].configure(
                    ButtonActions.get(this, b, ButtonActions.GESTURE_TAP),
                    ButtonActions.get(this, b, ButtonActions.GESTURE_DOUBLE),
                    ButtonActions.get(this, b, ButtonActions.GESTURE_HOLD));
        }

        ViewGroup content = findViewById(android.R.id.content);
        radialMenu = new RadialMenuView(this);
        content.addView(radialMenu, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        streamMenu = new StreamMenuView(this);
        streamMenu.setConfirmLabel(getString(R.string.pocket_sm_confirm));
        content.addView(streamMenu, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        float d = getResources().getDisplayMetrics().density;
        pocketActionToast = new TextView(this);
        pocketActionToast.setBackgroundResource(R.drawable.pocket_glass_pill);
        pocketActionToast.setTextColor(0xFFFFFFFF);
        pocketActionToast.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        pocketActionToast.setPadding((int) (14 * d), (int) (6 * d), (int) (14 * d), (int) (6 * d));
        pocketActionToast.setVisibility(View.GONE);
        FrameLayout.LayoutParams toastLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        toastLp.topMargin = (int) (14 * d);
        content.addView(pocketActionToast, toastLp);
    }

    private void showPocketActionToast(String text) {
        showPocketToast(text, false, 900);
    }

    private void showPocketToast(String text, boolean force, long holdMs) {
        if (pocketActionToast == null || (!force && !PocketPrefs.actionFeedback(this))) {
            return;
        }
        final View toast = pocketActionToast;
        boolean hidden = toast.getVisibility() != View.VISIBLE || toast.getAlpha() < 0.05f;
        toast.animate().cancel();
        pocketActionToast.setText(text);
        toast.setVisibility(View.VISIBLE);
        final Runnable leave = () -> toast.animate().alpha(0f).translationY(-6 * getResources().getDisplayMetrics().density)
                .setStartDelay(holdMs).setDuration(260).setInterpolator(com.limelight.pocket.ui.PocketUi.EASE)
                .withEndAction(() -> {
                    toast.setVisibility(View.GONE);
                    toast.setTranslationY(0);
                    toast.animate().setStartDelay(0);
                }).start();
        if (hidden && PocketPrefs.animationsEnabled(this)) {
            // Drops in with a little spring, then floats away
            toast.setAlpha(0f);
            toast.setTranslationY(-14 * getResources().getDisplayMetrics().density);
            toast.setScaleX(0.9f);
            toast.setScaleY(0.9f);
            toast.animate().alpha(1f).translationY(0).scaleX(1f).scaleY(1f).setStartDelay(0).setDuration(420)
                    .setInterpolator(com.limelight.pocket.ui.Spring.POP).withEndAction(leave).start();
        }
        else {
            toast.setAlpha(1f);
            toast.setTranslationY(0);
            toast.setScaleX(1f);
            toast.setScaleY(1f);
            com.limelight.pocket.ui.PocketMotion.bump(toast);
            leave.run();
        }
    }

    private static String describeKeyForMonitor(KeyEvent event) {
        String name = KeyEvent.keyCodeToString(event.getKeyCode()).replace("KEYCODE_", "");
        InputDevice device = event.getDevice();
        return name + "  \u00b7  scan " + event.getScanCode()
                + (device != null ? "  \u00b7  " + device.getName() : "");
    }

    private void toggleQuickMenu() {
        if (streamMenu != null && streamMenu.isShowing()) {
            streamMenu.hide();
        }
        else if (gameMenuCallbacks != null && gameMenuCallbacks.isMenuOpen()) {
            gameMenuCallbacks.hideMenu();
        }
        else {
            showGameMenu(null);
        }
    }

    /**
     * Holds Guide, View or Start down on the PC until released, so a long press on the
     * handheld is a long press on the PC (Windows: hold Guide for the app switcher).
     */
    private void pressPocketControllerButton(PocketAction action, boolean down) {
        if (controllerHandler == null) {
            return;
        }
        int flags = com.limelight.pocket.PadMapping.flags(action);
        if (flags == 0) {
            if (down) {
                performPocketAction(action, -1, true);
            }
            return;
        }
        if (down && (action == PocketAction.GUIDE || action == PocketAction.VIEW || action == PocketAction.START)) {
            // (Extra buttons used like paddles stay quiet: no note on every press)
            showPocketActionToast(action.shortLabel(this));
        }
        for (int bit : com.limelight.pocket.PadMapping.changed(0, flags)) {
            controllerHandler.setEmulatedFlag(bit, down);
        }
    }

    // ---- Artemis Pocket: macros (recorded button sequences) -----------------------------------

    private final android.os.Handler pocketMacroHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private int pocketMacroFlags;

    /** Plays a recorded macro on the PC (a new one replaces one still playing). */
    private void playPocketMacro(int slot) {
        com.limelight.pocket.Macro macro = ButtonActions.getMacro(this, slot);
        if (controllerHandler == null) {
            return;
        }
        if (macro == null) {
            Toast.makeText(this, getString(R.string.pocket_macro_empty_toast, slot + 1), Toast.LENGTH_SHORT).show();
            return;
        }
        stopPocketMacro();
        for (com.limelight.pocket.Macro.Step step : macro.steps()) {
            final int flags = step.flags;
            pocketMacroHandler.postDelayed(() -> applyPocketMacroFlags(flags), step.atMs);
        }
    }

    private void applyPocketMacroFlags(int flags) {
        if (controllerHandler == null) {
            return;
        }
        for (int bit : com.limelight.pocket.PadMapping.changed(pocketMacroFlags, flags)) {
            controllerHandler.setEmulatedFlag(bit, (flags & bit) != 0);
        }
        pocketMacroFlags = flags;
    }

    private void stopPocketMacro() {
        pocketMacroHandler.removeCallbacksAndMessages(null);
        if (pocketMacroFlags != 0) {
            applyPocketMacroFlags(0);
        }
    }

    /** Quits the game on the PC without another dialog (the in-stream menu already asked). */
    public void quitNow() {
        quitOnStop = true;
        finish();
    }

    // ---- Artemis Pocket: the in-stream console menu -------------------------------------

    private void openStreamMenu() {
        if (streamMenu == null) {
            if (gameMenuCallbacks != null) {
                gameMenuCallbacks.showMenu(null);
            }
            return;
        }
        if (radialMenu != null && radialMenu.isShowing()) {
            closeRadial();
        }
        if (gameMenuCallbacks != null && gameMenuCallbacks.isMenuOpen()) {
            gameMenuCallbacks.hideMenu();
        }
        if (controllerHandler != null) {
            // Don't leave a stick or button held on the PC while the menu is open
            controllerHandler.releaseAllInputs();
        }
        streamMenuConsumedKeys.clear();

        String title = appName != null ? appName : getString(R.string.app_label);
        StringBuilder sub = new StringBuilder();
        if (pcName != null) {
            sub.append(pcName).append("  \u00b7  ");
        }
        sub.append(getString(UsbLink.isUsbAddress(host) ? R.string.pocket_link_usb : R.string.pocket_link_wifi));
        // Which screen the PC was asked for, so a mirrored picture is easy to explain
        sub.append("  \u00b7  ").append(getString(vDisplay ? R.string.pocket_sm_vdisplay : R.string.pocket_sm_main_screen));
        if (pocketSessionStartMs > 0) {
            long secs = (android.os.SystemClock.elapsedRealtime() - pocketSessionStartMs) / 1000;
            sub.append("  \u00b7  ").append(getString(R.string.pocket_sm_played,
                    android.text.format.DateUtils.formatElapsedTime(secs)));
        }

        StringBuilder stats = new StringBuilder();
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            boolean charging = b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
            if (level >= 0 && scale > 0) {
                int pct = Math.round(level * 100f / scale);
                stats.append(getString(charging ? R.string.pocket_sm_charging : R.string.pocket_sm_battery, pct))
                        .append("  \u00b7  ");
            }
        }
        if (prefConfig != null) {
            stats.append(prefConfig.width).append("\u00d7").append(prefConfig.height)
                    .append("  \u00b7  ").append(Math.round(prefConfig.fps)).append(" fps  \u00b7  ");
        }
        stats.append(android.text.format.DateFormat.getTimeFormat(this).format(new Date()));
        String live = pocketLiveStats();
        if (!live.isEmpty()) {
            stats.append('\n').append(live);
        }

        streamMenu.setHeaderExtra(pocketGraph != null && pocketGraph.hasData() ? pocketGraph : null);
        streamMenu.show(title, sub.toString(), stats.toString(), buildStreamMenuItems(),
                ConsoleActivity.hintA(this, R.string.pocket_hint_select),
                ConsoleActivity.hintB(this, R.string.pocket_hint_back),
                new ConsoleActivity.Hint("\u25c0\u25b6", 0xFFFFFFFF, getString(R.string.pocket_hint_change)));
        // Frosted glass made from the game picture
        // Live frosted glass: the game keeps moving behind the menu card
        final android.view.SurfaceView frostSource = streamContainer != null ? streamContainer.getSurfaceView() : null;
        pocketStartFrost(frostSource, streamMenu::isShowing, bitmap -> streamMenu.setBackdrop(bitmap, frostSource));
    }

    /** Frame generation mode for this game: the game's own setting if it has one, else the global one. */
    private void pocketSetFrameGenMode(int profileMode, String globalValue) {
        String uuid = getIntent().getStringExtra(EXTRA_PC_UUID);
        int appId = getIntent().getIntExtra(EXTRA_APP_ID, 0);
        if (pocketProfileFrameGen != com.limelight.pocket.GameProfile.FRAME_GEN_DEFAULT && uuid != null && appId != 0) {
            com.limelight.pocket.GameProfile.setFrameGen(this, uuid, appId, profileMode);
        }
        else {
            PocketPrefs.prefs(this).edit().putString(PocketPrefs.KEY_FRAME_GEN, globalValue).apply();
        }
        // The picture path changes, so the stream restarts (the game keeps running)
        pocketSwitchStream(ResumeTicket.REASON_QUALITY, 0, -1, -1);
    }

    private List<StreamMenuView.Item> pocketFrameGenItems() {
        List<StreamMenuView.Item> page = new ArrayList<>();
        String current = getString(R.string.pocket_sm_current);
        StreamMenuView.Item off = StreamMenuView.Item.action(getString(R.string.pocket_off), () ->
                pocketSetFrameGenMode(com.limelight.pocket.GameProfile.FRAME_GEN_OFF, PocketPrefs.FRAME_GEN_OFF));
        StreamMenuView.Item builtIn = StreamMenuView.Item.action(getString(R.string.pocket_framegen_builtin), () ->
                pocketSetFrameGenMode(com.limelight.pocket.GameProfile.FRAME_GEN_ON, PocketPrefs.FRAME_GEN_2X))
                .withIcon("SPARKLE");
        StreamMenuView.Item lsfg = StreamMenuView.Item.action(getString(R.string.pocket_framegen_lsfg), () ->
                pocketSetFrameGenMode(com.limelight.pocket.GameProfile.FRAME_GEN_LSFG, PocketPrefs.FRAME_GEN_LSFG))
                .withIcon("STAR");
        off.withIcon("NONE");
        if (pocketLsfg) {
            lsfg.withValue(current);
        }
        else if (pocketFrameGen) {
            builtIn.withValue(current);
        }
        else {
            off.withValue(current);
        }
        page.add(off);
        page.add(builtIn);
        page.add(lsfg);
        if (pocketLsfgBuiltIn && com.limelight.pocket.video.LsfgPipeline.active) {
            // A quick look without it (the same stream, frames shown as they come), and back
            page.add(StreamMenuView.Item.value(getString(R.string.pocket_lsfgb_pause_item), onOff(!pocketLsfgPaused),
                    direction -> {
                        pocketLsfgPaused = !pocketLsfgPaused;
                        streamContainer.setLsfgBypass(pocketLsfgPaused);
                        return onOff(!pocketLsfgPaused);
                    }).withIcon("STAR"));
        }
        else if (pocketLsfg && !pocketLsfgBuiltIn && com.limelight.pocket.LsfgApp.isInstalled(this)) {
            page.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_lsfg_open), () -> {
                if (!com.limelight.pocket.LsfgApp.open(this)) {
                    showPocketToast(getString(R.string.pocket_lsfg_missing_toast), true, 3500);
                }
            }).withIcon("SWAP").withValue(getString(R.string.pocket_sm_lsfg_open_value)));
        }
        page.add(StreamMenuView.Item.repeatable(getString(R.string.pocket_sm_framegen_note), null));
        return page;
    }

    private String onOff(boolean on) {
        return getString(on ? R.string.pocket_on : R.string.pocket_off);
    }

    private StreamMenuView.Item actionItem(final PocketAction action, boolean confirm) {
        Runnable run = () -> performPocketAction(action, -1, true);
        StreamMenuView.Item item = confirm ? StreamMenuView.Item.confirm(action.shortLabel(this), run)
                : StreamMenuView.Item.action(action.shortLabel(this), run);
        return com.limelight.pocket.ui.PocketIcons.has(action.name()) ? item.withIcon(action.name()) : item;
    }

    private List<StreamMenuView.Item> buildStreamMenuItems() {
        List<StreamMenuView.Item> items = new ArrayList<>();

        items.add(StreamMenuView.Item.header(getString(R.string.pocket_sm_header_play)));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_resume), () -> { }).withIcon("PLAY"));
        if (pocketSignInMode && !pocketSwitching) {
            // Signed in already (or the PC helper isn't running): move to the virtual display now
            items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_switch_vdisplay),
                    this::pocketSwitchToVirtualDisplay).withIcon("DESKTOP"));
        }
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_guide),
                () -> performPocketAction(PocketAction.GUIDE, -1, true)).withIcon("GUIDE"));
        items.add(StreamMenuView.Item.value(getString(R.string.pocket_sm_stats),
                onOff(prefConfig != null && prefConfig.enablePerfOverlay), direction -> {
                    toggleHUD();
                    return onOff(prefConfig.enablePerfOverlay);
                }).withIcon("STATS"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_screenshot), this::pocketHandheldScreenshot)
                .withIcon("SCREENSHOT"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_mouse),
                () -> performPocketAction(PocketAction.MOUSE, -1, true)).withIcon("MOUSE"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_keyboard),
                () -> performPocketAction(PocketAction.KEYBOARD, -1, false)).withIcon("KEYBOARD"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_act_touch_keyboard),
                () -> performPocketAction(PocketAction.TOUCH_KEYBOARD, -1, false)).withIcon("TOUCH_KEYBOARD"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_radial), () -> openRadial(-1)).withIcon("RADIAL"));

        items.add(StreamMenuView.Item.header(getString(R.string.pocket_sm_header_handheld)));
        items.add(StreamMenuView.Item.value(getString(R.string.pocket_sm_brightness),
                pocketBrightnessLabel(PocketPrefs.streamBrightness(this)), this::pocketStepBrightness).withIcon("SUN"));
        items.add(StreamMenuView.Item.value(getString(R.string.pocket_sm_volume),
                pocketVolumeLabel(), this::pocketStepVolume).withIcon("VOLUME_UP"));
        items.add(StreamMenuView.Item.value(getString(R.string.pocket_sm_mic), pocketMicLabel(), direction -> {
            pocketToggleMic();
            return pocketMicLabel();
        }).withIcon("MIC"));

        items.add(StreamMenuView.Item.header(getString(R.string.pocket_sm_header_quality)));
        final String bitrateTitle = getString(R.string.pocket_sm_bitrate);
        items.add(StreamMenuView.Item.submenu(bitrateTitle, () -> streamMenu.push(bitrateTitle, pocketBitrateItems()))
                .withValue(Math.round(pocketStreamBitrate / 1000f) + " Mbps").withIcon("SPEED"));
        final String fpsTitle = getString(R.string.pocket_sm_fps);
        items.add(StreamMenuView.Item.submenu(fpsTitle, () -> streamMenu.push(fpsTitle, pocketFpsItems()))
                .withValue(Math.round(prefConfig.fps) + " FPS").withIcon("PULSE"));
        final String fgTitle = getString(R.string.pocket_sm_framegen);
        items.add(StreamMenuView.Item.submenu(fgTitle, () -> streamMenu.push(fgTitle, pocketFrameGenItems()))
                .withValue(pocketFrameGenLabel()).withIcon("SPARKLE"));
        items.add(StreamMenuView.Item.value(getString(R.string.pocket_sm_adaptive),
                onOff(PocketPrefs.adaptiveStream(this)), direction -> {
                    boolean on = !PocketPrefs.adaptiveStream(this);
                    PocketPrefs.prefs(this).edit().putBoolean(PocketPrefs.KEY_ADAPTIVE, on).apply();
                    return onOff(on);
                }).withIcon("WIFI"));

        items.add(StreamMenuView.Item.header(getString(R.string.pocket_sm_header_pc)));
        final String powerTitle = getString(R.string.pocket_sm_power);
        items.add(StreamMenuView.Item.submenu(powerTitle, () -> {
            List<StreamMenuView.Item> page = new ArrayList<>();
            for (final PcPower p : PcPower.values()) {
                Runnable run = () -> pocketPower(p);
                page.add((p.endsStream ? StreamMenuView.Item.confirm(p.label(this), run)
                        : StreamMenuView.Item.action(p.label(this), run)).withIcon(p.icon));
            }
            streamMenu.push(powerTitle, page);
        }).withIcon("QUIT"));
        final String shortcutsTitle = getString(R.string.pocket_sm_shortcuts);
        items.add(StreamMenuView.Item.submenu(shortcutsTitle, () -> {
            List<StreamMenuView.Item> page = new ArrayList<>();
            PocketAction[] list = {PocketAction.GAME_BAR, PocketAction.ALT_TAB, PocketAction.ESC,
                    PocketAction.ALT_ENTER, PocketAction.WIN, PocketAction.DESKTOP, PocketAction.TASK_MANAGER,
                    PocketAction.SCREENSHOT, PocketAction.RECORD};
            for (PocketAction a : list) {
                page.add(actionItem(a, false));
            }
            page.add(actionItem(PocketAction.ALT_F4, true));
            streamMenu.push(shortcutsTitle, page);
        }).withIcon("WIN"));
        final String mediaTitle = getString(R.string.pocket_sm_media);
        items.add(StreamMenuView.Item.submenu(mediaTitle, () -> {
            List<StreamMenuView.Item> page = new ArrayList<>();
            PocketAction[] repeat = {PocketAction.VOLUME_UP, PocketAction.VOLUME_DOWN, PocketAction.MUTE};
            for (final PocketAction a : repeat) {
                page.add(StreamMenuView.Item.repeatable(a.shortLabel(this), () -> performPocketAction(a, -1, false))
                        .withIcon(a.name()));
            }
            page.add(actionItem(PocketAction.PLAY_PAUSE, false));
            streamMenu.push(mediaTitle, page);
        }).withIcon("PLAY_PAUSE"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_clip_send), () -> sendClipboard(true))
                .withIcon("CLIPBOARD"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_clip_get), () -> getClipboard(0))
                .withIcon("SWAP"));
        final String commandsTitle = getString(R.string.pocket_sm_commands);
        items.add(StreamMenuView.Item.submenu(commandsTitle, () -> {
            List<StreamMenuView.Item> page = new ArrayList<>();
            ArrayList<String> cmds = getServerCmds();
            if (cmds == null || cmds.isEmpty()) {
                page.add(StreamMenuView.Item.repeatable(getString(R.string.pocket_sm_no_commands), null));
            }
            else {
                for (int i = 0; i < cmds.size(); i++) {
                    final int id = i;
                    page.add(StreamMenuView.Item.action(cmds.get(i), () -> sendExecServerCmd(id)).withIcon("TERMINAL"));
                }
            }
            streamMenu.push(commandsTitle, page);
        }).withIcon("TERMINAL"));

        items.add(StreamMenuView.Item.header(getString(R.string.pocket_sm_header_tools)));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_button_check), () -> {
            pocketKeyMonitorUntil = android.os.SystemClock.uptimeMillis() + 15000;
            showPocketToast(getString(R.string.pocket_sm_button_check_toast), true, 2500);
        }).withIcon("GAMEPAD"));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_classic), () -> {
            if (gameMenuCallbacks != null) {
                gameMenuCallbacks.showMenu(null);
            }
        }).withIcon("LIST"));

        items.add(StreamMenuView.Item.header(getString(R.string.pocket_sm_header_session)));
        items.add(actionItem(PocketAction.ANDROID_HOME, false));
        items.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_disconnect), this::disconnect)
                .withValue(getString(R.string.pocket_sm_disconnect_value)).withIcon("DISCONNECT"));
        items.add(StreamMenuView.Item.confirm(getString(R.string.pocket_sm_quit), this::quitNow).withIcon("ALT_F4"));
        return items;
    }

    // ---- Artemis Pocket v2: quality, adaptive stream, handheld controls, PC power, mic ----

    private String pocketPcUuid() {
        return getIntent().getStringExtra(EXTRA_PC_UUID);
    }

    private int pocketChooseBitrate(boolean metered) {
        boolean usb = UsbLink.isUsbAddress(host);
        int configured = pocketProfileBitrate > 0 ? pocketProfileBitrate
                : (metered ? prefConfig.meteredBitrate : (usb ? PocketPrefs.usbBitrateKbps(this) : prefConfig.bitrate));
        int override = getIntent().getIntExtra(ResumeTicket.EXTRA_BITRATE, 0);
        if (override > 0) {
            return override;
        }
        if (pocketPyroWave && !metered) {
            // PyroWave needs hundreds of megabits; its own rate (the host's per-frame ceiling)
            return PocketPrefs.pyroWaveBitrateKbps(this);
        }
        if (metered || usb) {
            return configured;
        }
        return PocketAdaptive.startBitrate(this, configured);
    }

    /** Ends this stream and brings it straight back with new settings; the game keeps running. */
    private void pocketSwitchStream(int reason, int bitrateKbps, int fps, int adaptiveSteps) {
        if (pocketSwitching) {
            return;
        }
        pocketSwitching = true;
        ResumeTicket.arm(this, reason, bitrateKbps, fps, adaptiveSteps);
        if (connected) {
            ResumeTicket.markStopStarted();
        }
        finish();
    }

    private void pocketOnConnectionStatus(boolean poor) {
        if (pocketSwitching || !connected || !PocketPrefs.adaptiveStream(this)) {
            return;
        }
        long now = android.os.SystemClock.elapsedRealtime();
        if (pocketSessionStartMs == 0 || now - pocketSessionStartMs < 8000) {
            return; // the first seconds of a stream are always a bit rough
        }
        if (poor) {
            if (pocketPoorSince == 0) {
                pocketPoorSince = now;
            }
            pocketPoorEvents.addLast(now);
            while (!pocketPoorEvents.isEmpty() && now - pocketPoorEvents.peekFirst() > 20000) {
                pocketPoorEvents.pollFirst();
            }
            if (pocketPoorEvents.size() >= 4) {
                pocketMaybeStepDown(true);
                return;
            }
            timerHandler.removeCallbacks(pocketPoorCheck);
            timerHandler.postDelayed(pocketPoorCheck, 6000);
        }
        else {
            pocketPoorSince = 0;
            timerHandler.removeCallbacks(pocketPoorCheck);
        }
    }

    private void pocketMaybeStepDown(boolean flapping) {
        if (pocketSwitching || !connected) {
            return;
        }
        if (!flapping && (pocketPoorSince == 0
                || android.os.SystemClock.elapsedRealtime() - pocketPoorSince < 6000)) {
            return;
        }
        int current = pocketStreamBitrate > 0 ? pocketStreamBitrate : prefConfig.bitrate;
        int next = PocketAdaptive.stepDown(current);
        if (next >= current) {
            return;
        }
        if (!UsbLink.isUsbAddress(host)) {
            PocketPrefs.setAdaptiveCap(this, next);
        }
        int steps = getIntent().getIntExtra(ResumeTicket.EXTRA_ADAPTIVE_STEPS, 0) + 1;
        pocketSwitchStream(ResumeTicket.REASON_ADAPTIVE, next, 0, steps);
    }

    private List<StreamMenuView.Item> pocketBitrateItems() {
        List<StreamMenuView.Item> page = new ArrayList<>();
        page.add(StreamMenuView.Item.action(getString(R.string.pocket_sm_bitrate_auto), () -> {
            PocketPrefs.setAdaptiveCap(this, 0);
            pocketSwitchStream(ResumeTicket.REASON_QUALITY, -1, 0, 0);
        }));
        int[] values = {120, 100, 80, 60, 50, 40, 30, 20, 15, 10};
        for (final int mbps : values) {
            StreamMenuView.Item item = StreamMenuView.Item.action(mbps + " Mbps",
                    () -> pocketSwitchStream(ResumeTicket.REASON_QUALITY, mbps * 1000, 0, 0));
            if (Math.round(pocketStreamBitrate / 1000f) == mbps) {
                item.withValue("\u25cf");
            }
            page.add(item);
        }
        return page;
    }

    private List<StreamMenuView.Item> pocketFpsItems() {
        List<StreamMenuView.Item> page = new ArrayList<>();
        int[] values = {120, 90, 60, 45, 30};
        for (final int fps : values) {
            StreamMenuView.Item item = StreamMenuView.Item.action(fps + " FPS",
                    () -> pocketSwitchStream(ResumeTicket.REASON_QUALITY, 0, fps, -1));
            if (Math.round(prefConfig.fps) == fps) {
                item.withValue("\u25cf");
            }
            page.add(item);
        }
        return page;
    }

    private float pocketMaxRefreshRate() {
        Display display = getWindowManager().getDefaultDisplay();
        float max = display.getRefreshRate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            for (Display.Mode mode : display.getSupportedModes()) {
                max = Math.max(max, mode.getRefreshRate());
            }
        }
        return max;
    }

    /** Lossless Scaling couldn't start (no Vulkan feature, the driver...): playing without it. */
    public void pocketLsfgUnavailable(String why) {
        pocketLsfgBuiltIn = false;
        showPocketToast(getString(R.string.pocket_lsfgb_failed, why != null ? why : "?"), true, 6000);
    }

    private String pocketFrameGenLabel() {
        if (pocketLsfg) {
            if (pocketLsfgBuiltIn && com.limelight.pocket.video.LsfgPipeline.active) {
                return pocketLsfgPaused ? getString(R.string.pocket_lsfgb_paused)
                        : getString(R.string.pocket_lsfgb_active, com.limelight.pocket.video.LsfgPipeline.multiplierNow);
            }
            return getString(R.string.pocket_framegen_lsfg_short);
        }
        if (!pocketFrameGen) {
            return getString(R.string.pocket_off);
        }
        if (pocketFrameGen && com.limelight.pocket.video.FrameGenRenderer.generating) {
            return getString(R.string.pocket_framegen_active, Math.round(com.limelight.pocket.video.FrameGenRenderer.outputFps));
        }
        return getString(R.string.pocket_on);
    }

    /** A friendly "what to check" line under connection errors. */
    private String pocketTroubleshootHint() {
        return "\n\n" + getString(UsbLink.isUsbAddress(host) ? R.string.pocket_error_hint_usb : R.string.pocket_error_hint_wifi);
    }

    // ---- The modern performance HUD ----------------------------------------------------------

    private com.limelight.pocket.ui.StreamHud pocketHud;
    private long pocketHudBytes;
    private long pocketHudBytesAt;
    private final Runnable pocketHudTick = new Runnable() {
        @Override
        public void run() {
            if (pocketHud == null || isFinishing()) {
                return;
            }
            pocketUpdateHud();
            pocketStatsHandler.postDelayed(this, 1000);
        }
    };

    private void pocketSustained(boolean on) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return;
        }
        if (on && !com.limelight.pocket.PocketPrefs.sustainedPerformance(this)) {
            return;
        }
        runOnUiThread(() -> {
            try {
                android.os.PowerManager pm = (android.os.PowerManager) getSystemService(POWER_SERVICE);
                if (pm != null && pm.isSustainedPerformanceModeSupported()) {
                    getWindow().setSustainedPerformanceMode(on);
                }
            } catch (RuntimeException ignored) {
            }
        });
    }

    private void pocketShowHud() {
        if (performanceOverlayLite != null) {
            performanceOverlayLite.setVisibility(View.GONE);
        }
        if (performanceOverlayBig != null) {
            performanceOverlayBig.setVisibility(View.GONE);
        }
        if (pocketHud == null && performanceOverlayView instanceof android.widget.LinearLayout) {
            pocketHud = new com.limelight.pocket.ui.StreamHud(this);
            pocketHud.setDetailed(!prefConfig.enablePerfOverlayLite);
            android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            float d = getResources().getDisplayMetrics().density;
            lp.setMargins(Math.round(14 * d), Math.round(12 * d), Math.round(14 * d), Math.round(12 * d));
            lp.gravity = prefConfig.enablePerfOverlayBottom ? Gravity.CENTER_HORIZONTAL : Gravity.START;
            ((android.widget.LinearLayout) performanceOverlayView).addView(pocketHud, lp);
            if (prefConfig.enablePerfOverlayLiteDialog) {
                pocketHud.setOnClickListener(v -> showGameMenu(null));
            }
        }
        pocketStatsHandler.removeCallbacks(pocketHudTick);
        pocketStatsHandler.post(pocketHudTick);
    }

    private void pocketUpdateHud() {
        float target = prefConfig.fps > 0 ? prefConfig.fps : 60;
        float fps = 0;
        float decode = 0;
        float loss = 0;
        if (decoderRenderer != null && android.os.SystemClock.uptimeMillis() - decoderRenderer.pocketStatsAt < 3000) {
            fps = decoderRenderer.pocketFps;
            decode = decoderRenderer.pocketDecodeMs;
            loss = decoderRenderer.pocketLossPct;
        }
        float ping = 0;
        try {
            long rtt = MoonBridge.getEstimatedRttInfo();
            if (rtt != -1) {
                ping = (int) (rtt >> 32);
            }
        } catch (RuntimeException | UnsatisfiedLinkError ignored) {
        }
        java.util.List<com.limelight.pocket.ui.StreamHud.Metric> top = new java.util.ArrayList<>();
        top.add(new com.limelight.pocket.ui.StreamHud.Metric("FPS", fps > 0 ? String.valueOf(Math.round(fps)) : "–", "",
                com.limelight.pocket.ui.StreamHud.fpsState(fps, target)));
        top.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_ping), ping > 0 ? String.valueOf(Math.round(ping)) : "–",
                "ms", com.limelight.pocket.ui.StreamHud.pingState(ping)));
        top.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_decode),
                decode > 0 ? String.format(java.util.Locale.US, "%.1f", decode) : "–", "ms",
                com.limelight.pocket.ui.StreamHud.decodeState(decode, target)));
        top.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_loss),
                String.format(java.util.Locale.US, "%.1f", loss), "%", com.limelight.pocket.ui.StreamHud.lossState(loss)));
        java.util.List<com.limelight.pocket.ui.StreamHud.Metric> bottom = new java.util.ArrayList<>();
        if (!prefConfig.enablePerfOverlayLite) {
            String res = prefConfig.height >= 2160 ? "4K" : prefConfig.height + "p";
            bottom.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_stream), res,
                    Math.round(target) + " Hz", com.limelight.pocket.ui.StreamHud.NONE));
            bottom.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_bitrate),
                    String.valueOf(Math.round(prefConfig.bitrate / 1000f)), "Mbps", com.limelight.pocket.ui.StreamHud.NONE));
            long bytes = android.net.TrafficStats.getUidRxBytes(android.os.Process.myUid());
            long now = android.os.SystemClock.uptimeMillis();
            if (bytes != android.net.TrafficStats.UNSUPPORTED && pocketHudBytesAt > 0 && now > pocketHudBytesAt) {
                float mbps = (bytes - pocketHudBytes) * 8f / 1000f / (now - pocketHudBytesAt);
                bottom.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_network),
                        String.format(java.util.Locale.US, "%.1f", mbps), "Mbps", com.limelight.pocket.ui.StreamHud.NONE));
            }
            pocketHudBytes = bytes;
            pocketHudBytesAt = now;
            android.content.Intent battery = registerReceiver(null, new android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED));
            if (battery != null) {
                int level = battery.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
                int temp = battery.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0);
                int status = battery.getIntExtra(android.os.BatteryManager.EXTRA_STATUS, -1);
                boolean charging = status == android.os.BatteryManager.BATTERY_STATUS_CHARGING;
                if (level >= 0) {
                    int pct = Math.round(level * 100f / Math.max(1, scale));
                    bottom.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_battery),
                            (charging ? "⚡" : "") + pct, "%", pct <= 15 && !charging
                            ? com.limelight.pocket.ui.StreamHud.BAD : com.limelight.pocket.ui.StreamHud.NONE));
                }
                if (temp > 0) {
                    float c = temp / 10f;
                    bottom.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_temp),
                            String.valueOf(Math.round(c)), "°C", c < 40 ? com.limelight.pocket.ui.StreamHud.GOOD
                            : (c < 46 ? com.limelight.pocket.ui.StreamHud.WARN : com.limelight.pocket.ui.StreamHud.BAD)));
                }
            }
            bottom.add(new com.limelight.pocket.ui.StreamHud.Metric(getString(R.string.pocket_hud_time),
                    android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date()), "",
                    com.limelight.pocket.ui.StreamHud.NONE));
        }
        pocketHud.update(top, bottom, fps, target);
    }

    // Live graphs in the stream menu: one sample a second while streaming
    private com.limelight.pocket.ui.PerfGraphView pocketGraph;
    private final android.os.Handler pocketStatsHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable pocketStatsSampler = new Runnable() {
        @Override
        public void run() {
            if (!connected || isFinishing()) {
                return;
            }
            float fps = 0;
            float decode = 0;
            if (decoderRenderer != null) {
                boolean fresh = android.os.SystemClock.uptimeMillis() - decoderRenderer.pocketStatsAt < 3000;
                fps = fresh ? decoderRenderer.pocketFps : 0;
                decode = fresh && decoderRenderer.pocketDecodeMs > 0 ? decoderRenderer.pocketDecodeMs
                        : Math.max(0, decoderRenderer.getAverageDecoderLatency());
            }
            float ping = 0;
            try {
                long rtt = MoonBridge.getEstimatedRttInfo();
                if (rtt != -1) {
                    ping = (int) (rtt >> 32);
                }
            } catch (RuntimeException | UnsatisfiedLinkError ignored) {
            }
            if (pocketGraph == null) {
                pocketGraph = new com.limelight.pocket.ui.PerfGraphView(Game.this, "FPS",
                        getString(R.string.pocket_graph_ping), getString(R.string.pocket_graph_decode));
            }
            pocketGraph.push(fps, ping, decode);
            pocketStatsHandler.postDelayed(this, 1000);
        }
    };

    // ---- Started at the Windows sign-in screen ---------------------------------------------

    private boolean pocketSignInMode;
    private boolean pocketSignInWatching;

    /**
     * The stream shows the PC's main screen while Windows is at its sign-in screen. Watch for the
     * sign-in (the Artemis Pocket PC helper starts with it), give Windows a few seconds to settle,
     * then restart on a fresh virtual display: quit the session on the PC (it was only the sign-in
     * screen) and start again with the virtual display.
     */
    private void pocketWatchSignIn() {
        if (!pocketSignInMode || pocketSignInWatching) {
            return;
        }
        pocketSignInWatching = true;
        showPocketToast(getString(R.string.pocket_signin_mirror_toast), true, 5000);
        final String uuid = pocketPcUuid();
        final String companionHost = host;
        new Thread(() -> {
            while (!isFinishing() && connected && !pocketSwitching) {
                if (PcCompanion.run(getApplicationContext(), companionHost, uuid, "PING") != null) {
                    try {
                        Thread.sleep(6000); // let the desktop finish appearing
                    } catch (InterruptedException e) {
                        return;
                    }
                    runOnUiThread(this::pocketSwitchToVirtualDisplay);
                    return;
                }
                try {
                    Thread.sleep(3000);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "PocketSignInWatch").start();
    }

    private void pocketSwitchToVirtualDisplay() {
        if (pocketSwitching || isFinishing() || !connected) {
            return;
        }
        Intent next = new Intent(getIntent());
        next.removeExtra(EXTRA_POCKET_SIGNIN);
        next.putExtra(EXTRA_VDISPLAY, true);
        ResumeTicket.remember(this, next);
        showPocketToast(getString(R.string.pocket_signin_switch_toast), true, 2500);
        // A fresh start (not a resume), so the PC makes the virtual display now that someone is signed in
        quitOnStop = true;
        pocketSwitchStream(ResumeTicket.REASON_SIGNIN, 0, 0, -1);
    }

    private void pocketOnStreamStarted() {
        pocketWatchSignIn();
        // A game from the PC library that Apollo has no entry for: the Desktop stream is up, so
        // now the PC starts the game (it opens on the screen being streamed)
        final String[] pcLaunch = com.limelight.pocket.pclib.PcLaunchTicket.take(pocketPcUuid(),
                getIntent().getIntExtra(EXTRA_APP_ID, 0));
        if (pcLaunch != null) {
            showPocketToast(getString(R.string.pocket_pclib_starting_on_pc, pcLaunch[1]), true, 3500);
            PcCompanion.runAsync(this, host, pocketPcUuid(), pcLaunch[0], reply -> {
                if (reply == null || !reply.startsWith("OK")) {
                    showPocketToast(getString(R.string.pocket_pclib_launch_failed, pcLaunch[1]), true, 5000);
                }
            });
        }
        pocketStatsHandler.removeCallbacks(pocketStatsSampler);
        pocketStatsHandler.postDelayed(pocketStatsSampler, 1000);
        pocketApplyBrightness(PocketPrefs.streamBrightness(this));
        if (!UsbLink.isUsbAddress(host) && !pocketWarned24) {
            try {
                android.net.wifi.WifiManager wm = (android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
                @SuppressWarnings("deprecation")
                android.net.wifi.WifiInfo info = wm != null ? wm.getConnectionInfo() : null;
                if (info != null && info.getNetworkId() != -1 && info.getFrequency() > 0 && info.getFrequency() < 4900) {
                    pocketWarned24 = true;
                    timerHandler.postDelayed(() -> showPocketToast(getString(R.string.pocket_tip_24ghz), true, 4000), 3000);
                }
            } catch (RuntimeException ignored) {
            }
        }
        if (!PocketPrefs.tipSeen(this, PocketPrefs.TIP_STREAM) && !PocketPrefs.onboardingPending(this)) {
            // First stream ever: how the Back button works while playing
            PocketPrefs.markTipSeen(this, PocketPrefs.TIP_STREAM);
            final String tip = getString(R.string.pocket_tip_stream_gestures,
                    pocketGestureLabel(ButtonActions.GESTURE_TAP),
                    pocketGestureLabel(ButtonActions.GESTURE_DOUBLE),
                    pocketGestureLabel(ButtonActions.GESTURE_HOLD));
            timerHandler.postDelayed(() -> showPocketToast(tip, true, 6500), pocketWarned24 ? 8000 : 1800);
        }
        if (pocketFrameGen) {
            showPocketToast(getString(R.string.pocket_framegen_toast, Math.round(prefConfig.fps),
                    Math.round(pocketMaxRefreshRate())), true, 2500);
        }
        else if (pocketLsfgBuiltIn) {
            showPocketToast(getString(R.string.pocket_lsfgb_toast, com.limelight.pocket.video.LsfgSetup.multiplier(this),
                    Math.round(prefConfig.fps), Math.round(pocketMaxRefreshRate())), true, 3000);
        }
        else if (pocketLsfg) {
            // Picked, but nothing to run it with yet: said once, and the stream plays as it is
            showPocketToast(getString(Build.VERSION.SDK_INT >= 29 ? R.string.pocket_lsfgb_load_first
                    : R.string.pocket_lsfgb_unsupported), true, 5000);
        }
        String uuid = pocketPcUuid();
        if (UsbLink.isUsbAddress(host)) {
            // Through the cable the PC helper hands over its key, so Wi-Fi works later too
            PcCompanion.syncTokenOverUsb(this, uuid);
        }
        if (PocketPrefs.micPassthrough(this) && PocketMic.hasPermission(this)) {
            pocketMic.start(this, host, uuid, this::pocketOnMicState);
        }
    }

    private String pocketGestureLabel(int gesture) {
        PocketAction action = ButtonActions.get(this, ButtonActions.BUTTON_BACK, gesture);
        return action == PocketAction.NONE ? "—" : action.shortLabel(this);
    }

    private void pocketRecordPlaytime() {
        if (pocketSessionStartMs > 0) {
            long secs = (android.os.SystemClock.elapsedRealtime() - pocketSessionStartMs) / 1000;
            PocketPrefs.addPlaytime(this, pocketPcUuid(), appId, secs);
            pocketSessionStartMs = 0;
        }
    }

    // Brightness: 0 = system, else 10..100 %
    private String pocketBrightnessLabel(int pct) {
        return pct <= 0 ? getString(R.string.pocket_sm_brightness_auto) : pct + "%";
    }

    private void pocketApplyBrightness(int pct) {
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = pct <= 0 ? WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE : pct / 100f;
        getWindow().setAttributes(lp);
    }

    private String pocketStepBrightness(int direction) {
        int pct = PocketPrefs.streamBrightness(this);
        pct = pct <= 0 ? (direction > 0 ? 10 : 0) : pct + direction * 10;
        if (pct > 100) {
            pct = 100;
        }
        if (pct < 10) {
            pct = 0;
        }
        PocketPrefs.prefs(this).edit().putInt(PocketPrefs.KEY_STREAM_BRIGHTNESS, pct).apply();
        pocketApplyBrightness(pct);
        return pocketBrightnessLabel(pct);
    }

    private String pocketVolumeLabel() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) {
            return "";
        }
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        return max > 0 ? Math.round(cur * 100f / max) + "%" : "";
    }

    private String pocketStepVolume(int direction) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    direction > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
        }
        return pocketVolumeLabel();
    }

    private void pocketHandheldScreenshot() {
        // Wait for the menu to slide away so it isn't in the picture
        timerHandler.postDelayed(() -> StreamScreenshot.capture(this, streamContainer != null ? streamContainer.getSurfaceView() : null, appName, saved ->
                showPocketToast(getString(saved ? R.string.pocket_screenshot_saved : R.string.pocket_screenshot_failed),
                        true, 1600)), 350);
    }

    // Microphone passthrough
    private String pocketMicLabel() {
        if (!pocketMic.isRunning()) {
            return getString(R.string.pocket_off);
        }
        return getString(pocketMic.isMuted() ? R.string.pocket_sm_mic_muted : R.string.pocket_on);
    }

    private void pocketToggleMic() {
        if (pocketMic.isRunning()) {
            pocketMic.stop();
            PocketPrefs.prefs(this).edit().putBoolean(PocketPrefs.KEY_MIC, false).apply();
            return;
        }
        PocketPrefs.prefs(this).edit().putBoolean(PocketPrefs.KEY_MIC, true).apply();
        if (!PocketMic.hasPermission(this)) {
            androidx.core.app.ActivityCompat.requestPermissions(this,
                    new String[]{android.Manifest.permission.RECORD_AUDIO}, POCKET_MIC_PERMISSION_REQUEST);
            return;
        }
        showPocketToast(getString(R.string.pocket_mic_connecting), true, 1200);
        pocketMic.start(this, host, pocketPcUuid(), this::pocketOnMicState);
    }

    private void pocketOnMicState(int state, String detail) {
        switch (state) {
            case PocketMic.STATE_STARTED:
                boolean cable = detail != null && detail.toLowerCase(java.util.Locale.ROOT).contains("cable");
                showPocketToast(getString(cable ? R.string.pocket_mic_on : R.string.pocket_mic_on_no_cable), true,
                        cable ? 1500 : 4500);
                break;
            case PocketMic.STATE_NO_HELPER:
                showPocketToast(getString(R.string.pocket_companion_missing), true, 4500);
                break;
            case PocketMic.STATE_NOT_PAIRED:
                showPocketToast(getString(R.string.pocket_companion_not_paired), true, 5000);
                break;
            case PocketMic.STATE_FAILED:
                showPocketToast(getString(R.string.pocket_mic_failed), true, 2500);
                break;
            default:
                break;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == POCKET_MIC_PERMISSION_REQUEST) {
            if (PocketMic.hasPermission(this) && connected) {
                pocketMic.start(this, host, pocketPcUuid(), this::pocketOnMicState);
            }
            else {
                PocketPrefs.prefs(this).edit().putBoolean(PocketPrefs.KEY_MIC, false).apply();
            }
        }
    }

    // PC power: through Artemis Pocket PC when it runs, else typed into the PC's Run box
    private void pocketPower(final PcPower action) {
        showPocketToast(action.label(this) + "\u2026", true, 1400);
        PcCompanion.runAsync(this, host, pocketPcUuid(), "POWER " + action.command, reply -> {
            if (reply != null && reply.startsWith("OK")) {
                pocketAfterPower(action);
            }
            else if (action.runBox != null && connected) {
                pocketTypeRunCommand(action.runBox);
                pocketAfterPower(action);
            }
            else {
                showPocketToast(getString(R.string.pocket_companion_missing), true, 4500);
            }
        });
    }

    private void pocketAfterPower(PcPower action) {
        if (action.endsStream) {
            // Leave cleanly before the PC goes away (no "connection lost" error)
            timerHandler.postDelayed(() -> {
                if (connected) {
                    disconnect();
                }
            }, 2500);
        }
    }

    private void pocketTypeRunCommand(final String command) {
        sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_R});
        timerHandler.postDelayed(() -> {
            if (conn != null && connected) {
                conn.sendUtf8Text(command);
            }
        }, 800);
        timerHandler.postDelayed(() -> {
            if (conn != null && connected) {
                sendKeys(new short[]{KeyboardTranslator.VK_RETURN});
            }
        }, 1300);
    }

    /** One line of live numbers for the menu header. */
    private String pocketLiveStats() {
        StringBuilder sb = new StringBuilder();
        try {
            long rtt = MoonBridge.getEstimatedRttInfo();
            if (rtt != -1) {
                sb.append(getString(R.string.pocket_sm_ping, (int) (rtt >> 32)));
            }
        } catch (RuntimeException | UnsatisfiedLinkError ignored) {
        }
        if (decoderRenderer != null) {
            int dec = decoderRenderer.getAverageDecoderLatency();
            if (dec > 0) {
                if (sb.length() > 0) {
                    sb.append("  \u00b7  ");
                }
                sb.append(getString(R.string.pocket_sm_decode, dec));
            }
        }
        if (pocketStreamBitrate > 0) {
            if (sb.length() > 0) {
                sb.append("  \u00b7  ");
            }
            sb.append(Math.round(pocketStreamBitrate / 1000f)).append(" Mbps");
        }
        return sb.toString();
    }

    /**
     * While the in-stream menu is open it gets every key. Keys it used never reach the PC,
     * including their release after the menu closes.
     */
    private boolean handleStreamMenuKey(KeyEvent event, boolean down, int button) {
        int keyCode = event.getKeyCode();
        if (streamMenu == null || !streamMenu.isShowing()) {
            return !down && streamMenuConsumedKeys.remove(keyCode);
        }
        if (!down) {
            streamMenuConsumedKeys.remove(keyCode);
            if (button >= 0 && pocketGestures[button].isDown()) {
                // The release of the press that opened the menu
                pocketGestures[button].onUp();
            }
            return true;
        }
        streamMenuConsumedKeys.add(keyCode);
        if (button == ButtonActions.BUTTON_MENU || button == ButtonActions.BUTTON_HOME) {
            if (event.getRepeatCount() == 0) {
                PocketSounds.play(this, PocketSounds.BACK);
                streamMenu.hide();
            }
            return true;
        }
        return streamMenu.handleKey(event);
    }

    private final Runnable pocketBatteryWatch = new Runnable() {
        @Override
        public void run() {
            if (!connected || isFinishing()) {
                return;
            }
            checkPocketBattery();
            timerHandler.postDelayed(this, 30000);
        }
    };

    /** A heads-up at 15% and 5% while streaming on battery. */
    private void checkPocketBattery() {
        if (!PocketPrefs.batteryAlerts(this)) {
            return;
        }
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) {
            return;
        }
        int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level < 0 || scale <= 0) {
            return;
        }
        if (b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0) {
            pocketLastBatteryAlert = 101;
            return;
        }
        int pct = Math.round(level * 100f / scale);
        int step = pct <= 5 ? 5 : (pct <= 15 ? 15 : 101);
        if (step < pocketLastBatteryAlert) {
            pocketLastBatteryAlert = step;
            if (step <= 15) {
                showPocketToast(getString(step == 5 ? R.string.pocket_battery_critical_alert
                        : R.string.pocket_battery_low_alert, pct), true, 4000);
            }
        }
    }

    private void goToAndroidHome() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(home);
        } catch (RuntimeException ignored) {
        }
    }

    private static final short VK_SNAPSHOT = 0x2C;
    private static final short VK_MEDIA_PLAY_PAUSE = 0xB3;
    private static final short VK_VOLUME_MUTE = 0xAD;
    private static final short VK_VOLUME_DOWN = 0xAE;
    private static final short VK_VOLUME_UP = 0xAF;

    /** Runs one action. button is the physical button (for DEFAULT), or -1 from the radial menu. */
    public void performPocketAction(PocketAction action, int button, boolean feedback) {
        if (action == null || action == PocketAction.NONE) {
            return;
        }
        if (feedback && action != PocketAction.RADIAL && action != PocketAction.QUICK_MENU
                && action != PocketAction.DEFAULT) {
            showPocketActionToast(action.shortLabel(this));
        }
        switch (action) {
            case DEFAULT:
                if (button == ButtonActions.BUTTON_BACK) {
                    if (controllerHandler != null) {
                        controllerHandler.pulseFlag(ControllerHandler.POCKET_VIEW);
                    }
                }
                else if (button == ButtonActions.BUTTON_HOME) {
                    goToAndroidHome();
                }
                else if (button == ButtonActions.BUTTON_MENU) {
                    toggleQuickMenu();
                }
                break;
            case GUIDE:
                pressGuideButton();
                break;
            case GAME_BAR:
                sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_G});
                break;
            case RADIAL:
                if (radialMenu != null && radialMenu.isShowing()) {
                    closeRadial();
                }
                else {
                    openRadial(-1);
                }
                break;
            case QUICK_MENU:
                toggleQuickMenu();
                break;
            case VIEW:
                if (controllerHandler != null) {
                    controllerHandler.pulseFlag(ControllerHandler.POCKET_VIEW);
                }
                break;
            case START:
                if (controllerHandler != null) {
                    controllerHandler.pulseFlag(ControllerHandler.POCKET_START);
                }
                break;
            case ESC:
                sendKeys(new short[]{KeyboardTranslator.VK_ESCAPE});
                break;
            case ALT_TAB:
                sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_TAB});
                break;
            case WIN:
                sendKeys(new short[]{KeyboardTranslator.VK_LWIN});
                break;
            case ALT_F4:
                sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_F4});
                break;
            case ALT_ENTER:
                sendKeys(new short[]{KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_RETURN});
                break;
            case TASK_MANAGER:
                sendKeys(new short[]{KeyboardTranslator.VK_LCONTROL, KeyboardTranslator.VK_LSHIFT, KeyboardTranslator.VK_ESCAPE});
                break;
            case DESKTOP:
                sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_D});
                break;
            case SCREENSHOT:
                sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, VK_SNAPSHOT});
                break;
            case RECORD:
                sendKeys(new short[]{KeyboardTranslator.VK_LWIN, KeyboardTranslator.VK_LMENU, KeyboardTranslator.VK_G});
                break;
            case PLAY_PAUSE:
                sendKeys(new short[]{VK_MEDIA_PLAY_PAUSE});
                break;
            case VOLUME_UP:
                sendKeys(new short[]{VK_VOLUME_UP});
                break;
            case VOLUME_DOWN:
                sendKeys(new short[]{VK_VOLUME_DOWN});
                break;
            case MUTE:
                sendKeys(new short[]{VK_VOLUME_MUTE});
                break;
            case STATS:
                toggleHUD();
                break;
            case KEYBOARD:
                toggleKeyboard();
                break;
            case TOUCH_KEYBOARD:
                // Artemis' full PC keyboard, drawn over the game and tapped on the touchscreen
                toggleFullKeyboard();
                break;
            case MOUSE:
                if (controllerHandler != null) {
                    controllerHandler.togglePrimaryMouseEmulation();
                }
                break;
            case ANDROID_HOME:
                goToAndroidHome();
                break;
            case DISCONNECT:
                disconnect();
                break;
            case QUIT:
                quit();
                break;
            default:
                if (action.macroSlot() >= 0) {
                    playPocketMacro(action.macroSlot());
                }
                else if (com.limelight.pocket.PadMapping.isPad(action) && controllerHandler != null) {
                    // A tap of that controller button (or pair) on the PC
                    for (int bit : com.limelight.pocket.PadMapping.changed(0, com.limelight.pocket.PadMapping.flags(action))) {
                        controllerHandler.pulseFlag(bit);
                    }
                }
                break;
        }
    }

    private void openRadial(int heldBy) {
        if (radialMenu == null) {
            return;
        }
        if (gameMenuCallbacks != null && gameMenuCallbacks.isMenuOpen()) {
            gameMenuCallbacks.hideMenu();
        }
        if (streamMenu != null && streamMenu.isShowing()) {
            streamMenu.hide();
        }
        PocketAction[] slots = new PocketAction[ButtonActions.RADIAL_SLOTS];
        for (int i = 0; i < slots.length; i++) {
            slots[i] = ButtonActions.getRadial(this, i);
        }
        String time = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date());
        String battery = "";
        Intent b = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b != null) {
            int level = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = b.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                battery = Math.round(level * 100f / scale) + "%";
            }
        }
        radialHeldBy = heldBy;
        radialConsumedKeys.clear();
        if (controllerHandler != null) {
            // Don't leave a stick or button held on the PC while the menu is open
            controllerHandler.releaseAllInputs();
        }
        radialMenu.show(slots, time, battery);
        // Frosted glass made from the game picture itself
        pocketStartFrost(streamContainer != null ? streamContainer.getSurfaceView() : null,
                radialMenu::isShowing, bitmap -> radialMenu.setBackdrop(bitmap));
    }

    private void closeRadial() {
        closeRadial(false);
    }

    private com.limelight.pocket.ui.FrostedGlass.Live pocketFrost;

    /**
     * Right after a stream ends, Apollo can still be releasing that stream's display and turns
     * the next start away (RTSP error 500/503). That clears in a few seconds, so go back to the
     * console screen, which tries again by itself (up to three times) instead of an error.
     */
    private boolean pocketDesktopTried;

    /**
     * Apollo couldn't start this game (error -1: its command failed on the PC). When Pocket Nexus
     * PC knows the game (Steam, Epic, GOG, non-Steam, PC apps), it's started through Apollo's
     * Desktop instead: the stream opens on Desktop and the PC starts the game. Otherwise the
     * error comes with what Apollo wrote in its log about it.
     */
    private boolean pocketTryDesktopFallback(final String stage, final int errorCode) {
        if (errorCode != -1 || pocketSwitching || pocketDesktopTried) {
            return false;
        }
        final String uuid = pocketPcUuid();
        final int appId = getIntent().getIntExtra(EXTRA_APP_ID, 0);
        final String appName = getIntent().getStringExtra(EXTRA_APP_NAME);
        final com.limelight.nvstream.http.NvApp desktop = uuid != null
                ? com.limelight.pocket.pclib.PcLibrary.desktopApp(this, uuid) : null;
        if (uuid == null || appName == null || host == null) {
            return false;
        }
        pocketDesktopTried = true;
        showPocketToast(getString(R.string.pocket_fallback_trying), true, 4000);
        final android.content.Context app = getApplicationContext();
        new Thread(() -> {
            com.limelight.pocket.pclib.PcGame match = null;
            java.util.List<String> log = new java.util.ArrayList<>();
            if (desktop != null && desktop.getAppId() != appId) {
                com.limelight.pocket.pclib.PcLibrary.Result r =
                        com.limelight.pocket.pclib.PcLibrary.loadBlocking(app, host, uuid);
                if (r.status == com.limelight.pocket.pclib.PcLibrary.OK) {
                    match = com.limelight.pocket.pclib.PcLibrary.byName(r.games, appName);
                }
            }
            if (match == null || !match.isInstalled()) {
                log = com.limelight.pocket.pclib.PcLibrary.apolloLog(app, host, uuid);
            }
            final com.limelight.pocket.pclib.PcGame found = match;
            final java.util.List<String> reasons = log;
            runOnUiThread(() -> {
                if (isFinishing()) {
                    return;
                }
                if (found != null && found.isInstalled() && desktop != null) {
                    // Through Desktop, with this game's own settings
                    com.limelight.pocket.pclib.PcLaunchTicket.arm(uuid, desktop.getAppId(), found.launchCommand(),
                            found.name, appId);
                    Intent again = new Intent(getIntent());
                    again.putExtra(EXTRA_APP_ID, desktop.getAppId());
                    again.putExtra(EXTRA_APP_NAME, desktop.getAppName());
                    again.putExtra(EXTRA_APP_UUID, desktop.getAppUUID());
                    again.putExtra(EXTRA_APP_HDR, desktop.isHdrSupported());
                    pocketSwitching = true;
                    startActivity(again);
                    finish();
                    overridePendingTransition(0, 0);
                    return;
                }
                StringBuilder text = new StringBuilder(getResources().getString(R.string.conn_error_msg))
                        .append(" ").append(stage).append(" (error ").append(errorCode).append(")\n\n")
                        .append(getString(R.string.pocket_error_launch_failed));
                if (found != null && !found.isInstalled()) {
                    text.append("\n\n").append(getString(R.string.pocket_fallback_not_installed, found.name));
                }
                else if (desktop == null) {
                    text.append("\n\n").append(getString(R.string.pocket_fallback_no_desktop));
                }
                if (!reasons.isEmpty()) {
                    text.append("\n\n").append(getString(R.string.pocket_fallback_apollo_said));
                    for (String line : reasons) {
                        text.append("\n\u2022 ").append(line.length() > 160 ? line.substring(0, 160) + "\u2026" : line);
                    }
                }
                Dialog.displayDialog(Game.this, getResources().getString(R.string.conn_error_title),
                        text.toString() + pocketTroubleshootHint(), true);
                finishSecondScreen();
            });
        }, "PocketDesktopFallback").start();
        return true;
    }

    private boolean pocketRetryStart(String stage, int errorCode) {
        if (!PocketPrefs.autoRecover(this) || pocketSwitching || stage == null) {
            return false;
        }
        boolean busy = stage.toUpperCase(java.util.Locale.ROOT).contains("RTSP") && (errorCode == 500 || errorCode == 503);
        if (!busy) {
            return false;
        }
        int attempt = getIntent().getIntExtra(ResumeTicket.EXTRA_RECOVER, 0);
        if (attempt >= 3) {
            return false;
        }
        pocketSwitching = true;
        ResumeTicket.arm(this, ResumeTicket.REASON_RECOVER, 0, 0, -1, attempt + 1);
        finish();
        return true;
    }

    /**
     * Auto-recovery: when a stream that was playing fine drops (Wi-Fi blip, PC hiccup), go back
     * to the console screen, which reconnects to the same game straight away. Gives up after
     * three tries in a row, then the normal error explains what happened.
     */
    private boolean pocketTryRecover(int portTestResult) {
        if (!PocketPrefs.autoRecover(this) || pocketSwitching || pocketSessionStartMs == 0) {
            return false;
        }
        if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0) {
            return false; // blocked ports won't fix themselves
        }
        long played = android.os.SystemClock.elapsedRealtime() - pocketSessionStartMs;
        if (played < 8000) {
            return false;
        }
        int attempt = getIntent().getIntExtra(ResumeTicket.EXTRA_RECOVER, 0);
        if (played > 90000) {
            attempt = 0; // it had been fine for a while: a fresh run of tries
        }
        if (attempt >= 3) {
            return false;
        }
        pocketSwitching = true;
        ResumeTicket.arm(this, ResumeTicket.REASON_RECOVER, 0, 0, -1, attempt + 1);
        PocketSounds.play(this, PocketSounds.ERROR);
        finish();
        return true;
    }

    /** One live frosted-glass feed at a time (radial menu or stream menu). */
    private void pocketStartFrost(android.view.SurfaceView source,
                                  com.limelight.pocket.ui.FrostedGlass.Condition showing,
                                  com.limelight.pocket.ui.FrostedGlass.Callback callback) {
        if (pocketFrost != null) {
            pocketFrost.stop();
        }
        pocketFrost = new com.limelight.pocket.ui.FrostedGlass.Live(source, showing, callback);
        pocketFrost.start();
    }

    /** confirmed: a slot was chosen (it flashes and the ring opens out), else it just closes. */
    private void closeRadial(boolean confirmed) {
        radialHeldBy = -1;
        if (radialMenu != null) {
            if (confirmed) {
                radialMenu.confirm();
            }
            else {
                radialMenu.hide();
            }
        }
    }

    /** While the radial menu is open, the controller drives it instead of the PC. */
    private boolean handleRadialKey(KeyEvent event, boolean down) {
        if (radialMenu == null || !radialMenu.isShowing()) {
            if (!down && radialConsumedKeys.remove(event.getKeyCode())) {
                return true; // the matching release of a key the menu used
            }
            return false;
        }
        int keyCode = event.getKeyCode();
        if (down) {
            radialConsumedKeys.add(keyCode);
            if (event.getRepeatCount() > 0) {
                return true;
            }
            switch (keyCode) {
                case KeyEvent.KEYCODE_BUTTON_A:
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER: {
                    PocketAction chosen = radialMenu.getSelectedAction();
                    closeRadial(chosen != null);
                    if (chosen != null) {
                        performPocketAction(chosen, -1, true);
                    }
                    break;
                }
                case KeyEvent.KEYCODE_BUTTON_B:
                case KeyEvent.KEYCODE_ESCAPE:
                case KeyEvent.KEYCODE_BACK:
                    closeRadial();
                    break;
                case KeyEvent.KEYCODE_DPAD_UP:
                    radialMenu.onDirection(0);
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    radialMenu.onDirection(2);
                    break;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    radialMenu.onDirection(4);
                    break;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    radialMenu.onDirection(6);
                    break;
                case KeyEvent.KEYCODE_BUTTON_L1:
                    radialMenu.rotate(-1);
                    break;
                case KeyEvent.KEYCODE_BUTTON_R1:
                    radialMenu.rotate(1);
                    break;
                default:
                    break;
            }
            return true;
        }
        radialConsumedKeys.remove(keyCode);
        return true;
    }

    private boolean handleRadialMotion(MotionEvent event) {
        if (radialMenu == null || !radialMenu.isShowing()) {
            return false;
        }
        if ((event.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) == 0) {
            return false;
        }
        float lx = event.getAxisValue(MotionEvent.AXIS_X);
        float ly = event.getAxisValue(MotionEvent.AXIS_Y);
        float rx = event.getAxisValue(MotionEvent.AXIS_Z);
        float ry = event.getAxisValue(MotionEvent.AXIS_RZ);
        float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
        float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
        if (Math.abs(hx) > 0.5f || Math.abs(hy) > 0.5f) {
            radialMenu.onStick(Math.signum(hx), Math.signum(hy));
        }
        else if (Math.hypot(rx, ry) > Math.hypot(lx, ly)) {
            radialMenu.onStick(rx, ry);
        }
        else {
            radialMenu.onStick(lx, ly);
        }
        return true;
    }

    /**
     * Artemis Pocket keys, handled before anything else so they never reach the PC:
     * the radial menu, then Back / Home / the menu button with their tap, double and hold actions.
     */
    private boolean handlePocketKey(KeyEvent event, boolean down) {
        // While the "Starting..." screen is up: B cancels, nothing else goes anywhere
        if (pocketLaunchOverlay != null && !connected) {
            int k = event.getKeyCode();
            if (down && event.getRepeatCount() == 0 && (k == KeyEvent.KEYCODE_BUTTON_B
                    || k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_ESCAPE)) {
                PocketSounds.play(this, PocketSounds.BACK);
                finish();
            }
            return true;
        }
        if (pocketGestures == null) {
            return false;
        }
        int keyCode = event.getKeyCode();
        int source = event.getSource();
        boolean fromMouse = source == InputDevice.SOURCE_MOUSE || source == InputDevice.SOURCE_MOUSE_RELATIVE;

        int button = -1;
        if (PocketPrefs.matchesHotkey(pocketMenuHotkey, event)) {
            button = ButtonActions.BUTTON_MENU;
        }
        else if (PocketPrefs.matchesHotkey(pocketM2Hotkey, event)) {
            button = ButtonActions.BUTTON_M2;
        }
        else if (!fromMouse && PocketPrefs.matchesBack(pocketBackKey, event)) {
            button = ButtonActions.BUTTON_BACK;
        }
        else if (PocketPrefs.matchesHome(pocketHomeKey, event)) {
            button = ButtonActions.BUTTON_HOME;
        }

        // The in-stream menu takes every key while it is open
        if (handleStreamMenuKey(event, down, button)) {
            return true;
        }

        // The button holding the radial menu open must still get its release
        if (button < 0 || radialHeldBy != button) {
            if (handleRadialKey(event, down)) {
                return true;
            }
        }

        if (button >= 0) {
            if (button == ButtonActions.BUTTON_BACK && keyCode == KeyEvent.KEYCODE_BACK
                    && ButtonActions.get(this, button, ButtonActions.GESTURE_TAP) == PocketAction.DEFAULT
                    && ButtonActions.get(this, button, ButtonActions.GESTURE_DOUBLE) == PocketAction.NONE
                    && ButtonActions.get(this, button, ButtonActions.GESTURE_HOLD) == PocketAction.NONE) {
                return false; // plain Back: normal handling (View/Select button)
            }
            if (down) {
                if (event.getRepeatCount() == 0) {
                    pocketGestures[button].onDown();
                }
            }
            else {
                pocketGestures[button].onUp();
            }
            return true;
        }

        // A Guide press injected by a remapper (e.g. Key Mapper) from a non-controller device
        if (keyCode == KeyEvent.KEYCODE_BUTTON_MODE && controllerHandler != null
                && !ControllerHandler.isGameControllerDevice(event.getDevice())) {
            if (down) {
                if (!pocketGuideDown) {
                    pocketGuideDown = true;
                    controllerHandler.setEmulatedGuideButton(true);
                }
            }
            else {
                pocketGuideDown = false;
                controllerHandler.setEmulatedGuideButton(false);
            }
            return true;
        }

        return false;
    }

    @Override
    public boolean onKeyMultiple(int keyCode, int repeatCount, KeyEvent event) {
        return handleKeyMultiple(event) || super.onKeyMultiple(keyCode, repeatCount, event);
    }

    public boolean handleKeyMultiple(KeyEvent event) {
        // We can receive keys from a software keyboard that don't correspond to any existing
        // KEYCODE value. Android will give those to us as an ACTION_MULTIPLE KeyEvent.
        //
        // Despite the fact that the Android docs say this is unused since API level 29, these
        // events are still sent as of Android 13 for the above case.
        //
        // For other cases of ACTION_MULTIPLE, we will not report those as handled so hopefully
        // they will be passed to us again as regular singular key events.
        if (event.getKeyCode() != KeyEvent.KEYCODE_UNKNOWN || event.getCharacters() == null) {
            return false;
        }

        conn.sendUtf8Text(event.getCharacters());
        return true;
    }

    public void sendKeys(short[] keys) {
        final byte[] modifier = {(byte) 0};

        for (short key : keys) {
            conn.sendKeyboardInput(key, KeyboardPacket.KEY_DOWN, modifier[0], (byte) 0);

            // Apply the modifier of the pressed key, e.g. CTRL first issues a CTRL event (without
            // modifier) and then sends the following keys with the CTRL modifier applied
            modifier[0] |= getModifier(key);
        }

        new Handler().postDelayed((() -> {
            for (int pos = keys.length - 1; pos >= 0; pos--) {
                short key = keys[pos];

                // Remove the keys modifier before releasing the key
                modifier[0] &= (byte) ~getModifier(key);

                conn.sendKeyboardInput(key, KeyboardPacket.KEY_UP, modifier[0], (byte) 0);
            }
        }), GameMenu.KEY_UP_DELAY);
    }

    public boolean handleFocusChange(boolean hasFocus) {
        if (connected && prefConfig.smartClipboardSync) {
            if (hasFocus) {
                return sendClipboard(false);
            } else {
                return getClipboard(0);
            }
        }

        return false;
    }

    // Method to get clipboard content
    private String getClipboardContent(boolean force) {
        // Check if there is any clipboard data
        if (clipboardManager.hasPrimaryClip()) {
            ClipDescription clipDescription = clipboardManager.getPrimaryClipDescription();
            if (!force && clipDescription != null) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                    PersistableBundle extras = clipDescription.getExtras();
                    if (extras != null && extras.getBoolean(CLIPBOARD_IDENTIFIER)) {
                        // We're getting the clipboard data we just set/read a while ago
                        return null;
                    }
                } else {
                    CharSequence clipLabel = clipDescription.getLabel();
                    if (clipLabel != null && clipLabel.equals(CLIPBOARD_IDENTIFIER)) {
                        // We're getting the clipboard data we set a while ago
                        return null;
                    }
                }
            }

            ClipData clipData = clipboardManager.getPrimaryClip();

            if (clipData != null && clipData.getItemCount() > 0) {
                // Get the first item from the clipboard data
                ClipData.Item item = clipData.getItemAt(0);

                // Mark the clip as visited
                if (clipDescription != null) {
                    ClipData clonedClip = cloneClipData(clipDescription, item);
                    clipboardManager.setPrimaryClip(clonedClip);
                }

                // Get the text data from the clipboard item
                CharSequence clipText = item.getText();
                if (clipText == null) {
                    return  null;
                }
                return clipText.toString();
            }
        }

        return null;
    }

    private static @NonNull ClipData cloneClipData(ClipDescription clipDescription, ClipData.Item item) {
        ClipDescription clonedDescription = new ClipDescription(clipDescription);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            PersistableBundle extras = clipDescription.getExtras();
            if (extras == null) {
                extras = new PersistableBundle();
            }
            extras.putBoolean(CLIPBOARD_IDENTIFIER, true);
            clonedDescription.setExtras(extras);
        }

        return new ClipData(clonedDescription, item);
    }

    public boolean sendClipboard(boolean force) {
        if (httpConn == null) {
            LimeLog.warning("httpConn not ready, cannot send clipboard!");
            return false;
        }

        String clipboardText = getClipboardContent(force);
        if (clipboardText != null) {
            new Thread() {
                public void run() {
                    try {
                        if (!httpConn.sendClipboard(clipboardText)) {
                            if (prefConfig.smartClipboardSyncToast) {
                                Game.this.runOnUiThread(() -> Toast.makeText(Game.this, getString(R.string.clipboard_sync_unsupported), Toast.LENGTH_SHORT).show());
                            }
                        } else {
                            if (prefConfig.smartClipboardSyncToast) {
                                Game.this.runOnUiThread(() -> Toast.makeText(Game.this, getString(R.string.send_clipboard_success), Toast.LENGTH_SHORT).show());
                            }
                        }
                    } catch (Exception e) {
                        e.printStackTrace();
                        if (prefConfig.smartClipboardSyncToast) {
                            Game.this.runOnUiThread(() -> Toast.makeText(Game.this, getString(R.string.send_clipboard_failed) + e.getMessage(), Toast.LENGTH_SHORT).show());
                        }
                    }
                }
            }.start();

            return true;
        }

        return false;
    }

    public boolean getClipboard(int delay) {
        if (httpConn == null) {
            LimeLog.warning("httpConn not ready, cannot get clipboard!");
            return false;
        }

        if (delay == 0 && gameMenuCallbacks != null && gameMenuCallbacks.isMenuOpen()) {
            return false;
        }

        new Thread() {
            public void run() {
                if (clipboardSyncRunning) {
                    return;
                }

                clipboardSyncRunning = true;
                try {
                    if (delay > 0) {
                        sleep(delay);
                    }
                    String clipboardContent = httpConn.getClipboard();
                    ClipData clipData = ClipData.newPlainText(CLIPBOARD_IDENTIFIER, clipboardContent);

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                        ClipDescription clipDescription = clipData.getDescription();
                        PersistableBundle newExtras = new PersistableBundle();
                        newExtras.putBoolean(CLIPBOARD_IDENTIFIER, true);
                        if (prefConfig.hideClipboardContent) {
                            // We don't know if the message is sensitive or not, to be safe mark them all as sensitive.
                            newExtras.putBoolean("android.content.extra.IS_SENSITIVE", true);
                        }
                        clipDescription.setExtras(newExtras);
                    }

                    clipboardManager.setPrimaryClip(clipData);
                    if (prefConfig.smartClipboardSyncToast) {
                        Game.this.runOnUiThread(() -> Toast.makeText(Game.this, getString(R.string.get_clipboard_success), Toast.LENGTH_SHORT).show());
                    }
                } catch (Exception e) {
                    e.printStackTrace();
                    if (prefConfig.smartClipboardSyncToast) {
                        Game.this.runOnUiThread(() -> Toast.makeText(Game.this, getString(R.string.get_clipboard_failed) + e.getMessage(), Toast.LENGTH_SHORT).show());
                    }
                }
                clipboardSyncRunning = false;
            }
        }.start();

        return true;
    }

    private TouchContext getTouchContext(int actionIndex, TouchContext[] inputContextMap)
    {
        if (actionIndex < inputContextMap.length) {
            return inputContextMap[actionIndex];
        }
        else {
            return null;
        }
    }

    @Override
    public void toggleKeyboard() {
        if (isOnExternalDisplay()) {
            ExternalDisplayControlActivity.toggleKeyboard();
        } else {
            LimeLog.info("Toggling keyboard overlay");
            InputMethodManager inputManager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            inputManager.toggleSoftInput(0, 0);
        }
    }

    private byte getLiTouchTypeFromEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN:
                return MoonBridge.LI_TOUCH_EVENT_DOWN;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
                if ((event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                    return MoonBridge.LI_TOUCH_EVENT_CANCEL;
                }
                else {
                    return MoonBridge.LI_TOUCH_EVENT_UP;
                }

            case MotionEvent.ACTION_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_MOVE;

            case MotionEvent.ACTION_CANCEL:
                // ACTION_CANCEL applies to *all* pointers in the gesture, so it maps to CANCEL_ALL
                // rather than CANCEL. For a single pointer cancellation, that's indicated via
                // FLAG_CANCELED on a ACTION_POINTER_UP.
                // https://developer.android.com/develop/ui/views/touch-and-input/gestures/multi
                return MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL;

            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
                return MoonBridge.LI_TOUCH_EVENT_HOVER;

            case MotionEvent.ACTION_HOVER_EXIT:
                return MoonBridge.LI_TOUCH_EVENT_HOVER_LEAVE;

            case MotionEvent.ACTION_BUTTON_PRESS:
            case MotionEvent.ACTION_BUTTON_RELEASE:
                return MoonBridge.LI_TOUCH_EVENT_BUTTON_ONLY;

            default:
                return -1;
        }
    }

    //灵敏度保存到集合 适配多个手指
    private Map<String,SensitivityBean> sensitivityMap=new HashMap<>();

    //修改移动的触控灵敏度（通过修改移动的距离实现） 默认使用右半边屏幕的时候开启
    private float[] getStreamViewRelativeSensitivityXY(MotionEvent event,float normalizedX,float normalizedY,int pointerIndex){
        float[] normalized=new float[2];
        normalized[0]=normalizedX;
        normalized[1]=normalizedY;

        //如果不是全局模式 并且 坐标 不在右边 则返回
        if(!prefConfig.touchSensitivityGlobal&&normalizedX<getResources().getDisplayMetrics().widthPixels/2){
            return normalized;
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            SensitivityBean bean=sensitivityMap.get(String.valueOf(event.getPointerId(pointerIndex)));
            if(bean==null){
                bean=new SensitivityBean();
            }
            if(bean.getLastAbsoluteX() !=-1){
                float dx=normalizedX- bean.getLastAbsoluteX();
                float dy=normalizedY- bean.getLastAbsoluteY();
                dx*=0.01f*prefConfig.touchSensitivityX;//灵敏度
                dy*=0.01f*prefConfig.touchSensitivityY;
                normalizedX= bean.getLastRelativelyX() +dx;
                normalizedY= bean.getLastRelativelyY() +dy;
            }
            if(prefConfig.touchSensitivityRotationAuto){
                if(normalizedX>= streamContainer.getWidth()){
                    normalizedX= streamContainer.getWidth()/2.0f;
                }
                if(normalizedY>= streamContainer.getHeight()){
                    normalizedY= streamContainer.getHeight()/2.0f;
                }
            }
            bean.setLastAbsoluteX(event.getX(pointerIndex));
            bean.setLastAbsoluteY(event.getY(pointerIndex));
            bean.setLastRelativelyX(normalizedX);
            bean.setLastRelativelyY(normalizedY);
            sensitivityMap.put(String.valueOf(event.getPointerId(pointerIndex)),bean);
        }
        //抬起的时候，恢复初始化状态
        if (event.getActionMasked() == MotionEvent.ACTION_UP||event.getActionMasked() == MotionEvent.ACTION_POINTER_UP) {
            sensitivityMap.remove(String.valueOf(event.getPointerId(pointerIndex)));
        }
        normalized[0]=normalizedX;
        normalized[1]=normalizedY;
        return normalized;
    }


    private float[] getStreamViewRelativeNormalizedXY(View view, MotionEvent event, int pointerIndex) {
        float normalizedX = event.getX(pointerIndex);
        float normalizedY = event.getY(pointerIndex);
        //开启自定义修改触控灵敏度 并且 数值不为100
        if(prefConfig.enableTouchSensitivity&&(prefConfig.touchSensitivityX !=100||prefConfig.touchSensitivityY!=100)){
            float[] normalized=getStreamViewRelativeSensitivityXY(event,normalizedX,normalizedY,pointerIndex);
            normalizedX=normalized[0];
            normalizedY=normalized[1];
        }
        // For the containing background view, we must subtract the origin
        // of the StreamView to get video-relative coordinates.
        if (view != streamContainer) {
            float[] normalized = getNormalizedCoordinates(streamContainer, normalizedX, normalizedY);
            normalizedX = normalized[0];
            normalizedY = normalized[1];
        }

        normalizedX = Math.max(normalizedX, 0.0f);
        normalizedY = Math.max(normalizedY, 0.0f);

        normalizedX = Math.min(normalizedX, streamContainer.getWidth());
        normalizedY = Math.min(normalizedY, streamContainer.getHeight());

        normalizedX /= streamContainer.getWidth();
        normalizedY /= streamContainer.getHeight();

        return new float[] { normalizedX, normalizedY };
    }

    private float[] getNormalizedCoordinates(View streamView, float rawX, float rawY) {
        float scaleX = streamView.getScaleX();
        float scaleY = streamView.getScaleY();

        float normalizedX = (rawX - streamView.getX()) / scaleX;
        float normalizedY = (rawY - streamView.getY()) / scaleY;

        return new float[] { normalizedX, normalizedY };
    }

    private static float normalizeValueInRange(float value, InputDevice.MotionRange range) {
        return (value - range.getMin()) / range.getRange();
    }

    private static float getPressureOrDistance(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                // Hover events report distance
                if (dev != null) {
                    InputDevice.MotionRange distanceRange = dev.getMotionRange(MotionEvent.AXIS_DISTANCE, event.getSource());
                    if (distanceRange != null) {
                        return normalizeValueInRange(event.getAxisValue(MotionEvent.AXIS_DISTANCE, pointerIndex), distanceRange);
                    }
                }
                return 0.0f;

            default:
                // Other events report pressure
                return event.getPressure(pointerIndex);
        }
    }

    private static short getRotationDegrees(MotionEvent event, int pointerIndex) {
        InputDevice dev = event.getDevice();
        if (dev != null) {
            if (dev.getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) != null) {
                short rotationDegrees = (short) Math.toDegrees(event.getOrientation(pointerIndex));
                if (rotationDegrees < 0) {
                    rotationDegrees += 360;
                }
                return rotationDegrees;
            }
        }
        return MoonBridge.LI_ROT_UNKNOWN;
    }

    private static float[] polarToCartesian(float r, float theta) {
        return new float[] { (float)(r * Math.cos(theta)), (float)(r * Math.sin(theta)) };
    }

    private static float cartesianToR(float[] point) {
        return (float)Math.sqrt(Math.pow(point[0], 2) + Math.pow(point[1], 2));
    }

    private float[] getStreamViewNormalizedContactArea(MotionEvent event, int pointerIndex) {
        float orientation;

        // If the orientation is unknown, we'll just assume it's at a 45 degree angle and scale it by
        // X and Y scaling factors evenly.
        if (event.getDevice() == null || event.getDevice().getMotionRange(MotionEvent.AXIS_ORIENTATION, event.getSource()) == null) {
            orientation = (float)(Math.PI / 4);
        }
        else {
            orientation = event.getOrientation(pointerIndex);
        }

        float contactAreaMajor, contactAreaMinor;
        switch (event.getActionMasked()) {
            // Hover events report the tool size
            case MotionEvent.ACTION_HOVER_ENTER:
            case MotionEvent.ACTION_HOVER_MOVE:
            case MotionEvent.ACTION_HOVER_EXIT:
                contactAreaMajor = event.getToolMajor(pointerIndex);
                contactAreaMinor = event.getToolMinor(pointerIndex);
                break;

            // Other events report contact area
            default:
                contactAreaMajor = event.getTouchMajor(pointerIndex);
                contactAreaMinor = event.getTouchMinor(pointerIndex);
                break;
        }

        // The contact area major axis is parallel to the orientation, so we simply convert
        // polar to cartesian coordinates using the orientation as theta.
        float[] contactAreaMajorCartesian = polarToCartesian(contactAreaMajor, orientation);

        // The contact area minor axis is perpendicular to the contact area major axis (and thus
        // the orientation), so rotate the orientation angle by 90 degrees.
        float[] contactAreaMinorCartesian = polarToCartesian(contactAreaMinor, (float)(orientation + (Math.PI / 2)));

        // Normalize the contact area to the stream view size
        contactAreaMajorCartesian[0] = Math.min(Math.abs(contactAreaMajorCartesian[0]), streamContainer.getWidth()) / streamContainer.getWidth();
        contactAreaMinorCartesian[0] = Math.min(Math.abs(contactAreaMinorCartesian[0]), streamContainer.getWidth()) / streamContainer.getWidth();
        contactAreaMajorCartesian[1] = Math.min(Math.abs(contactAreaMajorCartesian[1]), streamContainer.getHeight()) / streamContainer.getHeight();
        contactAreaMinorCartesian[1] = Math.min(Math.abs(contactAreaMinorCartesian[1]), streamContainer.getHeight()) / streamContainer.getHeight();

        // Convert the normalized values back into polar coordinates
        return new float[] { cartesianToR(contactAreaMajorCartesian), cartesianToR(contactAreaMinorCartesian) };
    }

    private boolean sendPenEventForPointer(View view, MotionEvent event, byte eventType, byte toolType, int pointerIndex) {
        byte penButtons = 0;
        if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_PRIMARY) != 0) {
            penButtons |= MoonBridge.LI_PEN_BUTTON_PRIMARY;
        }
        if ((event.getButtonState() & MotionEvent.BUTTON_STYLUS_SECONDARY) != 0) {
            penButtons |= MoonBridge.LI_PEN_BUTTON_SECONDARY;
        }

        byte tiltDegrees = MoonBridge.LI_TILT_UNKNOWN;
        InputDevice dev = event.getDevice();
        if (dev != null) {
            if (dev.getMotionRange(MotionEvent.AXIS_TILT, event.getSource()) != null) {
                tiltDegrees = (byte)Math.toDegrees(event.getAxisValue(MotionEvent.AXIS_TILT, pointerIndex));
            }
        }

        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, event, pointerIndex);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendPenEvent(eventType, toolType, penButtons,
                normalizedCoords[0], normalizedCoords[1],
                getPressureOrDistance(event, pointerIndex),
                normalizedContactArea[0], normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex), tiltDegrees) != MoonBridge.LI_ERR_UNSUPPORTED;
    }

    private static byte convertToolTypeToStylusToolType(MotionEvent event, int pointerIndex) {
        switch (event.getToolType(pointerIndex)) {
            case MotionEvent.TOOL_TYPE_ERASER:
                return MoonBridge.LI_TOOL_TYPE_ERASER;
            case MotionEvent.TOOL_TYPE_STYLUS:
                return MoonBridge.LI_TOOL_TYPE_PEN;
            default:
                return MoonBridge.LI_TOOL_TYPE_UNKNOWN;
        }
    }

    private boolean trySendPenEvent(View view, MotionEvent event) {
        byte eventType = getLiTouchTypeFromEvent(event);
        if (eventType < 0) {
            return false;
        }

        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            // Move events may impact all active pointers
            boolean handledStylusEvent = false;
            for (int i = 0; i < event.getPointerCount(); i++) {
                byte toolType = convertToolTypeToStylusToolType(event, i);
                if (toolType == MoonBridge.LI_TOOL_TYPE_UNKNOWN) {
                    // Not a stylus pointer, so skip it
                    continue;
                }
                else {
                    // This pointer is a stylus, so we'll report that we handled this event
                    handledStylusEvent = true;
                }

                if (!sendPenEventForPointer(view, event, eventType, toolType, i)) {
                    // Pen events aren't supported by the host
                    return false;
                }
            }
            return handledStylusEvent;
        }
        else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            // Cancel impacts all active pointers
            return conn.sendPenEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, MoonBridge.LI_TOOL_TYPE_UNKNOWN, (byte)0,
                    0, 0, 0, 0, 0,
                    MoonBridge.LI_ROT_UNKNOWN, MoonBridge.LI_TILT_UNKNOWN) != MoonBridge.LI_ERR_UNSUPPORTED;
        }
        else {
            // Up, Down, and Hover events are specific to the action index
            byte toolType = convertToolTypeToStylusToolType(event, event.getActionIndex());
            if (toolType == MoonBridge.LI_TOOL_TYPE_UNKNOWN) {
                // Not a stylus event
                return false;
            }
            return sendPenEventForPointer(view, event, eventType, toolType, event.getActionIndex());
        }
    }

    private boolean sendTouchEventForPointer(View view, MotionEvent event, byte eventType, int pointerIndex) {
        float[] normalizedCoords = getStreamViewRelativeNormalizedXY(view, event, pointerIndex);
        float[] normalizedContactArea = getStreamViewNormalizedContactArea(event, pointerIndex);
        return conn.sendTouchEvent(eventType, event.getPointerId(pointerIndex),
                normalizedCoords[0], normalizedCoords[1],
                getPressureOrDistance(event, pointerIndex),
                normalizedContactArea[0], normalizedContactArea[1],
                getRotationDegrees(event, pointerIndex)) != MoonBridge.LI_ERR_UNSUPPORTED;
    }

    private boolean trySendTouchEvent(View view, MotionEvent event) {
        byte eventType = getLiTouchTypeFromEvent(event);
        if (eventType < 0) {
            return false;
        }

        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) {
            // Move events may impact all active pointers
            for (int i = 0; i < event.getPointerCount(); i++) {
                if (!sendTouchEventForPointer(view, event, eventType, i)) {
                    return false;
                }
            }
            return true;
        }
        else if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
            // Cancel impacts all active pointers
            return conn.sendTouchEvent(MoonBridge.LI_TOUCH_EVENT_CANCEL_ALL, 0,
                    0, 0, 0, 0, 0,
                    MoonBridge.LI_ROT_UNKNOWN) != MoonBridge.LI_ERR_UNSUPPORTED;
        }
        else {
            // Up, Down, and Hover events are specific to the action index
            return sendTouchEventForPointer(view, event, eventType, event.getActionIndex());
        }
    }

    // Returns true if the event was consumed
    // NB: View is only present if called from a view callback
    public boolean handleMotionEvent(View view, MotionEvent event) {
        if (streamMenu != null && streamMenu.isShowing()) {
            if ((event.getSource() & InputDevice.SOURCE_CLASS_JOYSTICK) != 0) {
                float hx = event.getAxisValue(MotionEvent.AXIS_HAT_X);
                float hy = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
                float x = Math.abs(hx) > 0.5f ? hx : event.getAxisValue(MotionEvent.AXIS_X);
                float y = Math.abs(hy) > 0.5f ? hy : event.getAxisValue(MotionEvent.AXIS_Y);
                streamMenu.onStick(x, y);
            }
            return true;
        }
        if (handleRadialMotion(event)) {
            return true;
        }

        // Pass through mouse/touch/joystick input if we're not grabbing
        if (!grabbedInput) {
            return false;
        }

        int deviceId = event.getDeviceId();
        if (prefConfig.ignoreSynthEvents && deviceId <= 0) {
            return false;
        }

        int eventSource = event.getSource();
        int deviceSources = event.getDevice() != null ? event.getDevice().getSources() : 0;
        if ((eventSource & InputDevice.SOURCE_CLASS_JOYSTICK) != 0) {
            if (controllerHandler.handleMotionEvent(event)) {
                return true;
            }
        }
        else if ((deviceSources & InputDevice.SOURCE_CLASS_JOYSTICK) != 0 && controllerHandler.tryHandleTouchpadEvent(event)) {
            return true;
        }
        else if ((eventSource & InputDevice.SOURCE_CLASS_POINTER) != 0 ||
                (eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 ||
                eventSource == InputDevice.SOURCE_MOUSE_RELATIVE)
        {
            boolean hasActionButton = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || (event.getActionButton() != 0);
            // This case is for mice and non-finger touch devices
            if (
                    eventSource == InputDevice.SOURCE_MOUSE ||
                            ((eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 && hasActionButton) || // SOURCE_TOUCHPAD
                            (eventSource == InputDevice.SOURCE_MOUSE_RELATIVE ||
                                    (event.getPointerCount() >= 1 &&
                                            (event.getToolType(0) == MotionEvent.TOOL_TYPE_MOUSE ||
                                                    event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS ||
                                                    event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER)) ||
                                    eventSource == 12290) // 12290 = Samsung DeX mode desktop mouse
            ) {
                int buttonState = event.getButtonState();
                int changedButtons = buttonState ^ lastButtonState;

                // Two finger click
                if ((eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0 &&
                        event.getPointerCount() == 2 &&
                        (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && event.getActionButton() == MotionEvent.BUTTON_PRIMARY)) {
                    if (event.getActionMasked() == MotionEvent.ACTION_BUTTON_PRESS) {
                        buttonState |= MotionEvent.BUTTON_SECONDARY;
                    }
                    else if (event.getActionMasked() == MotionEvent.ACTION_BUTTON_RELEASE) {
                        buttonState &= ~MotionEvent.BUTTON_SECONDARY;
                    }
                    // We may not pressing the primary button down from a previous event,
                    // so be sure to clear that bit out the button state.
                    buttonState &= ~MotionEvent.BUTTON_PRIMARY;
                    buttonState |= (lastButtonState & MotionEvent.BUTTON_PRIMARY);

                    changedButtons = buttonState ^ lastButtonState;
                }

                // Ignore mouse input if we're not capturing from our input source
                if (!inputCaptureProvider.isCapturingActive()) {
                    // We return true here because otherwise the events may end up causing
                    // Android to synthesize d-pad events.
                    return true;
                }

                // Always update the position before sending any button events. If we're
                // dealing with a stylus without hover support, our position might be
                // significantly different than before.
                if (inputCaptureProvider.eventHasRelativeMouseAxes(event)) {
                    // Send the deltas straight from the motion event
                    short deltaX = (short)inputCaptureProvider.getRelativeAxisX(event);
                    short deltaY = (short)inputCaptureProvider.getRelativeAxisY(event);

                    if (deltaX != 0 || deltaY != 0) {
                        if (prefConfig.absoluteMouseMode) {
                            // NB: view may be null, but we can unconditionally use streamView because we don't need to adjust
                            // relative axis deltas for the position of the streamView within the parent's coordinate system.
                            conn.sendMouseMoveAsMousePosition(deltaX, deltaY, (short) streamContainer.getWidth(), (short) streamContainer.getHeight());
                        }
                        else {
                            conn.sendMouseMove(deltaX, deltaY);
                        }
                    }
                }
                else if ((eventSource & InputDevice.SOURCE_CLASS_POSITION) != 0) {
                    // If this input device is not associated with the view itself (like a trackpad),
                    // we'll convert the device-specific coordinates to use to send the cursor position.
                    // This really isn't ideal but it's probably better than nothing.
                    //
                    // Trackpad on newer versions of Android (Oreo and later) should be caught by the
                    // relative axes case above. If we get here, we're on an older version that doesn't
                    // support pointer capture.
                    InputDevice device = event.getDevice();
                    if (device != null) {
                        InputDevice.MotionRange xRange = device.getMotionRange(MotionEvent.AXIS_X, eventSource);
                        InputDevice.MotionRange yRange = device.getMotionRange(MotionEvent.AXIS_Y, eventSource);

                        // All touchpads coordinate planes should start at (0, 0)
                        if (xRange != null && yRange != null && xRange.getMin() == 0 && yRange.getMin() == 0) {
                            int xMax = (int)xRange.getMax();
                            int yMax = (int)yRange.getMax();

                            // Touchpads must be smaller than (65535, 65535)
                            if (xMax <= Short.MAX_VALUE && yMax <= Short.MAX_VALUE) {
                                conn.sendMousePosition((short)event.getX(), (short)event.getY(),
                                        (short)xMax, (short)yMax);
                            }
                        }
                    }
                }
                else if (view != null && trySendPenEvent(view, event)) {
                    // If our host supports pen events, send it directly
                    return true;
                }
                else if (view != null) {
                    if (event.getToolType(0) == MotionEvent.TOOL_TYPE_FINGER) {
                        // Handle trackpad two finger swipes when pointer is not captured by synthesizing a trackpad movement
                        // Android emulates trackpad  two finger swipes as one finger swipe on the screen
                        int eventAction = event.getActionMasked();
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && event.getClassification() == MotionEvent.CLASSIFICATION_TWO_FINGER_SWIPE) {
                            if (!pointerSwiping) {
                                pointerSwiping = true;
                                handleTouchInput(event, trackpadContextMap, false, prefConfig.trackpadSwapAxis, MotionEvent.ACTION_POINTER_DOWN, 1, 2);
                            }
                            return handleTouchInput(event, trackpadContextMap, false, prefConfig.trackpadSwapAxis, MotionEvent.ACTION_MOVE, 1, 2);
                        } else if (pointerSwiping && eventAction == MotionEvent.ACTION_UP) {
                            pointerSwiping = false;
                            synthClickPending = false;
                            handleTouchInput(event, trackpadContextMap, false, prefConfig.trackpadSwapAxis, MotionEvent.ACTION_POINTER_UP, 1, 2);
                            return true;
                        }

                        // Press & Hold / Double-Tap & Hold for Selection or Drag & Drop
                        double positionDelta = Math.sqrt(
                                Math.pow(event.getX() - lastTouchDownX, 2) +
                                        Math.pow(event.getY() - lastTouchDownY, 2)
                        );

                        if (synthClickPending &&
                                event.getEventTime() - synthTouchDownTime >= prefConfig.trackpadDragDropThreshold) {
                            if (positionDelta > 50) {
                                pendingDrag = false;
                            } else if (pendingDrag) {
                                pendingDrag = false;
                                isDragging = true;
                                if (prefConfig.trackpadDragDropVibration) {
                                    Vibrator vibrator = ((Vibrator) getSystemService(Context.VIBRATOR_SERVICE));
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        vibrator.vibrate(VibrationEffect.createOneShot(20, 127));
                                    } else {
                                        vibrator.vibrate(20);
                                    }
                                }
                                conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                                return true;
                            }
                        }

                        switch (eventAction) {
                            case MotionEvent.ACTION_HOVER_MOVE:
                            case MotionEvent.ACTION_MOVE:
                                updateMousePosition(view, event);
                                return true;
                            case MotionEvent.ACTION_HOVER_EXIT:
                            case MotionEvent.ACTION_DOWN:
                                pendingDrag = true;
                                synthClickPending = true;
                                lastTouchDownX = event.getX();
                                lastTouchDownY = event.getY();
                                synthTouchDownTime = event.getEventTime();
                                return true;
                            case MotionEvent.ACTION_HOVER_ENTER:
                            case MotionEvent.ACTION_UP:
                                if (synthClickPending) {
                                    long timeDiff = event.getEventTime() - synthTouchDownTime;

                                    if (eventSource == 12290) {
                                        // Special handle for DeX
                                        // DeX reports button secondary when tapping with two fingers
                                        // So there's no need to distinguish left/right click by time difference
                                        if (timeDiff < 120) {
                                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                                        }
                                    } else {
                                        if (timeDiff < 20) {
                                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                                        } else if (timeDiff < 120) {
                                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
                                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
                                        }
                                    }
                                    if (isDragging) {
                                        isDragging = false;
                                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                                    }
                                    pendingDrag = false;
                                    synthClickPending = false;
                                }
                                return true;
                            case MotionEvent.ACTION_BUTTON_PRESS:
                            case MotionEvent.ACTION_BUTTON_RELEASE:
                                synthClickPending = false;
                            default:
                                break;
                        }
                    } else {
                        updateMousePosition(view, event);
                    }
                }

                if (event.getActionMasked() == MotionEvent.ACTION_SCROLL) {
                    // Send the vertical scroll packet
                    conn.sendMouseHighResScroll((short)(event.getAxisValue(MotionEvent.AXIS_VSCROLL) * 120));
                    conn.sendMouseHighResHScroll((short)(event.getAxisValue(MotionEvent.AXIS_HSCROLL) * 120));
                }

                if ((changedButtons & MotionEvent.BUTTON_PRIMARY) != 0) {
                    if ((buttonState & MotionEvent.BUTTON_PRIMARY) != 0) {
                        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                    }
                    else {
                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                    }
                }

                // Mouse secondary or stylus primary is right click (stylus down is left click)
                if ((changedButtons & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                    if ((buttonState & (MotionEvent.BUTTON_SECONDARY | MotionEvent.BUTTON_STYLUS_PRIMARY)) != 0) {
                        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
                    }
                    else {
                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
                    }
                }

                // Mouse tertiary or stylus secondary is middle click
                if ((changedButtons & (MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
                    if ((buttonState & (MotionEvent.BUTTON_TERTIARY | MotionEvent.BUTTON_STYLUS_SECONDARY)) != 0) {
                        conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_MIDDLE);
                    }
                    else {
                        conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_MIDDLE);
                    }
                }

                if (prefConfig.mouseNavButtons) {
                    if ((changedButtons & MotionEvent.BUTTON_BACK) != 0) {
                        if ((buttonState & MotionEvent.BUTTON_BACK) != 0) {
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_X1);
                        }
                        else {
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_X1);
                        }
                    }

                    if ((changedButtons & MotionEvent.BUTTON_FORWARD) != 0) {
                        if ((buttonState & MotionEvent.BUTTON_FORWARD) != 0) {
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_X2);
                        }
                        else {
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_X2);
                        }
                    }
                }

                // Handle stylus presses
                if (event.getPointerCount() == 1 && event.getActionIndex() == 0) {
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                            lastAbsTouchDownTime = event.getEventTime();
                            lastAbsTouchDownX = event.getX(0);
                            lastAbsTouchDownY = event.getY(0);

                            // Stylus is left click
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_LEFT);
                        } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                            lastAbsTouchDownTime = event.getEventTime();
                            lastAbsTouchDownX = event.getX(0);
                            lastAbsTouchDownY = event.getY(0);

                            // Eraser is right click
                            conn.sendMouseButtonDown(MouseButtonPacket.BUTTON_RIGHT);
                        }
                    }
                    else if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                        if (event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS) {
                            lastAbsTouchUpTime = event.getEventTime();
                            lastAbsTouchUpX = event.getX(0);
                            lastAbsTouchUpY = event.getY(0);

                            // Stylus is left click
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_LEFT);
                        } else if (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER) {
                            lastAbsTouchUpTime = event.getEventTime();
                            lastAbsTouchUpX = event.getX(0);
                            lastAbsTouchUpY = event.getY(0);

                            // Eraser is right click
                            conn.sendMouseButtonUp(MouseButtonPacket.BUTTON_RIGHT);
                        }
                    }
                }

                lastButtonState = buttonState;
            }
            // This case is for fingers
            else {
                if (eventSource == InputDevice.SOURCE_TOUCHPAD) {
                    return handleTouchInput(event, trackpadContextMap, false);
                } else {
                    if (virtualController != null &&
                            (virtualController.getControllerMode() == VirtualController.ControllerMode.MoveButtons ||
                                    virtualController.getControllerMode() == VirtualController.ControllerMode.ResizeButtons)) {
                        // Ignore presses when the virtual controller is being configured
                        return true;
                    }

                    if (isPanZoomMode) {
                        // panning the streamView
                        panZoomHandler.handleTouchEvent(event);
                        return true;
                    }

                    // If touch is disabled or not initialized, we'll try panning the streamView
                    if (touchContextMap[0] == null) {
                        return true;
                    }

                    if (prefConfig.enableMultiTouchGestures || !prefConfig.enableMultiTouchScreen) {
                        int pointerCount = event.getPointerCount();
                        if (pointerCount > 2) {
                            int eventAction = event.getActionMasked();
                            if (
                                    (
                                            eventAction == MotionEvent.ACTION_POINTER_DOWN
                                                    || eventAction == MotionEvent.ACTION_POINTER_UP
                                                    || eventAction == MotionEvent.ACTION_UP
                                    )
                                            && handleMultiTouchGesture(event, eventAction, pointerCount, view)
                            ) {
                                return true;
                            }
                        }
                    }

                    if (prefConfig.enableMultiTouchScreen && !prefConfig.touchscreenTrackpad && trySendTouchEvent(view, event)) {
                        // If this host supports touch events and absolute touch is enabled,
                        // send it directly as a touch event.
                        return true;
                    }

                    return handleTouchInput(event, touchContextMap, true);
                }
            }

            // Handled a known source
            return true;
        }

        // Unknown class
        return false;
    }

    private boolean handleTouchInput(MotionEvent event, TouchContext[] inputContextMap, boolean isTouchScreen) {
        // Actual invert logic is handled within the touch context
        return handleTouchInput(event, inputContextMap, isTouchScreen, false, event.getActionMasked(), event.getActionIndex(), event.getPointerCount());
    }

    private boolean handleTouchInput(MotionEvent event, TouchContext[] inputContextMap, boolean isTouchScreen, boolean invertAxis, int eventAction, int actionIndex, int pointerCount) {
        TouchContext context = getTouchContext(actionIndex, inputContextMap);
        if (context == null) {
            return false;
        }

        int actualActionIndex = event.getActionIndex();
        int actualPointerCount = event.getPointerCount();

        boolean shouldDuplicateMovement = actualPointerCount < pointerCount;

        if (eventAction == MotionEvent.ACTION_MOVE) {
            // ACTION_MOVE is special because it always has actionIndex == 0
            // We'll call the move handlers for all indexes manually

            // First process the historical events
            for (int i = 0; i < event.getHistorySize(); i++) {
                for (TouchContext aTouchContextMap : inputContextMap) {
                    if (aTouchContextMap.getActionIndex() < pointerCount)
                    {
                        int aActionIndex = shouldDuplicateMovement ? 0 : aTouchContextMap.getActionIndex();
                        int historicalX = (int)event.getHistoricalX(aActionIndex, i);
                        int historicalY = (int)event.getHistoricalY(aActionIndex, i);
                        if (isTouchScreen) {
                            float[] normalizedCoords = getNormalizedCoordinates(streamContainer, historicalX, historicalY);
                            historicalX = (int)normalizedCoords[0];
                            historicalY = (int)normalizedCoords[1];
                        }

                        // Invert axis again since synthetic events are not inverted
                        // Invert twice could correct the direction
                        // Blame Android for this problem
                        // some devices report inverted axis when trackpad pointer is captured
                        // but not when they're simulated as swipes on the screen
                        if (invertAxis) {
                            aTouchContextMap.touchMoveEvent(
                                    historicalY,
                                    historicalX,
                                    event.getHistoricalEventTime(i)
                            );
                        } else {
                            aTouchContextMap.touchMoveEvent(
                                    historicalX,
                                    historicalY,
                                    event.getHistoricalEventTime(i)
                            );
                        }
                    }
                }
            }

            // Now process the current values
            for (TouchContext aTouchContextMap : inputContextMap) {
                if (aTouchContextMap.getActionIndex() < pointerCount)
                {
                    int aActionIndex = shouldDuplicateMovement ? 0 : aTouchContextMap.getActionIndex();
                    int currentX = (int)event.getX(aActionIndex);
                    int currentY = (int)event.getY(aActionIndex);
                    if (isTouchScreen) {
                        float[] normalizedCoords = getNormalizedCoordinates(streamContainer, currentX, currentY);
                        currentX = (int)normalizedCoords[0];
                        currentY = (int)normalizedCoords[1];
                    }

                    // Invert axis again since synthetic events are not inverted
                    if (invertAxis) {
                        aTouchContextMap.touchMoveEvent(
                                currentY,
                                currentX,
                                event.getEventTime()
                        );
                    } else {
                        aTouchContextMap.touchMoveEvent(
                                currentX,
                                currentY,
                                event.getEventTime());
                    }
                }
            }

            return true;
        }

        int eventX = (int)event.getX(actualActionIndex);
        int eventY = (int)event.getY(actualActionIndex);

        // Handle view scaling
        if (isTouchScreen) {
            float[] normalizedCoords = getNormalizedCoordinates(streamContainer, eventX, eventY);
            eventX = (int)normalizedCoords[0];
            eventY = (int)normalizedCoords[1];
        }

        switch (eventAction)
        {
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_DOWN:
                for (TouchContext touchContext : inputContextMap) {
                    touchContext.setPointerCount(pointerCount);
                }
                context.touchDownEvent(eventX, eventY, event.getEventTime(), true);
                break;
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                if (prefConfig.touchscreenTrackpad) {
                    if (pointerCount == 1 &&
                            (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || (event.getFlags() & MotionEvent.FLAG_CANCELED) == 0)) {
                        // All fingers up
                        long currentEventTime = event.getEventTime();
                        if (currentEventTime - threeFingerDownTime < THREE_FINGER_TAP_THRESHOLD) {
                            // This is a 3 finger tap to bring up the keyboard
                            toggleKeyboard();
                            return true;
                        } else if (currentEventTime - fourFingerDownTime < FOUR_FINGER_TAP_THRESHOLD) {
                            toggleFullKeyboard();
                            return true;
                        } else if (currentEventTime - fiveFingerDownTime < FIVE_FINGER_TAP_THRESHOLD) {
                            if(prefConfig.enableBackMenu) {
                                showGameMenu(null);
                            }
                            return true;
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && (event.getFlags() & MotionEvent.FLAG_CANCELED) != 0) {
                    context.cancelTouch();
                }
                else {
                    context.touchUpEvent(eventX, eventY, event.getEventTime());
                }

                for (TouchContext touchContext : inputContextMap) {
                    touchContext.setPointerCount(pointerCount - 1);
                }
                if (actionIndex == 0 && pointerCount > 1 && !context.isCancelled()) {
                    // The original secondary touch now becomes primary
                    int pointer1X = (int)event.getX(1);
                    int pointer1Y = (int)event.getY(1);
                    if (isTouchScreen) {
                        float[] normalizedCoords = getNormalizedCoordinates(streamContainer, pointer1X, pointer1Y);
                        pointer1X = (int)normalizedCoords[0];
                        pointer1Y = (int)normalizedCoords[1];
                    }
                    context.touchDownEvent(
                            pointer1X,
                            pointer1Y,
                            event.getEventTime(), false);
                }
                break;
            case MotionEvent.ACTION_CANCEL:
                for (TouchContext aTouchContext : inputContextMap) {
                    aTouchContext.cancelTouch();
                    aTouchContext.setPointerCount(0);
                }
                break;
            default:
                return false;
        }

        return true;
    }

    private boolean handleMultiTouchGesture(MotionEvent event, int eventAction, int pointerCount, View view) {

        if (eventAction == MotionEvent.ACTION_POINTER_DOWN) {
            if (pointerCount == 3) {
                threeFingerDownTime = event.getEventTime();
            } else if (pointerCount == 4) {
                threeFingerDownTime = 0;
                fourFingerDownTime = event.getEventTime();
            } else if (pointerCount == 5) {
                threeFingerDownTime = 0;
                fourFingerDownTime = 0;
                fiveFingerDownTime = event.getEventTime();
            }
        }

        switch (eventAction) {
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_UP:
                long currentEventTime = event.getEventTime();
                if (pointerCount >= 5 && fiveFingerDownTime > 0 && currentEventTime - fiveFingerDownTime < FIVE_FINGER_TAP_THRESHOLD) {
                    if(prefConfig.enableBackMenu) {
                        showGameMenu(null);
                    }
                    fiveFingerDownTime = 0;
                    break;
                } else if (pointerCount == 4 && fourFingerDownTime > 0 && currentEventTime - fourFingerDownTime < FOUR_FINGER_TAP_THRESHOLD) {
                    toggleFullKeyboard();
                    fourFingerDownTime = 0;
                    break;
                } else if (pointerCount == 3 && threeFingerDownTime > 0 && currentEventTime - threeFingerDownTime < THREE_FINGER_TAP_THRESHOLD) {
                    toggleKeyboard();
                    threeFingerDownTime = 0;
                    break;
                }
                threeFingerDownTime = 0;
                fourFingerDownTime = 0;
                fiveFingerDownTime = 0;

                cancelStaleTouchState(event, view);
                return false;
            default:
                return false;
        }

        cancelStaleTouchState(event, view);
        return true;
    }

    private void cancelStaleTouchState(MotionEvent event, View view) {
        MotionEvent cancelEvent = MotionEvent.obtain(event);
        cancelEvent.setAction(MotionEvent.ACTION_CANCEL);
        view.dispatchTouchEvent(cancelEvent);
        cancelEvent.recycle();
        for (TouchContext aTouchContext : touchContextMap) {
            aTouchContext.cancelTouch();
            aTouchContext.setPointerCount(0);
        }
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        return handleMotionEvent(null, event) || super.onGenericMotionEvent(event);

    }

    private void updateMousePosition(View touchedView, MotionEvent event) {
        // X and Y are already relative to the provided view object
        float eventX, eventY;
        // For our StreamView itself, we can use the coordinates unmodified.

        if (touchedView == streamContainer) {
            eventX = event.getX(0);
            eventY = event.getY(0);
        } else {
            // For the containing background view, we must subtract the origin
            // of the StreamView to get video-relative coordinates.
            eventX = event.getX(0) - streamContainer.getX();
            eventY = event.getY(0) - streamContainer.getY();
        }

        if (event.getPointerCount() == 1 && event.getActionIndex() == 0 &&
                (event.getToolType(0) == MotionEvent.TOOL_TYPE_ERASER ||
                        event.getToolType(0) == MotionEvent.TOOL_TYPE_STYLUS))
        {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_HOVER_ENTER:
                case MotionEvent.ACTION_HOVER_EXIT:
                case MotionEvent.ACTION_HOVER_MOVE:
                    if (event.getEventTime() - lastAbsTouchUpTime <= STYLUS_UP_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchUpX, 2) + Math.pow(eventY - lastAbsTouchUpY, 2)) <= STYLUS_UP_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch up and hover or touch down to allow more precise double-clicking
                        return;
                    }
                    break;

                case MotionEvent.ACTION_MOVE:
                case MotionEvent.ACTION_UP:
                    if (event.getEventTime() - lastAbsTouchDownTime <= STYLUS_DOWN_DEAD_ZONE_DELAY &&
                            Math.sqrt(Math.pow(eventX - lastAbsTouchDownX, 2) + Math.pow(eventY - lastAbsTouchDownY, 2)) <= STYLUS_DOWN_DEAD_ZONE_RADIUS) {
                        // Enforce a small deadzone between touch down and move or touch up to allow more precise double-clicking
                        return;
                    }
                    break;
            }
        }

        // We may get values slightly outside our view region on ACTION_HOVER_ENTER and ACTION_HOVER_EXIT.
        // Normalize these to the view size. We can't just drop them because we won't always get an event
        // right at the boundary of the view, so dropping them would result in our cursor never really
        // reaching the sides of the screen.
        eventX = Math.min(Math.max(eventX, 0), streamContainer.getWidth());
        eventY = Math.min(Math.max(eventY, 0), streamContainer.getHeight());

        conn.sendMousePosition((short)eventX, (short)eventY, (short) streamContainer.getWidth(), (short) streamContainer.getHeight());
    }

    @Override
    public boolean onGenericMotion(View view, MotionEvent event) {
        return handleMotionEvent(view, event);
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View view, MotionEvent event) {
        if (event.getAction() == MotionEvent.ACTION_DOWN) {
            // Tell the OS not to buffer input events for us
            //
            // NB: This is still needed even when we call the newer requestUnbufferedDispatch()!
            view.requestUnbufferedDispatch(event);
        }

        return handleMotionEvent(view, event);
    }

    @Override
    public void stageStarting(final String stage) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (spinner != null) {
                    spinner.setMessage(getResources().getString(R.string.conn_starting) + " " + stage);
                }
            }
        });
    }

    @Override
    public void stageComplete(String stage) {
    }

    private void stopConnection() {
        if (connecting || connected) {
            connecting = connected = false;
            updatePipAutoEnter();

            controllerHandler.stop();

            // Update GameManager state to indicate we're no longer in game
            UiHelper.notifyStreamEnded(this);
            pocketSustained(false);

            // Stop may take a few hundred ms to do some network I/O to tell
            // the server we're going away and clean up. Let it run in a separate
            // thread to keep things smooth for the UI. Inside moonlight-common,
            // we prevent another thread from starting a connection before and
            // during the process of stopping this one.
            ResumeTicket.markStopStarted();
            new Thread() {
                public void run() {
                    conn.stop();
                    if (httpConn != null && quitOnStop) {
                        try {
                            sleep(1000);
                            httpConn.quitApp();
                            if (!pocketSwitching) {
                                Game.this.runOnUiThread(() -> Toast.makeText(Game.this, Game.this.getResources().getString(R.string.applist_quit_success) + " " + appName, Toast.LENGTH_LONG).show());
                            }
                        } catch (Exception e) {
                            Game.this.runOnUiThread(() -> Toast.makeText(Game.this, e.getMessage(), Toast.LENGTH_LONG).show());
                        }
                    }
                    // Only now: a stream that restarts after this waits until the quit went through
                    ResumeTicket.markStopFinished();
                }
            }.start();
        }
    }

    @Override
    public boolean stageFailed(final String stage, final int portFlags, final int errorCode) {
        // Perform a connection test if the failure could be due to a blocked port
        // This does network I/O, so don't do it on the main thread.
        final int portTestResult = MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER, 443, portFlags);

        if (errorCode == 0 && portFlags != 0 && (portTestResult == MoonBridge.ML_TEST_RESULT_INCONCLUSIVE || portTestResult == 0)) {
            spinner.setMessage(getResources().getString(R.string.unlocking_or_starting));
            return true;
        }

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (spinner != null) {
                    spinner.dismiss();
                    spinner = null;
                }

                if (!displayedFailureDialog && pocketTryDesktopFallback(stage, errorCode)) {
                    displayedFailureDialog = true;
                    LimeLog.warning(stage + " failed: " + errorCode + " (trying through Desktop)");
                    return;
                }
                if (!displayedFailureDialog && pocketRetryStart(stage, errorCode)) {
                    displayedFailureDialog = true;
                    LimeLog.warning(stage + " failed: " + errorCode + " (PC busy, retrying)");
                    return;
                }
                if (!displayedFailureDialog) {
                    displayedFailureDialog = true;
                    LimeLog.severe(stage + " failed: " + errorCode);

                    // If video initialization failed and the surface is still valid, display extra information for the user
                    Surface currentSurface = streamContainer.getSurface();
                    if (stage.contains("video") && currentSurface != null && currentSurface.isValid()) {
                        Toast.makeText(Game.this, getResources().getText(R.string.video_decoder_init_failed), Toast.LENGTH_LONG).show();
                    }

                    String dialogText = getResources().getString(R.string.conn_error_msg) + " " + stage +" (error "+errorCode+")";

                    switch (errorCode) {
                        case 403: {
                            dialogText += "\n\n" + getResources().getString(R.string.error_msg_permission_denied) + " (" + getResources().getString(R.string.permission_launch_app) + ")";
                            break;
                        }
                        case -408: {
                            dialogText += "\n\n" + getResources().getString(R.string.error_msg_timeout);
                            break;
                        }
                        case -1: {
                            // The PC couldn't start the game (Apollo's generic launch failure)
                            dialogText += "\n\n" + getResources().getString(R.string.pocket_error_launch_failed);
                            break;
                        }
                        default: {
                            // do nothing
                        }
                    }

                    if (portFlags != 0) {
                        dialogText += "\n\n" + getResources().getString(R.string.check_ports_msg) + "\n" +
                                MoonBridge.stringifyPortFlags(portFlags, "\n");
                    }

                    if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0)  {
                        dialogText += "\n\n" + getResources().getString(R.string.nettest_text_blocked);
                    }

                    Dialog.displayDialog(Game.this, getResources().getString(R.string.conn_error_title),
                            dialogText + pocketTroubleshootHint(), true);
                    finishSecondScreen();
                }
            }
        });

        return false;
    }

    private void finishSecondScreen() {
        // Otherwise screen stays connected but not working with no way of quitting it
        if (prefConfig.enableFullExDisplay) {
            Handler h = new Handler();
            h.postDelayed(new Runnable() {
                @Override
                public void run() {
                    finish();
                }
            }, 2000);
        }
    }

    @Override
    public void connectionTerminated(final int errorCode) {
        // Perform a connection test if the failure could be due to a blocked port
        // This does network I/O, so don't do it on the main thread.
        final int portFlags = MoonBridge.getPortFlagsFromTerminationErrorCode(errorCode);
        final int portTestResult = MoonBridge.testClientConnectivity(ServerHelper.CONNECTION_TEST_SERVER,443, portFlags);

        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                // Let the display go to sleep now
                getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

                // Stop processing controller input
                controllerHandler.stop();
                timerHandler.removeCallbacksAndMessages(null);

                // Ungrab input
                setInputGrabState(false);

                if (!displayedFailureDialog) {
                    displayedFailureDialog = true;
                    LimeLog.severe("Connection terminated: " + errorCode);
                    stopConnection();

                    // Artemis Pocket: a running stream that dropped by itself reconnects
                    if (errorCode != MoonBridge.ML_ERROR_GRACEFUL_TERMINATION && pocketTryRecover(portTestResult)) {
                        return;
                    }

                    // Display the error dialog if it was an unexpected termination.
                    // Otherwise, just finish the activity immediately.
                    if (errorCode != MoonBridge.ML_ERROR_GRACEFUL_TERMINATION) {
                        String message;

                        if (portTestResult != MoonBridge.ML_TEST_RESULT_INCONCLUSIVE && portTestResult != 0) {
                            // If we got a blocked result, that supersedes any other error message
                            message = getResources().getString(R.string.nettest_text_blocked);
                        }
                        else {
                            switch (errorCode) {
                                case MoonBridge.ML_ERROR_NO_VIDEO_TRAFFIC:
                                    message = getResources().getString(R.string.no_video_received_error);
                                    break;

                                case MoonBridge.ML_ERROR_NO_VIDEO_FRAME:
                                    message = getResources().getString(R.string.no_frame_received_error);
                                    break;

                                case MoonBridge.ML_ERROR_UNEXPECTED_EARLY_TERMINATION:
                                case MoonBridge.ML_ERROR_PROTECTED_CONTENT:
                                    message = getResources().getString(R.string.early_termination_error);
                                    break;

                                case MoonBridge.ML_ERROR_FRAME_CONVERSION:
                                    message = getResources().getString(R.string.frame_conversion_error);
                                    break;

                                default:
                                    String errorCodeString;
                                    // We'll assume large errors are hex values
                                    if (Math.abs(errorCode) > 1000) {
                                        errorCodeString = Integer.toHexString(errorCode);
                                    }
                                    else {
                                        errorCodeString = Integer.toString(errorCode);
                                    }
                                    message = getResources().getString(R.string.conn_terminated_msg) + "\n\n" +
                                            getResources().getString(R.string.error_code_prefix) + " " + errorCodeString;
                                    break;
                            }
                        }

                        if (portFlags != 0) {
                            message += "\n\n" + getResources().getString(R.string.check_ports_msg) + "\n" +
                                    MoonBridge.stringifyPortFlags(portFlags, "\n");
                        }

                        Dialog.displayDialog(Game.this, getResources().getString(R.string.conn_terminated_title),
                                message + pocketTroubleshootHint(), true);
                    }
                    else {
                        finish();
                    }
                }
            }
        });
    }

    @Override
    public void connectionStatusUpdate(final int connectionStatus) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                pocketOnConnectionStatus(connectionStatus == MoonBridge.CONN_STATUS_POOR);
                if (prefConfig.disableWarnings) {
                    return;
                }

                if (connectionStatus == MoonBridge.CONN_STATUS_POOR) {
                    if (prefConfig.bitrate > 5000) {
                        notificationOverlayView.setText(getResources().getString(R.string.slow_connection_msg));
                    }
                    else {
                        notificationOverlayView.setText(getResources().getString(R.string.poor_connection_msg));
                    }

                    requestedNotificationOverlayVisibility = View.VISIBLE;
                }
                else if (connectionStatus == MoonBridge.CONN_STATUS_OKAY) {
                    requestedNotificationOverlayVisibility = View.GONE;
                }

                if (!isHidingOverlays) {
                    notificationOverlayView.setVisibility(requestedNotificationOverlayVisibility);
                }
            }
        });
    }

    @Override
    public void connectionStarted() {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (spinner != null) {
                    spinner.dismiss();
                    spinner = null;
                }

                connected = true;
                connecting = false;
                pocketSessionStartMs = android.os.SystemClock.elapsedRealtime();
                pocketLastBatteryAlert = 101;
                timerHandler.removeCallbacks(pocketBatteryWatch);
                timerHandler.postDelayed(pocketBatteryWatch, 5000);
                pocketOnStreamStarted();
                updatePipAutoEnter();

                // Hide the mouse cursor now after a short delay.
                // Doing it before dismissing the spinner seems to be undone
                // when the spinner gets displayed. On Android Q, even now
                // is too early to capture. We will delay a second to allow
                // the spinner to dismiss before capturing.
                timerHandler.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        setInputGrabState(true);
                    }
                }, 500);

                // Keep the display on
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

                // Update GameManager state to indicate we're in game
                UiHelper.notifyStreamConnected(Game.this);

                // Pocket Nexus: steady clocks while streaming, if the user asked and the device can
                pocketSustained(true);

                // Sync local clipboard to host
                handleFocusChange(true);

                // Ensure overlay toggle button visibility is properly set
                setupOverlayToggleButton();

                hideSystemUi(1000);

                if (prefConfig.preventPacketLoss) {
                    timerHandler.postDelayed(backgroundPing, 1000);
                }
            }
        });

        if (prefConfig.usbDriver) {
            // Start the USB driver
            bindService(new Intent(this, UsbDriverService.class),
                    usbDriverServiceConnection, Service.BIND_AUTO_CREATE);
        }

        // Report this shortcut being used (off the main thread to prevent ANRs)
        ComputerDetails computer = new ComputerDetails();
        computer.name = pcName;
        computer.uuid = Game.this.getIntent().getStringExtra(EXTRA_PC_UUID);
        ShortcutHelper shortcutHelper = new ShortcutHelper(this);
        shortcutHelper.reportComputerShortcutUsed(computer);
        if (appName != null) {
            // This may be null if launched from the "Resume Session" PC context menu item
            shortcutHelper.reportGameLaunched(computer, app);
        }
    }

    @Override
    public void displayMessage(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(Game.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override
    public void displayTransientMessage(final String message) {
        if (!prefConfig.disableWarnings) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    Toast.makeText(Game.this, message, Toast.LENGTH_LONG).show();
                }
            });
        }
    }

    @Override
    public void rumble(short controllerNumber, short lowFreqMotor, short highFreqMotor) {
        if (prefConfig.enableRumble) {
            LimeLog.info(String.format((Locale)null, "Rumble on gamepad %d: %04x %04x", controllerNumber, lowFreqMotor, highFreqMotor));
            controllerHandler.handleRumble(controllerNumber, lowFreqMotor, highFreqMotor);
        }
    }

    @Override
    public void rumbleTriggers(short controllerNumber, short leftTrigger, short rightTrigger) {
        LimeLog.info(String.format((Locale)null, "Rumble on gamepad triggers %d: %04x %04x", controllerNumber, leftTrigger, rightTrigger));

        controllerHandler.handleRumbleTriggers(controllerNumber, leftTrigger, rightTrigger);
    }

    @Override
    public void setHdrMode(boolean enabled, byte[] hdrMetadata) {
        LimeLog.info("Display HDR mode: " + (enabled ? "enabled" : "disabled"));
        decoderRenderer.setHdrMode(enabled, hdrMetadata);
    }

    @Override
    public void setMotionEventState(short controllerNumber, byte motionType, short reportRateHz) {
        controllerHandler.handleSetMotionEventState(controllerNumber, motionType, reportRateHz);
    }

    @Override
    public void setControllerLED(short controllerNumber, byte r, byte g, byte b) {
        controllerHandler.handleSetControllerLED(controllerNumber, r, g, b);
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (!surfaceCreated) {
            throw new IllegalStateException("Surface changed before creation!");
        }

        LimeLog.info("surfaceChanged-->"+width+" x "+height + "----"+displayWidth+" x "+displayHeight);

        panZoomHandler.handleSurfaceChange();

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!isInPictureInPictureMode()) {
                updatePipAutoEnter();
            }
        }
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        float desiredFrameRate;

        surfaceCreated = true;

        // Android will pick the lowest matching refresh rate for a given frame rate value, so we want
        // to report the true FPS value if refresh rate reduction is enabled. We also report the true
        // FPS value if there's no suitable matching refresh rate. In that case, Android could try to
        // select a lower refresh rate that avoids uneven pull-down (ex: 30 Hz for a 60 FPS stream on
        // a display that maxes out at 50 Hz).
        if (mayReduceRefreshRate() || desiredRefreshRate < prefConfig.fps) {
            desiredFrameRate = prefConfig.fps;
        }
        else {
            // Otherwise, we will pretend that our frame rate matches the refresh rate we picked in
            // prepareDisplayForRendering(). This will usually be the highest refresh rate that our
            // frame rate evenly divides into, which ensures the lowest possible display latency.
            desiredFrameRate = desiredRefreshRate;
        }

        if (pocketFrameGen || pocketLsfg) {
            desiredFrameRate = Math.max(desiredFrameRate, pocketMaxRefreshRate());
        }

        // Tell the OS about our frame rate to allow it to adapt the display refresh rate appropriately
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // We want to change frame rate even if it's not seamless, since prepareDisplayForRendering()
            // will not set the display mode on S+ if it only differs by the refresh rate. It depends
            // on us to trigger the frame rate switch here.
            holder.getSurface().setFrameRate(desiredFrameRate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE,
                    Surface.CHANGE_FRAME_RATE_ALWAYS);
        }
        else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            holder.getSurface().setFrameRate(desiredFrameRate,
                    Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
        }
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        if (!surfaceCreated) {
            throw new IllegalStateException("Surface destroyed before creation!");
        }

        if (attemptedConnection) {
            // Let the decoder know immediately that the surface is gone
            decoderRenderer.prepareForStop();

            if (connected) {
                stopConnection();
            }
        }
    }

    @Override
    public void mouseMove(int deltaX, int deltaY) {
        conn.sendMouseMove((short) deltaX, (short) deltaY);
    }

    @Override
    public void mouseButtonEvent(int buttonId, boolean down) {
        byte buttonIndex;

        switch (buttonId)
        {
            case EvdevListener.BUTTON_LEFT:
                buttonIndex = MouseButtonPacket.BUTTON_LEFT;
                break;
            case EvdevListener.BUTTON_MIDDLE:
                buttonIndex = MouseButtonPacket.BUTTON_MIDDLE;
                break;
            case EvdevListener.BUTTON_RIGHT:
                buttonIndex = MouseButtonPacket.BUTTON_RIGHT;
                break;
            case EvdevListener.BUTTON_X1:
                buttonIndex = MouseButtonPacket.BUTTON_X1;
                break;
            case EvdevListener.BUTTON_X2:
                buttonIndex = MouseButtonPacket.BUTTON_X2;
                break;
            default:
                LimeLog.warning("Unhandled button: "+buttonId);
                return;
        }

        if (down) {
            conn.sendMouseButtonDown(buttonIndex);
        }
        else {
            conn.sendMouseButtonUp(buttonIndex);
        }
    }

    @Override
    public void mouseVScroll(byte amount) {
        conn.sendMouseScroll(amount);
    }

    @Override
    public void mouseHScroll(byte amount) {
        conn.sendMouseHScroll(amount);
    }

    @Override
    public void keyboardEvent(boolean buttonDown, short keyCode) {
        short keyMap = keyboardTranslator.translate(keyCode, 0, -1);
        if (keyMap != 0) {
            // handleSpecialKeys() takes the Android keycode
            if (handleSpecialKeys(keyCode, buttonDown)) {
                return;
            }

            if (buttonDown) {
                conn.sendKeyboardInput(keyMap, KeyboardPacket.KEY_DOWN, getModifierState(), (byte)0);
            }
            else {
                conn.sendKeyboardInput(keyMap, KeyboardPacket.KEY_UP, getModifierState(), (byte)0);
            }
        }
    }

    @Override
    public void onSystemUiVisibilityChange(int visibility) {
        // Don't do anything if we're not connected
        if (!connected) {
            return;
        }

        // This flag is set for all devices
        if ((visibility & View.SYSTEM_UI_FLAG_FULLSCREEN) == 0) {
            hideSystemUi(2000);
        }
        else if ((visibility & View.SYSTEM_UI_FLAG_HIDE_NAVIGATION) == 0) {
            hideSystemUi(2000);
        }
    }

    @Override
    public void onPerfUpdate(final String text) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if(prefConfig.enablePerfOverlayLite){
                    performanceOverlayLite.setText(text);
                }else{
                    performanceOverlayBig.setText(text);
                }
            }
        });
    }

    @Override
    public void onUsbPermissionPromptStarting() {
        // Disable PiP auto-enter while the USB permission prompt is on-screen. This prevents
        // us from entering PiP while the user is interacting with the OS permission dialog.
        suppressPipRefCount++;
        updatePipAutoEnter();
    }

    @Override
    public void onUsbPermissionPromptCompleted() {
        suppressPipRefCount--;
        updatePipAutoEnter();
    }

    @Override
    public boolean onKey(View view, int keyCode, KeyEvent keyEvent) {
        switch (keyEvent.getAction()) {
            case KeyEvent.ACTION_DOWN:
                return handleKeyDown(keyEvent);
            case KeyEvent.ACTION_UP:
                return handleKeyUp(keyEvent);
            case KeyEvent.ACTION_MULTIPLE:
                return handleKeyMultiple(keyEvent);
            default:
                return false;
        }
    }

    @Override
    public void onBackPressed() {
        if(prefConfig.enableBackMenu){
            showGameMenu(null);
            return;
        }
        super.onBackPressed();
    }

    public void sendExecServerCmd(int cmdId) {
        conn.sendExecServerCmd(cmdId);
    }

    public ArrayList<String> getServerCmds() {
        return serverCommands;
    }

    public boolean isZoomModeEnabled() {
        return isPanZoomMode;
    }
    public void toggleZoomMode() {
        this.isPanZoomMode = !this.isPanZoomMode;
        if (this.isPanZoomMode) {
            Toast.makeText(this, getString(R.string.pan_zoom_mode_enabled), Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, getString(R.string.pan_zoom_mode_disabled), Toast.LENGTH_SHORT).show();
        }
        updateZoomButtonAppearance();

        if (ExternalDisplayControlActivity.instance != null) {
            ExternalDisplayControlActivity.instance.toggleZoomMode(false);
        }
    }

    public void rotateScreen() {
        if (currentOrientation == Configuration.ORIENTATION_LANDSCAPE) {
            currentOrientation = Configuration.ORIENTATION_PORTRAIT;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT);
        } else {
            currentOrientation = Configuration.ORIENTATION_LANDSCAPE;
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_USER_LANDSCAPE);
        }
    }

    /**
     * Initializes and applies the appropriate mouse mode based on user preferences
     * and whether the app is running in secondary display mode (such as Samsung DeX).
     *
     * Behavior:
     * - If the app is in secondary display mode:
     *   - Applies the user's saved mouse mode if it's one of the supported modes:
     *     "Trackpad Natural", "Trackpad Gaming", or "Disabled".
     *   - Otherwise, defaults to applying the "Trackpad Natural" mode.
     *
     * - If the app is not in secondary display mode:
     *   - Applies the user's saved mouse mode as is.
     *
     * This ensures the correct input mode is applied depending on the environment,
     * improving compatibility with desktop-like multi-display modes.
     */
    private void initMouseMode() {
        String[] mouseModes = getResources().getStringArray(R.array.mouse_mode_names);

        String savedMouseModeIndexStr = ProfilesManager.getInstance()
                .getOverlayingSharedPreferences(this)
                .getString("mouse_mode_list", "0");

        int savedMouseModeIndex;
        try {
            savedMouseModeIndex = Integer.parseInt(savedMouseModeIndexStr);
        } catch (NumberFormatException e) {
            savedMouseModeIndex = 0;
        }

        String savedMouseModeString = (savedMouseModeIndex >= 0 && savedMouseModeIndex < mouseModes.length)
                ? mouseModes[savedMouseModeIndex]
                : null;

        String natural = getString(R.string.mouse_mode_track_pad_natural);
        String gaming = getString(R.string.mouse_mode_track_pad_gaming);
        String disabled = getString(R.string.mouse_mode_disabled);

        int naturalIndex = 2; //fallback natural mode for secondary screen
        for (int i = 0; i < mouseModes.length; i++) {
            if (mouseModes[i].equals(natural)) {
                naturalIndex = i;
                break;
            }
        }
        // We only want to temporary override the mouse mode to work with external, but not store it
        if (isOnExternalDisplay()) {
            if (savedMouseModeString != null &&
                    (savedMouseModeString.equals(natural) ||
                            savedMouseModeString.equals(gaming) ||
                            savedMouseModeString.equals(disabled))) {
                applyMouseMode(savedMouseModeIndex);
            } else {
                applyMouseMode(naturalIndex);
            }
        } else {
            applyMouseMode(savedMouseModeIndex);
        }
    }

    /**
     * Displays a dialog allowing the user to select a mouse input mode.
     *
     * Behavior:
     * - On regular displays, all available mouse modes are shown.
     * - On secondary displays (e.g. Samsung DeX), only a limited set of modes are allowed:
     *   "Trackpad Natural", "Trackpad Gaming", and "Disabled".
     * - An additional option to toggle the local mouse cursor is always included.
     *
     * When the user selects a mode:
     * - If it's the toggle option, the local mouse cursor mode is toggled.
     * - Otherwise, the selected mode is applied and saved to shared preferences.
     *
     * @param context The context to use to decide where to show the dialog.
     */
    public void selectMouseMode(Context context){
        String[] allModes = getResources().getStringArray(R.array.mouse_mode_names);

        Set<String> allowedLabels = new HashSet<>(Arrays.asList(
                getString(R.string.mouse_mode_track_pad_natural),
                getString(R.string.mouse_mode_track_pad_gaming),
                getString(R.string.mouse_mode_disabled)
        ));

        List<MouseModeOption> options = new ArrayList<>();

        for (int i = 0; i < allModes.length; i++) {
            String label = allModes[i];
            boolean isAllowed = !isOnExternalDisplay() || allowedLabels.contains(label);
            if (isAllowed) {
                options.add(new MouseModeOption(i, label));
            }
        }

        options.add(new MouseModeOption(-1, getString(R.string.toggle_local_mouse_cursor)));

        String[] labels = new String[options.size()];
        for (int i = 0; i < options.size(); i++) {
            labels[i] = options.get(i).label;
        }
        final MouseModeOption[] optionArray = options.toArray(new MouseModeOption[0]);

        new AlertDialog.Builder(context)
                .setTitle(getString(R.string.game_menu_select_mouse_mode))
                .setItems(labels, (dialog, which) -> {
                    dialog.dismiss();
                    MouseModeOption selected = optionArray[which];
                    if (selected.index == -1) {
                        toggleMouseLocalCursor();
                    } else {
                        applyMouseMode(selected.index);
                        if (prefConfig.rememberMouseMode) {
                            ProfilesManager.getInstance().getOverlayingSharedPreferences(this)
                                    .edit()
                                    .putString("mouse_mode_list", String.valueOf(selected.index))
                                    .apply();
                        }
                    }
                })
                .create()
                .show();
    }

    //本地鼠标光标切换
    private void toggleMouseLocalCursor(){
        if (!grabbedInput) {
            inputCaptureProvider.enableCapture();
            grabbedInput = true;
        }
        cursorVisible = !cursorVisible;
        if (cursorVisible) {
            inputCaptureProvider.showCursor();
        } else {
            inputCaptureProvider.hideCursor();
        }
    }

    private void applyMouseMode(int mode) {
        switch (mode) {
            case 0: // Multi-touch
                prefConfig.enableMultiTouchScreen = true;
                prefConfig.touchscreenTrackpad = false;
                break;
            case 1: // Normal mouse
            case 5: // Normal mouse with swapped buttons
                prefConfig.enableMultiTouchScreen = false;
                prefConfig.touchscreenTrackpad = false;
                break;
            case 2: // Trackpad (natural)
            case 3: // Trackpad (gaming)
                prefConfig.enableMultiTouchScreen = false;
                prefConfig.touchscreenTrackpad = true;
                break;
            case 4: // Touch mouse disabled
                break;
            default:
                break;
        }

        //Initialize touch contexts
        for (int i = 0; i < touchContextMap.length; i++) {
            if (touchContextMap[i] != null) touchContextMap[i].cancelTouch();
            if (mode == 4) {
                // Touch mouse disabled
                touchContextMap[i] = null;
            } else if (!prefConfig.touchscreenTrackpad) {
                touchContextMap[i] = new AbsoluteTouchContext(conn, i, streamContainer, mode == 5);
            } else if (mode == 3) {
                touchContextMap[i] = new RelativeTouchContext(conn, i, REFERENCE_HORIZ_RES, REFERENCE_VERT_RES, streamContainer, prefConfig);
            } else {
                touchContextMap[i] = new TrackpadContext(conn, i);
            }
        }

        // Always exit zoom mode if mouse mode has changed
        isPanZoomMode = false;
        updateZoomButtonAppearance();
    }

    public void toggleHUD() {
        prefConfig.enablePerfOverlay = !prefConfig.enablePerfOverlay;
        if (com.limelight.pocket.PocketPrefs.modernHud(this)) {
            performanceOverlayView.setVisibility(prefConfig.enablePerfOverlay ? View.VISIBLE : View.GONE);
            if (prefConfig.enablePerfOverlay) {
                pocketShowHud();
            }
            return;
        }
        if (prefConfig.enablePerfOverlay) {
            performanceOverlayView.setVisibility(View.VISIBLE);
            if(prefConfig.enablePerfOverlayLite){
                performanceOverlayLite.setVisibility(View.VISIBLE);
            }else{
                performanceOverlayBig.setVisibility(View.VISIBLE);
            }
        } else {
            performanceOverlayView.setVisibility(View.GONE);
        }
    }

    //切换触控灵敏度开关
    public void switchTouchSensitivity(){
        prefConfig.enableTouchSensitivity = !prefConfig.enableTouchSensitivity;
    }

    public void disconnect() {
        if (prefConfig.smartClipboardSync) {
            getClipboard(-1);
        }
        finish();
    }

    public void quit() {
        Context context;
        if (isOnExternalDisplay() && ExternalDisplayControlActivity.instance != null) {
            context = ExternalDisplayControlActivity.instance;
        } else {
            context = this;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(R.string.game_dialog_title_quit_confirm);
        builder.setMessage(R.string.game_dialog_message_quit_confirm);

        builder.setPositiveButton(getString(R.string.yes), (dialog, which) -> {
            quitOnStop = true;
            dialog.dismiss();
            finish();
        });

        builder.setNegativeButton(getString(R.string.no), (dialog, which) -> dialog.dismiss());

        AlertDialog dialog = builder.create();
        dialog.show();
    }

    @Override
    public void showGameMenu(GameInputDevice device) {
        if(isOnExternalDisplay()) {
            ExternalDisplayControlActivity.toggleGameMenu();
        } else {
            openStreamMenu();
        }
    }

    public void hideGameMenu() {
        if (gameMenuCallbacks != null) {
            gameMenuCallbacks.hideMenu();
        }
    }

    private void updateFloatingButtonVisibility(boolean show) {
        floatingMenuButton.setVisibility(show ? View.VISIBLE : View.GONE);
    }

    public void toggleFloatingButtonVisibility() {
        if (floatingMenuButton != null) {
            updateFloatingButtonVisibility(floatingMenuButton.getVisibility() == View.GONE);
        }
    }


    // 设置surfaceView的圆角 setSurfaceviewCorner(UiHelper.dpToPx(this,24));
    private void setSurfaceviewCorner(final float radius) {

        streamContainer.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                Rect rect = new Rect();
                view.getGlobalVisibleRect(rect);
                int leftMargin = 0;
                int topMargin = 0;
                Rect selfRect = new Rect(leftMargin, topMargin, rect.right - rect.left - leftMargin, rect.bottom - rect.top - topMargin);
                outline.setRoundRect(selfRect, radius);
            }
        });
        streamContainer.setClipToOutline(true);
    }

    @Override
    public boolean handleCommitText(CharSequence text) {
        if (!prefConfig.enableCommitText || conn == null) {
            return false;
        }
        enqueueCommitText(text.toString());
        return true;
    }

    @Override
    public boolean handleDeleteSurroundingText(int beforeLength, int afterLength) {
        if (!prefConfig.enableCommitText || conn == null) {
            return false;
        }
        // Send backspace events for deleted preceding characters
        if (beforeLength > 0) {
            short backspaceCode = keyboardTranslator.translate(KeyEvent.KEYCODE_DEL, 0, -1);
            for (int i = 0; i < beforeLength; i++) {
                conn.sendKeyboardInput(backspaceCode, com.limelight.nvstream.input.KeyboardPacket.KEY_DOWN, (byte)0, (byte)0);
                conn.sendKeyboardInput(backspaceCode, com.limelight.nvstream.input.KeyboardPacket.KEY_UP, (byte)0, (byte)0);
            }
        }
        return true;
    }

    private void enqueueCommitText(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
        int offset = 0;
        while (offset < utf8.length) {
            int end = Math.min(offset + UTF8_CHUNK_SIZE, utf8.length);
            // Ensure we don't cut inside a multi-byte sequence
            while (end < utf8.length && (utf8[end] & 0xC0) == 0x80) {
                end--; // step back until we are at start of code point
            }
            String chunk = new String(utf8, offset, end - offset, StandardCharsets.UTF_8);
            commitTextQueue.add(chunk);
            offset = end;
        }
        // Kick off flushing if not already scheduled
        if (commitTextQueue.size() == 1) {
            commitTextHandler.post(flushCommitTextQueue);
        }
    }

    /** Helper ricorsivo per trovare la prima SurfaceView nel layout corrente */
    private SurfaceView findFirstSurfaceViewFrom(View v) {
        if (v instanceof SurfaceView) return (SurfaceView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                SurfaceView found = findFirstSurfaceViewFrom(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

}
package kr.mallo.ai;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.drawable.Icon;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.view.ContextThemeWrapper;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.widget.Toast;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps the edge line on screen.
 *
 * It runs as a "microphone" foreground service because Android only lets an app that is not on screen
 * use the microphone if such a service was started while the app was open. That is also why the app has
 * to be opened once after the phone restarts.
 */
public final class EdgeService extends Service implements HandleView.Touch, TalkOverlay.Host,
        SharedPreferences.OnSharedPreferenceChangeListener {

    private static final String TAG = "MalloAI";
    private static final String CHANNEL = "edge";
    private static final String TURN_OFF = "kr.mallo.ai.OFF";
    private static final int NOTE = 1;
    private static final int NOTE_WAKE = 2;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private Prefs prefs;
    private Context windowContext;
    private WindowManager wm;
    private HandleView handle;
    private WindowManager.LayoutParams handleParams;
    TalkOverlay talk;

    private float downX, downY, lastX;

    static void start(Context c) {
        c.startForegroundService(new Intent(c, EdgeService.class));
    }

    static void stop(Context c) {
        c.stopService(new Intent(c, EdgeService.class));
    }

    @Override public void onCreate() {
        super.onCreate();
        prefs = new Prefs(this);
        prefs.store.registerOnSharedPreferenceChangeListener(this);

        NotificationChannel channel = new NotificationChannel(
            CHANNEL, getString(R.string.noti_channel), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);

        IntentFilter away = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        away.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);   // Home and Recents
        IntentFilter apps = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        apps.addAction(Intent.ACTION_PACKAGE_REMOVED);
        apps.addAction(Intent.ACTION_PACKAGE_REPLACED);
        apps.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(wentAway, away, RECEIVER_NOT_EXPORTED);
            registerReceiver(appsChanged, apps, RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(wentAway, away);
            registerReceiver(appsChanged, apps);
        }
        setUpWindows();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && TURN_OFF.equals(intent.getAction())) {
            prefs.setEnabled(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null) {
            goForeground();
        } else {
            // Android restarted us after freeing memory. It asks for something visible first.
            main.postDelayed(this::goForeground, 600);
        }
        return START_STICKY;
    }

    private void goForeground() {
        PendingIntent open = PendingIntent.getActivity(this, 0,
            new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent off = PendingIntent.getService(this, 1,
            new Intent(this, EdgeService.class).setAction(TURN_OFF), PendingIntent.FLAG_IMMUTABLE);
        Notification note = new Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(getString(R.string.noti_title))
            .setContentText(getString(R.string.noti_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setShowWhen(false)
            .addAction(new Notification.Action.Builder(
                Icon.createWithResource(this, R.drawable.ic_stat), getString(R.string.noti_off), off).build())
            .build();
        NotificationManager nm = getSystemService(NotificationManager.class);
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                startForeground(NOTE, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTE, note);
            }
            nm.cancel(NOTE_WAKE);
        } catch (RuntimeException e) {
            // Not allowed from the background. Offer a tap that brings everything back.
            Log.w(TAG, "cannot listen from the background", e);
            nm.notify(NOTE_WAKE, new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle(getString(R.string.noti_wake_title))
                .setContentText(getString(R.string.noti_wake_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build());
            stopSelf();
        }
    }

    // ---- Windows ---------------------------------------------------------------------------

    private void setUpWindows() {
        Context c = this;
        if (Build.VERSION.SDK_INT >= 30) {
            Display display = getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY);
            c = createDisplayContext(display)
                .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null);
        }
        windowContext = new ContextThemeWrapper(c, R.style.App);
        wm = windowContext.getSystemService(WindowManager.class);
        talk = new TalkOverlay(windowContext, this);
        loadApps();

        handle = new HandleView(windowContext, this);
        float d = getResources().getDisplayMetrics().density;
        handleParams = new WindowManager.LayoutParams(
            Math.round(HandleView.WIDTH * d), Math.round(HandleView.HEIGHT * d),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT);
        handleParams.setTitle("MalloEdge");
        TalkOverlay.coverWholeScreen(handleParams);
        positionHandle();
        try {
            wm.addView(handle, handleParams);
        } catch (RuntimeException e) {   // "display over other apps" is off
            Log.w(TAG, "edge line refused", e);
            handle = null;
        }
    }

    private void takeDownWindows() {
        if (talk != null) talk.remove();
        if (handle != null) {
            try {
                wm.removeViewImmediate(handle);
            } catch (RuntimeException e) {
                Log.w(TAG, "edge line already gone", e);
            }
            handle = null;
        }
    }

    private void positionHandle() {
        float d = getResources().getDisplayMetrics().density;
        int screen, top, bottom, backSwipe;
        boolean left = prefs.left();
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics m = wm.getMaximumWindowMetrics();
            screen = m.getBounds().height();
            Insets bars = m.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            top = bars.top;
            bottom = bars.bottom;
            Insets swipe = m.getWindowInsets().getInsets(WindowInsets.Type.systemGestures());
            backSwipe = left ? swipe.left : swipe.right;
        } else {
            Point p = new Point();
            wm.getDefaultDisplay().getRealSize(p);
            screen = p.y;
            top = bottom = Math.round(24 * d);
            backSwipe = Math.round(24 * d);
        }
        int half = handleParams.height / 2;
        int lowest = screen - bottom - Math.round(8 * d) - handleParams.height;
        handleParams.gravity = Gravity.TOP | (left ? Gravity.LEFT : Gravity.RIGHT);
        handleParams.y = Math.max(top + Math.round(8 * d),
            Math.min(lowest, Math.round(prefs.height() * screen) - half));
        // "A little further in": just past the strip where Android listens for its back swipe.
        handleParams.x = prefs.inset() ? Math.max(backSwipe, Math.round(16 * d)) + Math.round(2 * d) : 0;
        handle.setLeft(left);
    }

    private void moveHandle() {
        if (handle == null) return;
        positionHandle();
        try {
            wm.updateViewLayout(handle, handleParams);
        } catch (RuntimeException e) {
            Log.w(TAG, "edge line not on screen", e);
        }
    }

    /** Rotation, folding, font or display size changes: measure again. */
    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        takeDownWindows();
        setUpWindows();
    }

    private void loadApps() {
        TalkOverlay forWindow = talk;
        io.execute(() -> {
            List<Target> apps = Targets.chosen(this, prefs);
            main.post(() -> forWindow.setTargets(apps));
        });
    }

    // ---- Edge line -------------------------------------------------------------------------

    @Override public void press(float x, float y) {
        downX = lastX = x;
        downY = y;
        talk.press(prefs.left(), x, y);
    }

    @Override public void move(float x, float y) {
        lastX = x;
        talk.move(x, y);
    }

    @Override public void lift(float x, float y) {
        talk.lift(x, y);
    }

    @Override public void stolen() {
        boolean wasTalking = talk.mode() == TalkOverlay.Mode.HOLD;
        talk.interrupt();
        float inward = prefs.left() ? lastX - downX : downX - lastX;
        float d = getResources().getDisplayMetrics().density;
        if (wasTalking && inward > 6 * d && !prefs.inset()) {
            prefs.setInset(true);
            Toast.makeText(this, R.string.inset_auto, Toast.LENGTH_LONG).show();
        }
    }

    @Override public void talkShown(boolean shown) {
        if (handle != null) handle.setHidden(shown);
    }

    @Override public void place(boolean left, float height) {
        prefs.setPlace(left, height);
        moveHandle();
    }

    @Override public void onSharedPreferenceChanged(SharedPreferences store, String key) {
        if (Prefs.INSET.equals(key)) moveHandle();
        if (Prefs.TARGETS.equals(key)) loadApps();
    }

    private final BroadcastReceiver wentAway = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            talk.interrupt();
        }
    };

    private final BroadcastReceiver appsChanged = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            loadApps();
        }
    };

    @Override public void onDestroy() {
        main.removeCallbacksAndMessages(null);
        prefs.store.unregisterOnSharedPreferenceChangeListener(this);
        unregisterReceiver(wentAway);
        unregisterReceiver(appsChanged);
        takeDownWindows();
        io.shutdown();
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}

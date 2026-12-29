package kr.mallo.ai;

import static org.robolectric.Shadows.shadowOf;

import android.app.Application;
import android.content.ComponentName;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Looper;
import android.os.SystemClock;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowPackageManager;
import org.robolectric.shadows.ShadowSettings;
import org.robolectric.shadows.ShadowSpeechRecognizer;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;

/** A pretend phone: installs AI apps and a recognizer, moves a finger, passes time, takes pictures. */
final class Phone {
    static final String GOOGLE = "com.google.android.googlequicksearchbox";
    final Application app = RuntimeEnvironment.getApplication();
    final ShadowPackageManager packages = shadowOf(app.getPackageManager());

    Phone allowEverything() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO,
            android.Manifest.permission.POST_NOTIFICATIONS);
        ShadowSettings.setCanDrawOverlays(true);
        return this;
    }

    Phone installAi(String pkg, String label, int colour, String letter, boolean takesPictures) {
        PackageInfo p = new PackageInfo();
        p.packageName = pkg;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = pkg;
        p.applicationInfo.nonLocalizedLabel = label;
        p.applicationInfo.flags |= ApplicationInfo.FLAG_INSTALLED;
        ActivityInfo a = new ActivityInfo();
        a.packageName = pkg;
        a.name = pkg + ".Share";
        a.exported = true;
        a.applicationInfo = p.applicationInfo;
        packages.installPackage(p);
        packages.addOrUpdateActivity(a);
        packages.setApplicationIcon(pkg, icon(colour, letter));
        ComponentName share = new ComponentName(pkg, a.name);
        try {
            packages.addIntentFilterForActivity(share, filter(Intent.ACTION_SEND, "text/plain"));
            if (takesPictures) packages.addIntentFilterForActivity(share, filter(Intent.ACTION_SEND, "image/*"));
            IntentFilter launcher = new IntentFilter(Intent.ACTION_MAIN);
            launcher.addCategory(Intent.CATEGORY_LAUNCHER);
            launcher.addCategory(Intent.CATEGORY_INFO);
            packages.addIntentFilterForActivity(share, launcher);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return this;
    }

    private static IntentFilter filter(String action, String mime) throws IntentFilter.MalformedMimeTypeException {
        IntentFilter f = new IntentFilter(action, mime);
        f.addCategory(Intent.CATEGORY_DEFAULT);
        return f;
    }

    Phone installRecognizer(String pkg, String cls, boolean hasMicrophone) {
        PackageInfo p = new PackageInfo();
        p.packageName = pkg;
        p.applicationInfo = new ApplicationInfo();
        p.applicationInfo.packageName = pkg;
        ServiceInfo s = new ServiceInfo();
        s.packageName = pkg;
        s.name = cls;
        s.exported = true;
        s.applicationInfo = p.applicationInfo;
        p.requestedPermissions = new String[] {android.Manifest.permission.RECORD_AUDIO};
        p.requestedPermissionsFlags = new int[] {hasMicrophone ? PackageInfo.REQUESTED_PERMISSION_GRANTED : 0};
        packages.installPackage(p);
        packages.addOrUpdateService(s);
        try {
            packages.addIntentFilterForService(new ComponentName(pkg, cls),
                new IntentFilter(RecognitionService.SERVICE_INTERFACE));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        return this;
    }

    static Drawable icon(int colour, String letter) {
        Bitmap b = Bitmap.createBitmap(216, 216, Bitmap.Config.ARGB_8888);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(colour == 0xFFFFFFFF ? 0xFF1B66D6 : 0xFFFFFFFF);
        paint.setTextSize(92);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        new Canvas(b).drawText(letter, 108, 141, paint);
        return new AdaptiveIconDrawable(new ColorDrawable(colour),
            new BitmapDrawable(RuntimeEnvironment.getApplication().getResources(), b));
    }

    // ---- Time ------------------------------------------------------------------------------

    static void pass(int ms) {
        for (int t = 0; t < ms; t += 16) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16));
    }

    /** Background work (loading app icons) runs on a real thread; wait for it and deliver its result. */
    static void settle() {
        for (int i = 0; i < 20; i++) {
            try {
                Thread.sleep(10);
            } catch (InterruptedException e) {
                throw new AssertionError(e);
            }
            shadowOf(Looper.getMainLooper()).idle();
        }
    }

    // ---- Finger ----------------------------------------------------------------------------

    private static long down;

    static void touch(View v, int action, float x, float y) {
        long now = SystemClock.uptimeMillis();
        if (action == MotionEvent.ACTION_DOWN) down = now;
        MotionEvent e = MotionEvent.obtain(down, now, action, x, y, 0);
        v.dispatchTouchEvent(e);
        e.recycle();
        shadowOf(Looper.getMainLooper()).idle();
    }

    // ---- Voice -----------------------------------------------------------------------------

    static ShadowSpeechRecognizer recognizer() {
        SpeechRecognizer r = ShadowSpeechRecognizer.getLatestSpeechRecognizer();
        return r == null ? null : shadowOf(r);
    }

    static Bundle words(String s) {
        Bundle b = new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Arrays.asList(s)));
        return b;
    }

    // ---- Pictures --------------------------------------------------------------------------

    static Bitmap picture(View v, int w, int h) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    static void save(Bitmap b, String name) {
        String dir = System.getProperty("shots");
        if (dir == null) return;
        try (FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"))) {
            b.compress(Bitmap.CompressFormat.PNG, 100, out);
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
    }

    /** Uses a font with the measurements of the Galaxy system font when one is supplied. */
    static void galaxyFont(View v) {
        String dir = System.getProperty("fonts");
        if (dir == null) return;
        if (v instanceof TextView) {
            TextView t = (TextView) v;
            boolean bold = t.getTypeface() != null && t.getTypeface().isBold();
            t.setTypeface(Typeface.createFromFile(new File(dir, bold ? "Sim-Bold.otf" : "Sim-Regular.otf")));
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) galaxyFont(g.getChildAt(i));
        }
    }
}

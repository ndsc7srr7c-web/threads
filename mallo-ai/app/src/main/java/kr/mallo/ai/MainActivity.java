package kr.mallo.ai;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** The settings screen: permissions, the edge button, how it works, and which apps to send to. */
public final class MainActivity extends Activity {
    private static final int ASK_MIC = 1;
    private static final int ASK_NOTI = 2;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private Prefs prefs;
    private TextView mic, overlay, noti;
    private View restricted;
    private Switch edge, inset;
    private LinearLayout chosenBox, othersBox;
    private boolean filling;

    private List<Target> apps = new ArrayList<>();

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = new Prefs(this);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        setContentView(R.layout.main);
        View page = findViewById(R.id.page);
        int side = page.getPaddingLeft(), top = page.getPaddingTop(), bottom = page.getPaddingBottom();
        findViewById(R.id.scroll).setOnApplyWindowInsetsListener((v, w) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets i = w.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            } else {
                l = w.getSystemWindowInsetLeft(); t = w.getSystemWindowInsetTop();
                r = w.getSystemWindowInsetRight(); b = w.getSystemWindowInsetBottom();
            }
            page.setPadding(side + l, top + t, side + r, bottom + b);
            return w;
        });

        mic = findViewById(R.id.step_mic);
        overlay = findViewById(R.id.step_overlay);
        noti = findViewById(R.id.step_noti);
        restricted = findViewById(R.id.restricted);
        edge = findViewById(R.id.sw_edge);
        inset = findViewById(R.id.sw_inset);
        chosenBox = findViewById(R.id.chosen);
        othersBox = findViewById(R.id.others);

        mic.setOnClickListener(v -> askMic());
        overlay.setOnClickListener(v -> askOverlay());
        noti.setOnClickListener(v -> askNoti());
        findViewById(R.id.restricted_open).setOnClickListener(v -> openAppInfo());
        edge.setOnCheckedChangeListener((v, on) -> {
            if (!filling) switchEdge(on);
        });
        inset.setOnCheckedChangeListener((v, on) -> {
            if (!filling) prefs.setInset(on);
        });
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
        // Restarting the phone or Android's battery saver stops the line; opening the app brings it back.
        if (prefs.enabled() && ready()) EdgeService.start(this);
        io.execute(() -> {
            List<Target> found = Targets.all(this);
            if (prefs.targets() == null) prefs.setTargets(Targets.defaults(found));
            runOnUiThread(() -> {
                apps = found;
                fillApps();
            });
        });
    }

    @Override protected void onDestroy() {
        io.shutdown();
        super.onDestroy();
    }

    private void refresh() {
        step(mic, R.string.p_mic, hasMic());
        step(overlay, R.string.p_overlay, hasOverlay());
        step(noti, R.string.p_noti, hasNoti());
        restricted.setVisibility(!hasOverlay() && Build.VERSION.SDK_INT >= 33 ? View.VISIBLE : View.GONE);
        filling = true;
        edge.setChecked(prefs.enabled() && ready());
        inset.setChecked(prefs.inset());
        filling = false;
    }

    private void step(TextView v, int text, boolean ok) {
        v.setText(getString(text, getString(ok ? R.string.p_ok : R.string.p_ask)));
        v.setTextColor(getColor(ok ? R.color.text : R.color.action));
        v.setClickable(!ok);
    }

    private void switchEdge(boolean on) {
        if (on && !ready()) {
            filling = true;
            edge.setChecked(false);
            filling = false;
            Toast.makeText(this, R.string.need_ready, Toast.LENGTH_LONG).show();
            return;
        }
        prefs.setEnabled(on);
        if (on) EdgeService.start(this);
        else EdgeService.stop(this);
    }

    // ---- Permissions -----------------------------------------------------------------------

    private boolean ready() {
        return hasMic() && hasOverlay();
    }

    private boolean hasMic() {
        return checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasOverlay() {
        return Settings.canDrawOverlays(this);
    }

    private boolean hasNoti() {
        return getSystemService(NotificationManager.class).areNotificationsEnabled();
    }

    private void askMic() {
        boolean refusedForGood = prefs.askedMic()
            && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
        if (refusedForGood) {
            openAppInfo();
            return;
        }
        prefs.setAskedMic();
        requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO}, ASK_MIC);
    }

    private void askOverlay() {
        Toast.makeText(this, R.string.overlay_pick, Toast.LENGTH_LONG).show();
        startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, self()));
    }

    private void askNoti() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                && !getPreferences(MODE_PRIVATE).getBoolean("asked_noti", false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("asked_noti", true).apply();
            requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, ASK_NOTI);
        } else {
            startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
    }

    private void openAppInfo() {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self()));
    }

    private Uri self() {
        return Uri.fromParts("package", getPackageName(), null);
    }

    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        super.onRequestPermissionsResult(code, names, results);
        refresh();
    }

    // ---- Apps ------------------------------------------------------------------------------

    private void fillApps() {
        Map<String, Target> byPackage = new LinkedHashMap<>();
        for (Target t : apps) byPackage.put(t.pkg, t);
        List<Target> chosen = new ArrayList<>();
        for (String pkg : order()) {
            Target t = byPackage.remove(pkg);
            if (t != null) chosen.add(t);
        }

        LayoutInflater inflater = getLayoutInflater();
        chosenBox.removeAllViews();
        for (int i = 0; i < chosen.size(); i++) {
            Target t = chosen.get(i);
            View row = row(inflater, chosenBox, t);
            Button up = row.findViewById(R.id.up);
            Button down = row.findViewById(R.id.down);
            Button act = row.findViewById(R.id.act);
            arrow(up, i > 0, R.string.cd_up, t, -1);
            arrow(down, i < chosen.size() - 1, R.string.cd_down, t, 1);
            act.setText(R.string.remove);
            act.setContentDescription(getString(R.string.cd_remove, t.label));
            act.setOnClickListener(v -> {
                List<String> next = shown();
                next.remove(t.pkg);
                save(next);
            });
        }
        if (chosen.isEmpty()) {
            TextView none = new TextView(this, null, 0, R.style.Caption);
            none.setText(R.string.none_yet);
            none.setPadding(0, chosenBox.getPaddingTop() + 24, 0, 0);
            chosenBox.addView(none);
        }

        othersBox.removeAllViews();
        for (Target t : byPackage.values()) {
            View row = row(inflater, othersBox, t);
            row.findViewById(R.id.up).setVisibility(View.GONE);
            row.findViewById(R.id.down).setVisibility(View.GONE);
            Button act = row.findViewById(R.id.act);
            act.setText(R.string.add);
            act.setContentDescription(getString(R.string.cd_add, t.label));
            act.setOnClickListener(v -> {
                List<String> next = shown();
                if (next.size() >= FanGeometry.MAX_APPS) {
                    Toast.makeText(this, R.string.full, Toast.LENGTH_SHORT).show();
                    return;
                }
                next.add(t.pkg);
                save(next);
            });
        }
    }

    private static View row(LayoutInflater inflater, ViewGroup box, Target t) {
        View row = inflater.inflate(R.layout.row_app, box, false);
        ((ImageView) row.findViewById(R.id.icon)).setImageDrawable(t.icon);
        ((TextView) row.findViewById(R.id.label)).setText(t.label);
        box.addView(row);
        return row;
    }

    private void arrow(Button b, boolean usable, int description, Target t, int by) {
        b.setEnabled(usable);
        b.setAlpha(usable ? 1f : 0.4f);
        b.setContentDescription(getString(description, t.label));
        b.setOnClickListener(v -> {
            List<String> next = shown();
            int from = next.indexOf(t.pkg);
            int to = from + by;
            if (from < 0 || to < 0 || to >= next.size()) return;
            Collections.swap(next, from, to);
            save(next);
        });
    }

    private List<String> order() {
        List<String> saved = prefs.targets();
        return saved == null ? new ArrayList<>() : saved;
    }

    /** The saved order without apps that are no longer installed, so arrows move what is on screen. */
    private List<String> shown() {
        List<String> out = new ArrayList<>();
        for (String pkg : order()) {
            for (Target t : apps) if (t.pkg.equals(pkg)) out.add(pkg);
        }
        return out;
    }

    private void save(List<String> next) {
        prefs.setTargets(next);
        fillApps();
    }
}

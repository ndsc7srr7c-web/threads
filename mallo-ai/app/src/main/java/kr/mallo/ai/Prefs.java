package kr.mallo.ai;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Everything the app remembers. */
final class Prefs {
    static final String ENABLED = "enabled";
    static final String INSET = "inset";
    static final String TARGETS = "targets";

    private static final String LEFT = "left";
    private static final String HEIGHT = "height";
    private static final String ASKED_MIC = "asked_mic";
    private static final float DEFAULT_HEIGHT = 0.56f;

    final SharedPreferences store;

    Prefs(Context c) {
        store = c.getSharedPreferences("mallo", Context.MODE_PRIVATE);
    }

    boolean enabled() { return store.getBoolean(ENABLED, false); }
    void setEnabled(boolean on) { store.edit().putBoolean(ENABLED, on).apply(); }

    boolean inset() { return store.getBoolean(INSET, false); }
    void setInset(boolean on) { store.edit().putBoolean(INSET, on).apply(); }

    boolean left() { return store.getBoolean(LEFT, false); }
    /** Height of the middle of the line, as a fraction of the screen. */
    float height() { return store.getFloat(HEIGHT, DEFAULT_HEIGHT); }
    void setPlace(boolean left, float height) {
        store.edit().putBoolean(LEFT, left).putFloat(HEIGHT, height).apply();
    }

    boolean askedMic() { return store.getBoolean(ASKED_MIC, false); }
    void setAskedMic() { store.edit().putBoolean(ASKED_MIC, true).apply(); }

    /** Package names in fan order, or null when nobody has chosen yet. */
    List<String> targets() {
        String s = store.getString(TARGETS, null);
        if (s == null) return null;
        return s.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(s.split("\n")));
    }
    void setTargets(List<String> packages) {
        store.edit().putString(TARGETS, TextUtils.join("\n", packages)).apply();
    }
}

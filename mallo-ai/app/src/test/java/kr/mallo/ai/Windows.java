package kr.mallo.ai;

import android.view.View;
import android.view.ViewGroup;

import java.util.List;

/** Finds the app's windows the way the window manager sees them. */
final class Windows {
    private Windows() {}

    @SuppressWarnings("unchecked")
    static List<View> all() {
        try {
            Class<?> g = Class.forName("android.view.WindowManagerGlobal");
            Object global = g.getMethod("getInstance").invoke(null);
            java.lang.reflect.Field views = g.getDeclaredField("mViews");
            views.setAccessible(true);
            return (List<View>) views.get(global);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static <T extends View> T find(Class<T> type) {
        for (View root : all()) {
            T hit = inside(root, type);
            if (hit != null) return hit;
        }
        return null;
    }

    static View rootOf(Class<? extends View> type) {
        for (View root : all()) if (inside(root, type) != null) return root;
        return null;
    }

    static <T extends View> T inside(View v, Class<T> type) {
        if (type.isInstance(v)) return type.cast(v);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                T hit = inside(g.getChildAt(i), type);
                if (hit != null) return hit;
            }
        }
        return null;
    }
}

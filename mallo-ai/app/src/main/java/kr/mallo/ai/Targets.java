package kr.mallo.ai;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.text.Collator;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds the apps text can be sent to and keeps the user's order. */
final class Targets {
    /**
     * AI apps to offer first, before the user has chosen. Matched against the app's name because
     * names are what people recognise and package names change more often.
     */
    private static final String[] KNOWN_AI = {
        "chatgpt", "claude", "gemini", "perplexity", "copilot", "grok", "meta ai", "muse",
        "deepseek", "뤼튼", "wrtn", "에이닷", "le chat", "mistral", "피클", "pickle", "genspark",
        "manus", "poe", "notebooklm", "kimi", "qwen",
    };

    private Targets() {}

    /** Every app that takes shared text, sorted by name. Slow: reads all labels and icons. */
    static List<Target> all(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, ComponentName> text = receivers(pm, "text/plain", c.getPackageName());
        Map<String, ComponentName> image = receivers(pm, "image/png", c.getPackageName());
        List<Target> out = new ArrayList<>();
        for (Map.Entry<String, ComponentName> e : text.entrySet()) {
            Target t = load(pm, e.getKey(), e.getValue(), image.get(e.getKey()));
            if (t != null) out.add(t);
        }
        Collator byName = Collator.getInstance(Locale.KOREAN);
        out.sort((a, b) -> byName.compare(a.label, b.label));
        return out;
    }

    /** The user's apps in fan order. Apps that have been uninstalled are left out. */
    static List<Target> chosen(Context c, Prefs prefs) {
        List<String> order = prefs.targets();
        if (order == null) {
            order = defaults(all(c));
            prefs.setTargets(order);
        }
        PackageManager pm = c.getPackageManager();
        Map<String, ComponentName> text = receivers(pm, "text/plain", c.getPackageName());
        Map<String, ComponentName> image = receivers(pm, "image/png", c.getPackageName());
        List<Target> out = new ArrayList<>();
        for (String pkg : order) {
            ComponentName screen = text.get(pkg);
            Target t = screen == null ? null : load(pm, pkg, screen, image.get(pkg));
            if (t != null && out.size() < FanGeometry.MAX_APPS) out.add(t);
        }
        return out;
    }

    static List<String> defaults(List<Target> installed) {
        List<String> out = new ArrayList<>();
        for (String name : KNOWN_AI) {
            for (Target t : installed) {
                if (out.size() == FanGeometry.MAX_APPS) return out;
                String label = t.label.toLowerCase(Locale.ROOT);
                // Whole-word match, so "Poem" is not mistaken for "Poe".
                boolean match = label.equals(name) || label.startsWith(name + " ");
                if (match && !out.contains(t.pkg)) out.add(t.pkg);
            }
        }
        return out;
    }

    /** Package to receiving screen. When an app has several, Android's own first choice is used. */
    private static Map<String, ComponentName> receivers(PackageManager pm, String mime, String self) {
        Map<String, ComponentName> out = new LinkedHashMap<>();
        Intent send = new Intent(Intent.ACTION_SEND).setType(mime);
        for (ResolveInfo r : pm.queryIntentActivities(send, PackageManager.MATCH_DEFAULT_ONLY)) {
            ActivityInfo a = r.activityInfo;
            if (a.packageName.equals(self) || !a.exported || a.permission != null) continue;
            out.putIfAbsent(a.packageName, new ComponentName(a.packageName, a.name));
        }
        return out;
    }

    private static Target load(PackageManager pm, String pkg, ComponentName text, ComponentName image) {
        try {
            android.content.pm.ApplicationInfo app = pm.getApplicationInfo(pkg, 0);
            return new Target(pkg, app.loadLabel(pm).toString().trim(), app.loadIcon(pm), text, image);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }
}

package kr.mallo.ai;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

/** An installed app that accepts shared text. */
final class Target {
    final String pkg;
    final String label;
    final Drawable icon;
    /** The screen of that app that receives text. */
    final ComponentName text;
    /** The screen that receives pictures, or null if it takes none. */
    final ComponentName image;

    Target(String pkg, String label, Drawable icon, ComponentName text, ComponentName image) {
        this.pkg = pkg;
        this.label = label;
        this.icon = icon;
        this.text = text;
        this.image = image;
    }
}

package kr.mallo.ai;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;

/**
 * The clipboard. {@link #kind} only asks what type is there, which does not show Android's
 * "pasted from clipboard" notice; the content itself is read by {@link #read} once the user
 * has switched it on and is sending.
 */
final class Clip {
    static final int NONE = 0;
    static final int TEXT = 1;
    static final int IMAGE = 2;

    /** Android refuses to pass messages near 1 MB between apps. */
    private static final int MAX_CHARS = 100_000;

    final String text;
    final Uri image;
    final String mime;

    private Clip(String text, Uri image, String mime) {
        this.text = text;
        this.image = image;
        this.mime = mime;
    }

    static int kind(Context c) {
        ClipboardManager cm = c.getSystemService(ClipboardManager.class);
        ClipDescription d = cm == null ? null : cm.getPrimaryClipDescription();
        if (d == null) return NONE;
        if (d.hasMimeType("image/*")) return IMAGE;
        return d.hasMimeType("text/*") ? TEXT : NONE;
    }

    static Clip read(Context c) {
        ClipboardManager cm = c.getSystemService(ClipboardManager.class);
        ClipData data = cm == null ? null : cm.getPrimaryClip();
        if (data == null || data.getItemCount() == 0) return null;
        ClipData.Item item = data.getItemAt(0);
        if (data.getDescription().hasMimeType("image/*") && item.getUri() != null) {
            String[] types = data.getDescription().filterMimeTypes("image/*");
            return new Clip(null, item.getUri(), types == null ? "image/png" : types[0]);
        }
        CharSequence s = item.coerceToText(c);
        if (s == null || s.toString().trim().isEmpty()) return null;
        String text = s.length() > MAX_CHARS ? s.subSequence(0, MAX_CHARS).toString() : s.toString();
        return new Clip(text, null, null);
    }
}

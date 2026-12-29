package kr.mallo.ai;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;
import android.widget.Toast;

import java.io.IOException;
import java.util.UUID;

/** Opens the chosen app with the text already in its message box. Pressing send stays with the user. */
final class Sender {
    private static final String TAG = "MalloAI";

    private Sender() {}

    static boolean send(Context c, Target t, String spoken, Clip clip) {
        String text = spoken.trim();
        if (clip != null && clip.text != null) {
            text = text.isEmpty() ? clip.text : text + "\n\n" + clip.text;
        }

        Uri picture = null;
        if (clip != null && clip.image != null) {
            if (t.image != null) {
                try {
                    picture = ShareProvider.save(c, clip.image, clip.mime);
                } catch (IOException | RuntimeException e) {
                    Log.w(TAG, "clipboard picture could not be read", e);
                }
            }
            if (picture == null) {
                Toast.makeText(c, c.getString(R.string.err_image, t.label), Toast.LENGTH_LONG).show();
            }
        }

        Intent intent = text.isEmpty() && picture == null ? plainOpen(c, t) : share(t, text, picture, clip);
        try {
            c.startActivity(intent);
            return true;
        } catch (RuntimeException e) {   // gone, disabled, or not allowed
            Log.w(TAG, "could not open " + t.pkg, e);
            if (!text.isEmpty()) {
                ClipboardManager cm = c.getSystemService(ClipboardManager.class);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(c.getString(R.string.app_name), text));
            }
            Toast.makeText(c, R.string.err_open, Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private static Intent share(Target t, String text, Uri picture, Clip clip) {
        Intent i = new Intent(Intent.ACTION_SEND);
        if (picture != null) {
            i.setType(clip.mime).setComponent(t.image).putExtra(Intent.EXTRA_STREAM, picture);
            i.setClipData(ClipData.newRawUri(null, picture));
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } else {
            i.setType("text/plain").setComponent(t.text);
        }
        if (!text.isEmpty()) i.putExtra(Intent.EXTRA_TEXT, text);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        // Without a unique identity Android may treat a second message as "the same request" and just
        // bring the app forward, dropping the new text.
        if (Build.VERSION.SDK_INT >= 29) i.setIdentifier(UUID.randomUUID().toString());
        return i;
    }

    private static Intent plainOpen(Context c, Target t) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(t.pkg);
        if (i == null) i = new Intent(Intent.ACTION_SEND).setType("text/plain").setComponent(t.text);
        return i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }
}

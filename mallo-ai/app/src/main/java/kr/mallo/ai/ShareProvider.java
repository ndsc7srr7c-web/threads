package kr.mallo.ai;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** Hands a picture from the clipboard to the chosen AI app. Only that app can read it. */
public final class ShareProvider extends ContentProvider {
    private static final String AUTHORITY = "kr.mallo.ai.share";
    private static final long MAX_BYTES = 40L * 1024 * 1024;

    /** Copies the picture into our cache, replacing the previous one, and returns a shareable address. */
    static Uri save(Context c, Uri from, String mime) throws IOException {
        File dir = dir(c);
        File[] old = dir.listFiles();
        if (old != null) for (File f : old) f.delete();
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no cache");
        String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        File file = new File(dir, "clip-" + System.currentTimeMillis() + "." + (ext == null ? "png" : ext));
        try (InputStream in = c.getContentResolver().openInputStream(from);
             OutputStream out = new FileOutputStream(file)) {
            if (in == null) throw new IOException("empty clipboard item");
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            for (int n; (n = in.read(buffer)) > 0; ) {
                total += n;
                if (total > MAX_BYTES) throw new IOException("picture too large");
                out.write(buffer, 0, n);
            }
        }
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(file.getName()).build();
    }

    private static File dir(Context c) {
        return new File(c.getCacheDir(), "shared");
    }

    private File file(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || uri.getPathSegments().size() != 1 || name.contains("/") || name.startsWith(".")) {
            throw new FileNotFoundException();
        }
        File f = new File(dir(getContext()), name);
        if (!f.isFile()) throw new FileNotFoundException();
        return f;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        String name = String.valueOf(uri.getLastPathSegment());
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(name.lastIndexOf('.') + 1));
        return mime == null ? "image/png" : mime;
    }

    @Override public Cursor query(Uri uri, String[] columns, String s, String[] args, String order) {
        if (columns == null) columns = new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor out = new MatrixCursor(columns, 1);
        try {
            File f = file(uri);
            MatrixCursor.RowBuilder row = out.newRow();
            for (String col : columns) {
                if (OpenableColumns.DISPLAY_NAME.equals(col)) row.add(f.getName());
                else if (OpenableColumns.SIZE.equals(col)) row.add(f.length());
                else row.add(null);
            }
        } catch (FileNotFoundException e) {
            return out;
        }
        return out;
    }

    @Override public Uri insert(Uri uri, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
}

package kr.mallo.ai;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;

/** One round app icon in the fan, with a purple ring when it is the chosen one. */
@SuppressLint("ViewConstructor")
final class IconView extends View {
    static final float SIZE = 44f;            // dp, touch area
    static final float CHOSEN_SCALE = 1.25f;

    final Target target;
    final Spring out = new Spring(680f, 0.72f);      // 0 at the dot, 1 in place
    final Spring chosen = new Spring(620f, 0.70f);   // 0 normal, 1 chosen
    float dim;                                       // 1 when another icon is chosen
    float cx, cy;                                    // centre in the window, px

    private final Bitmap icon;
    private final float d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint gap = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();

    IconView(Context c, Target t) {
        super(c);
        target = t;
        d = getResources().getDisplayMetrics().density;
        icon = round(t.icon, Math.round(2 * FanGeometry.ICON_RADIUS * CHOSEN_SCALE * d));
        gap.setColor(c.getColor(R.color.bg));
        ring.setColor(c.getColor(R.color.purple));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(2 * d);
        setContentDescription(c.getString(R.string.cd_send, t.label));
    }

    float radius() {
        return FanGeometry.ICON_RADIUS * d * (1 + (CHOSEN_SCALE - 1) * chosen.x);
    }

    @Override protected void onDraw(Canvas canvas) {
        float c = getWidth() / 2f;
        float r = radius();
        float on = Math.max(0, Math.min(1, chosen.x));
        if (on > 0.01f) {
            canvas.drawCircle(c, c, r + 4 * d * on, gap);
            ring.setAlpha(Math.round(255 * on));
            canvas.drawCircle(c, c, r + 3 * d * on, ring);
        }
        box.set(c - r, c - r, c + r, c + r);
        paint.setAlpha(Math.round(255 * (1 - 0.45f * dim)));
        canvas.drawBitmap(icon, null, box, paint);
    }

    /** Fills a circle with the app icon. Old square icons are placed on a white disc. */
    static Bitmap round(Drawable d, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Path circle = new Path();
        circle.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW);
        if (d instanceof AdaptiveIconDrawable) {
            AdaptiveIconDrawable a = (AdaptiveIconDrawable) d;
            int extra = Math.round(size * AdaptiveIconDrawable.getExtraInsetFraction());
            drawIn(canvas, circle, a.getBackground(), -extra, size + extra);
            drawIn(canvas, circle, a.getForeground(), -extra, size + extra);
        } else {
            Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
            white.setColor(Color.WHITE);
            canvas.drawPath(circle, white);
            int pad = Math.round(size * 0.15f);
            drawIn(canvas, circle, d, pad, size - pad);
        }
        return smoothEdge(out, size);
    }

    private static void drawIn(Canvas canvas, Path clip, Drawable d, int from, int to) {
        if (d == null) return;
        android.graphics.Rect before = d.copyBounds();
        canvas.save();
        canvas.clipPath(clip);
        d.setBounds(from, from, to, to);
        d.draw(canvas);
        canvas.restore();
        d.setBounds(before);
    }

    /** clipPath leaves a hard edge; painting the result as a texture gives a smooth one. */
    private static Bitmap smoothEdge(Bitmap in, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new android.graphics.BitmapShader(in,
            android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP));
        new Canvas(out).drawCircle(size / 2f, size / 2f, size / 2f - 0.75f, p);
        return out;
    }
}

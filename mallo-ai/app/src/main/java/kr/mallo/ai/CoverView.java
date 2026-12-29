package kr.mallo.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** A dark circle that grows out of the chosen icon while its app opens. */
final class CoverView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float x, y;
    float progress = -1;   // below 0 = off, 1 = whole screen

    CoverView(Context c) {
        super(c);
        paint.setColor(c.getColor(R.color.bg));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void from(float x, float y) {
        this.x = x;
        this.y = y;
        progress = 0;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (progress < 0) return;
        if (progress >= 1) {
            canvas.drawColor(paint.getColor());
            return;
        }
        double far = Math.hypot(Math.max(x, getWidth() - x), Math.max(y, getHeight() - y));
        canvas.drawCircle(x, y, (float) far * progress, paint);
    }
}

package kr.mallo.ai;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;

import java.util.Collections;

/** The thin line at the edge of the screen. The area that reacts to a finger is wider than the line. */
@SuppressLint("ViewConstructor")
final class HandleView extends View {
    static final float WIDTH = 24f;    // dp, touch area
    static final float HEIGHT = 76f;
    private static final float LINE_WIDTH = 4f;
    private static final float LINE_HEIGHT = 52f;

    interface Touch {
        void press(float x, float y);
        void move(float x, float y);
        void lift(float x, float y);
        /** Android took the touch away, usually for its own back gesture. */
        void stolen();
    }

    private final Touch touch;
    private final float d;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean left;
    private boolean hidden;

    HandleView(Context c, Touch touch) {
        super(c);
        this.touch = touch;
        d = getResources().getDisplayMetrics().density;
        paint.setColor(0x80A5A5A5);   // visible on both dark and white screens
        setContentDescription(c.getString(R.string.app_name));
    }

    void setLeft(boolean left) {
        this.left = left;
        invalidate();
    }

    /** Hides only the drawing. Hiding the view itself would end the touch that is still going on. */
    void setHidden(boolean hidden) {
        this.hidden = hidden;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (hidden) return;
        float w = LINE_WIDTH * d;
        float h = LINE_HEIGHT * d;
        float x = left ? d : getWidth() - d - w;
        float y = (getHeight() - h) / 2;
        canvas.drawRoundRect(x, y, x + w, y + h, w / 2, w / 2, paint);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        // Asks Android not to read a swipe that starts on the line as "back".
        if (Build.VERSION.SDK_INT >= 29) {
            setSystemGestureExclusionRects(Collections.singletonList(new Rect(0, 0, r - l, b - t)));
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: touch.press(e.getRawX(), e.getRawY()); return true;
            case MotionEvent.ACTION_MOVE: touch.move(e.getRawX(), e.getRawY()); return true;
            case MotionEvent.ACTION_UP: touch.lift(e.getRawX(), e.getRawY()); return true;
            case MotionEvent.ACTION_CANCEL: touch.stolen(); return true;
            default: return true;
        }
    }
}

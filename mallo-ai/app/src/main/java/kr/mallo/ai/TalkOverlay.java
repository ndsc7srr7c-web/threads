package kr.mallo.ai;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Insets;
import android.graphics.PixelFormat;
import android.graphics.Point;
import android.graphics.Typeface;
import android.os.Build;
import android.os.SystemClock;
import android.text.InputType;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.WindowMetrics;
import android.view.animation.AnimationUtils;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * The full-screen talk window: what was said on top, the AI apps fanned out around the purple dot.
 *
 * Two ways to use it. Hold: the finger that pressed the edge line keeps going and lets go in the
 * direction of an app. Tap: the window stays, the text can be edited, and an icon is tapped.
 */
final class TalkOverlay implements Speech.Listener {

    interface Host {
        /** The edge line is hidden while this window is up. */
        void talkShown(boolean shown);
        /** The dot was dropped somewhere else. Height is a fraction of the screen. */
        void place(boolean left, float height);
    }

    enum Mode { CLOSED, HOLD, OPEN, DRAG, LAUNCH, CLOSING }

    private static final String TAG = "MalloAI";
    private static final long TAP_MS = 300;
    private static final long SHADE_MS = 180;
    private static final long COVER_MS = 130;
    private static final long CLOSE_MS = 170;
    /** The window stays this long after the app was asked to open, so the old screen never flashes by. */
    private static final long LINGER_MS = 380;
    private static final float SLOP = 10f;           // dp before a press counts as a movement
    private static final float TEXT_SIDE = 28f;      // dp
    private static final float LINE = 31f;           // dp, one line of the big text

    private final Context ctx;
    private final WindowManager wm;
    private final Host host;
    private final Speech speech;
    private final float d;

    private List<Target> targets = new ArrayList<>();
    private Mode mode = Mode.CLOSED;
    private boolean left;

    private Root root;
    private WindowManager.LayoutParams params;
    private FanView fan;
    private EditText transcript;
    private LinearLayout clipRow;
    private TextView clipLabel;
    private ClipDot clipDot;
    private CoverView cover;
    private TextView hint;

    // Layout, px
    private int width, height;
    private int insetLeft, insetTop, insetRight, insetBottom, keyboard;
    private float wantY;                 // where the user has the button
    private float homeX, homeY;          // where the dot rests
    private float clipDx, clipDy;        // clipboard dot, relative to the dot

    // Motion
    private final Spring dotX = new Spring(900f, 1f);
    private final Spring dotY = new Spring(900f, 1f);
    private final Spring clipOut = new Spring(520f, 0.67f);
    private final Runnable tick = this::tick;
    private boolean animated;
    private long lastFrame, shownAt, coverAt, closeAt;
    private float loudness;

    // Touch
    private int chosen = -1;
    private float downX, downY, lastX, lastY, farthest;
    private long downAt;
    private boolean grabbedDot;

    // Content
    private String base = "";            // text from before the current listening stretch
    private boolean editing;
    private int clipKind = Clip.NONE;
    private boolean clipOn;
    private boolean clipArmed;

    TalkOverlay(Context windowContext, Host host) {
        this.ctx = windowContext;
        this.host = host;
        this.wm = windowContext.getSystemService(WindowManager.class);
        this.speech = new Speech(windowContext, this);
        this.d = windowContext.getResources().getDisplayMetrics().density;
    }

    void setTargets(List<Target> targets) {
        this.targets = targets;
    }

    Mode mode() {
        return mode;
    }

    boolean listening() {
        return speech.active();
    }

    // ---- The finger on the edge line -------------------------------------------------------

    void press(boolean left, float x, float y) {
        if (!show(left, y)) return;
        mode = Mode.HOLD;
        downX = lastX = x;
        downY = lastY = y;
        downAt = SystemClock.uptimeMillis();
        farthest = 0;
        clipArmed = true;
        updateHint();
        buzz(HapticFeedbackConstants.KEYBOARD_TAP);
        listen();
    }

    void move(float x, float y) {
        if (mode != Mode.HOLD) return;
        farthest = Math.max(farthest, (float) Math.hypot(x - downX, y - downY));
        // Until the finger really moves nothing is chosen, wherever on the line it landed.
        choose(farthest < SLOP * d ? -1
            : FanGeometry.pick((x - homeX) / d, (y - homeY) / d, fan.icons.size(), left));
        passClipDot(x, y);
        lastX = x;
        lastY = y;
        updateHint();
    }

    void lift(float x, float y) {
        if (mode != Mode.HOLD) return;
        move(x, y);
        if (chosen >= 0) {
            launch(fan.icons.get(chosen));
        } else if (SystemClock.uptimeMillis() - downAt < TAP_MS && farthest < SLOP * d) {
            mode = Mode.OPEN;
            updateHint();
        } else {
            close();
        }
    }

    /** Android took the touch away, or something else came to the front. */
    void interrupt() {
        if (mode == Mode.HOLD || mode == Mode.OPEN || mode == Mode.DRAG) close();
    }

    // ---- Window ----------------------------------------------------------------------------

    private boolean show(boolean left, float y) {
        remove();
        this.left = left;
        wantY = y;
        measureScreen();
        build();
        animated = ValueAnimator.areAnimatorsEnabled();
        params = params();
        try {
            wm.addView(root, params);
        } catch (RuntimeException e) {   // the permission was withdrawn a moment ago
            Log.w(TAG, "talk window refused", e);
            root = null;
            return false;
        }
        layoutParts();
        dotX.snap(left ? -20 * d : width + 20 * d);
        dotX.target = homeX;
        dotY.snap(homeY);
        shownAt = AnimationUtils.currentAnimationTimeMillis();
        lastFrame = shownAt;
        host.talkShown(true);
        root.postOnAnimation(tick);
        return true;
    }

    private void measureScreen() {
        keyboard = 0;
        if (Build.VERSION.SDK_INT >= 30) {
            WindowMetrics m = wm.getMaximumWindowMetrics();
            width = m.getBounds().width();
            height = m.getBounds().height();
            Insets i = m.getWindowInsets().getInsetsIgnoringVisibility(
                WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            insetLeft = i.left;
            insetTop = i.top;
            insetRight = i.right;
            insetBottom = i.bottom;
        } else {
            Point p = new Point();
            wm.getDefaultDisplay().getRealSize(p);
            width = p.x;
            height = p.y;
            insetLeft = insetRight = 0;
            insetTop = insetBottom = Math.round(24 * d);   // corrected as soon as the window reports in
        }
    }

    private static WindowManager.LayoutParams params() {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT);
        // The window takes focus: Android only lets the focused window look at the clipboard and type.
        p.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
        p.setTitle("MalloTalk");
        coverWholeScreen(p);
        return p;
    }

    static void coverWholeScreen(WindowManager.LayoutParams p) {
        if (Build.VERSION.SDK_INT >= 30) {
            p.setFitInsetsTypes(0);
            p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else {
            p.flags |= WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS;
            if (Build.VERSION.SDK_INT >= 28) {
                p.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
        }
    }

    private void build() {
        root = new Root(ctx);
        fan = new FanView(ctx);
        fan.dotX = left ? -20 * d : width + 20 * d;
        root.addView(fan, match());

        for (Target t : targets) {
            IconView icon = new IconView(ctx, t);
            icon.setOnClickListener(v -> {
                if (mode == Mode.OPEN) launch(icon);
            });
            int size = Math.round(IconView.SIZE * d);
            root.addView(icon, new FrameLayout.LayoutParams(size, size, Gravity.TOP | Gravity.LEFT));
            fan.icons.add(icon);
        }

        transcript = new EditText(ctx);
        transcript.setBackground(null);
        transcript.setPadding(0, 0, 0, 0);
        transcript.setIncludeFontPadding(false);
        transcript.setTypeface(Typeface.DEFAULT_BOLD);
        transcript.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        transcript.setLineSpacing(0, 1.2f);
        transcript.setTextColor(ctx.getColor(R.color.text_strong));
        transcript.setHintTextColor(ctx.getColor(R.color.status));
        transcript.setGravity(Gravity.TOP | Gravity.LEFT);
        transcript.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        transcript.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        transcript.setHint(R.string.starting);
        transcript.setOnClickListener(v -> {
            if (mode == Mode.OPEN && !editing) edit();
        });
        setEditable(false);
        root.addView(transcript, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP));

        clipLabel = new TextView(ctx);
        clipLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        clipLabel.setTextColor(ctx.getColor(R.color.status));
        clipLabel.setIncludeFontPadding(false);
        clipLabel.setMaxLines(1);
        clipDot = new ClipDot(ctx);
        clipRow = new LinearLayout(ctx);
        clipRow.setGravity(Gravity.CENTER_VERTICAL);
        clipRow.setPadding(px(12), px(12), px(12), px(12));
        clipRow.setOnClickListener(v -> {
            if (mode == Mode.OPEN) toggleClip();
        });
        clipRow.setVisibility(View.INVISIBLE);
        orderClipRow();
        root.addView(clipRow, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP | Gravity.LEFT));

        cover = new CoverView(ctx);
        root.addView(cover, match());

        hint = new TextView(ctx);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        hint.setTextColor(ctx.getColor(R.color.status));
        hint.setIncludeFontPadding(false);
        hint.setGravity(Gravity.CENTER_HORIZONTAL);
        hint.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        root.addView(hint, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM));

        chosen = -1;
        loudness = 0;
        base = "";
        editing = false;
        clipKind = Clip.NONE;
        clipOn = false;
        clipOut.snap(0);
        coverAt = 0;
        closeAt = 0;
    }

    private static FrameLayout.LayoutParams match() {
        return new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
    }

    /** The label is on the side away from the edge. */
    private void orderClipRow() {
        clipRow.removeAllViews();
        int size = px(ClipDot.SIZE);
        LinearLayout.LayoutParams dot = new LinearLayout.LayoutParams(size, size);
        LinearLayout.LayoutParams label = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (left) {
            label.leftMargin = px(11);
            clipRow.addView(clipDot, dot);
            clipRow.addView(clipLabel, label);
        } else {
            dot.leftMargin = px(11);
            clipRow.addView(clipLabel, label);
            clipRow.addView(clipDot, dot);
        }
    }

    /** Works out where everything goes for this screen, button position and keyboard. */
    private void layoutParts() {
        if (root == null) return;
        float half = (FanGeometry.RADIUS + FanGeometry.ICON_RADIUS + 6) * d;
        float floor = keyboard > 0 ? height - keyboard - 4 * d : height - insetBottom - 52 * d;
        homeX = left ? insetLeft + FanGeometry.DOT_FROM_EDGE * d : width - insetRight - FanGeometry.DOT_FROM_EDGE * d;
        homeY = Math.max(insetTop + half, Math.min(floor - half, wantY));

        float textTop = insetTop + 39 * d;
        float textBottom;
        float side = TEXT_SIDE * d;          // text margin on the fan's side
        float toward = left ? 1 : -1;        // from the edge into the screen
        clipDx = toward * -FanGeometry.CLIP_DX * d;
        clipDy = FanGeometry.CLIP_DY * d;
        if (homeY + clipDy - 26 * d >= textTop + 2 * LINE * d) {
            textBottom = homeY + clipDy - 26 * d;
        } else if (homeY - clipDy + 26 * d <= floor) {
            // Button near the top: the clipboard dot goes below the fan, the text wherever there is room.
            clipDy = -clipDy;
            float below = homeY + clipDy + 26 * d;
            if (floor - below > homeY - half - textTop) {
                textTop = below;
                textBottom = floor;
            } else {
                textBottom = homeY - half;
            }
        } else {
            // Landscape or keyboard open: text and clipboard dot sit beside the fan.
            clipDx = toward * 150 * d;
            clipDy = floor - 14 * d - homeY;
            textTop = insetTop + 24 * d;
            textBottom = floor - 40 * d;
            side = (FanGeometry.DOT_FROM_EDGE + FanGeometry.RADIUS + FanGeometry.ICON_RADIUS + 20) * d;
        }

        FrameLayout.LayoutParams t = (FrameLayout.LayoutParams) transcript.getLayoutParams();
        t.topMargin = Math.round(textTop);
        t.leftMargin = Math.round(insetLeft + (left ? side : TEXT_SIDE * d));
        t.rightMargin = Math.round(insetRight + (left ? TEXT_SIDE * d : side));
        transcript.setMaxHeight(Math.round(Math.max(LINE * d, textBottom - textTop)));
        transcript.setLayoutParams(t);

        FrameLayout.LayoutParams h = (FrameLayout.LayoutParams) hint.getLayoutParams();
        h.bottomMargin = Math.round(insetBottom + 18 * d);
        h.leftMargin = insetLeft + px(20);
        h.rightMargin = insetRight + px(20);
        hint.setLayoutParams(h);

        if (mode != Mode.DRAG) {
            dotX.target = homeX;
            dotY.target = homeY;
        }
    }

    // ---- Animation -------------------------------------------------------------------------

    private void tick() {
        if (mode == Mode.CLOSED || root == null) return;
        long now = AnimationUtils.currentAnimationTimeMillis();
        float seconds = Math.max(0, Math.min(0.05f, (now - lastFrame) / 1000f));
        lastFrame = now;
        frame(now, seconds);
        if (mode != Mode.CLOSED && root != null) root.postOnAnimation(tick);
    }

    private void frame(long now, float seconds) {
        long age = now - shownAt;
        boolean spread = mode == Mode.HOLD || mode == Mode.OPEN || mode == Mode.LAUNCH;

        float t = animated ? Math.min(1f, age / (float) SHADE_MS) : 1f;
        fan.shade = 1 - (1 - t) * (1 - t);

        advance(dotX, seconds);
        advance(dotY, seconds);
        fan.dotX = dotX.x;
        fan.dotY = dotY.x;

        int count = fan.icons.size();
        for (int i = 0; i < count; i++) {
            IconView icon = fan.icons.get(i);
            icon.out.target = spread && age >= 40 + 20L * i ? 1 : 0;
            if (!animated && spread) icon.out.target = 1;
            advance(icon.out, seconds);
            icon.chosen.target = i == chosen ? 1 : 0;
            advance(icon.chosen, seconds);
            float dim = chosen >= 0 && i != chosen ? 1 : 0;
            icon.dim = animated ? icon.dim + (dim - icon.dim) * (1 - (float) Math.exp(-seconds / 0.06f)) : dim;

            // A slow drift, so the window looks awake while it listens.
            float sway = animated ? 1.2f * d * Math.max(0, Math.min(1, icon.out.x)) : 0;
            float phase = age / 1000f;
            icon.cx = dotX.x + FanGeometry.dx(i, count, left) * d * icon.out.x
                + sway * (float) Math.sin(phase * 1.5f + i * 1.7f);
            icon.cy = dotY.x + FanGeometry.dy(i, count) * d * icon.out.x
                + sway * (float) Math.cos(phase * 1.75f + i * 2.3f);
            icon.setTranslationX(icon.cx - icon.getWidth() / 2f);
            icon.setTranslationY(icon.cy - icon.getHeight() / 2f);
            icon.setTranslationZ(i == chosen ? 1 : 0);
            icon.setAlpha(Math.max(0, Math.min(1, icon.out.x * 2.5f)));
            icon.invalidate();
        }

        clipOut.target = spread && clipKind != Clip.NONE && age >= 80 ? 1 : 0;
        advance(clipOut, seconds);
        if (clipKind != Clip.NONE) {
            float x = dotX.x + clipDx * clipOut.x;
            float y = dotY.x + clipDy * clipOut.x;
            float dotCentre = clipRow.getPaddingLeft() + clipDot.getWidth() / 2f;
            clipRow.setTranslationX(left ? x - dotCentre : x - clipRow.getWidth() + dotCentre);
            clipRow.setTranslationY(y - clipRow.getHeight() / 2f);
            clipRow.setAlpha(Math.max(0, Math.min(1, clipOut.x * 1.4f)));
        }

        fan.level += (loudness - fan.level) * (1 - (float) Math.exp(-seconds / 0.05f));
        fan.listening = speech.active();
        transcript.setAlpha(mode == Mode.DRAG ? 0.25f : fan.shade);
        hint.setAlpha(fan.shade);

        if (coverAt > 0) {
            float p = animated ? Math.min(1f, (now - coverAt) / (float) COVER_MS) : 1f;
            cover.progress = p * p * (3 - 2 * p);
            cover.invalidate();
        }
        if (mode == Mode.CLOSING) {
            float p = animated ? (now - closeAt) / (float) CLOSE_MS : 1f;
            root.setAlpha(Math.max(0, 1 - p));
            if (p >= 1) {
                remove();
                return;
            }
        }
        fan.invalidate();
    }

    private void advance(Spring s, float seconds) {
        if (animated) s.step(seconds);
        else s.snap(s.target);
    }

    // ---- Choosing and sending --------------------------------------------------------------

    private void choose(int i) {
        if (i == chosen) return;
        chosen = i;
        buzz(HapticFeedbackConstants.CLOCK_TICK);
    }

    private void launch(IconView icon) {
        choose(fan.icons.indexOf(icon));
        mode = Mode.LAUNCH;
        hideKeyboard();
        hint.setText(ctx.getString(R.string.hint_opening, icon.target.label));
        cover.from(icon.cx, icon.cy);
        coverAt = AnimationUtils.currentAnimationTimeMillis();
        buzz(Build.VERSION.SDK_INT >= 30 ? HapticFeedbackConstants.CONFIRM : HapticFeedbackConstants.VIRTUAL_KEY);
        Root here = root;
        if (speech.active()) {
            speech.finish(heard -> {
                if (root == here && mode == Mode.LAUNCH) deliver(icon.target, Speech.join(base, heard));
            });
        } else {
            deliver(icon.target, transcript.getText().toString());
        }
    }

    private void deliver(Target t, String text) {
        // The clipboard is read here, while this window still has focus, and only if it was switched on.
        boolean opened = Sender.send(ctx, t, text, clipOn ? Clip.read(ctx) : null);
        if (!opened) {
            close();
            return;
        }
        // Give the keyboard and touches to the app that is opening.
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        try {
            wm.updateViewLayout(root, params);
        } catch (RuntimeException e) {
            Log.w(TAG, "talk window already gone", e);
        }
        Root here = root;
        root.postDelayed(() -> {
            if (root == here) close();
        }, LINGER_MS);
    }

    private void close() {
        if (mode == Mode.CLOSED || mode == Mode.CLOSING) return;
        mode = Mode.CLOSING;
        closeAt = AnimationUtils.currentAnimationTimeMillis();
        speech.cancel();
        hideKeyboard();
    }

    /** Takes the window down at once. */
    void remove() {
        mode = Mode.CLOSED;
        speech.cancel();
        if (root == null) return;
        Root gone = root;
        root = null;
        gone.removeCallbacks(tick);
        try {
            wm.removeViewImmediate(gone);
        } catch (RuntimeException e) {
            Log.w(TAG, "talk window already gone", e);
        }
        host.talkShown(false);
    }

    // ---- Listening -------------------------------------------------------------------------

    private void listen() {
        base = transcript.getText().toString().trim();
        editing = false;
        setEditable(false);
        transcript.setHint(R.string.starting);
        speech.start();
        if (root != null) updateHint();
    }

    @Override public void onListening() {
        if (root != null) transcript.setHint(R.string.listening);
    }

    @Override public void onHeard(String text) {
        if (root == null || editing || mode == Mode.CLOSING) return;
        String all = Speech.join(base, text);
        if (all.contentEquals(transcript.getText())) return;
        transcript.setText(all);
        showLastLine();
    }

    @Override public void onLevel(float level) {
        loudness = level;
    }

    @Override public void onStopped(String problem) {
        loudness = 0;
        if (root == null) return;
        transcript.setHint(problem == null ? ctx.getString(R.string.paused) : problem);
        updateHint();
        if (problem != null && transcript.length() > 0) Toast.makeText(ctx, problem, Toast.LENGTH_LONG).show();
    }

    private void toggleListening() {
        if (speech.active()) {
            pause();
        } else {
            hideKeyboard();
            listen();
        }
    }

    private void pause() {
        speech.cancel();
        loudness = 0;
        transcript.setHint(R.string.paused);
        updateHint();
    }

    private void edit() {
        pause();
        editing = true;
        setEditable(true);
        transcript.requestFocus();
        transcript.setSelection(transcript.length());
        InputMethodManager imm = ctx.getSystemService(InputMethodManager.class);
        if (imm != null) imm.showSoftInput(transcript, 0);
    }

    private void setEditable(boolean on) {
        transcript.setFocusable(on);
        transcript.setFocusableInTouchMode(on);
        transcript.setCursorVisible(on);
        transcript.setLongClickable(on);
        transcript.setTextIsSelectable(false);
        if (!on) transcript.clearFocus();
        else transcript.setFocusableInTouchMode(true);
        transcript.setClickable(true);
    }

    private void showLastLine() {
        transcript.post(() -> {
            if (root != null) transcript.bringPointIntoView(transcript.length());
        });
    }

    private void hideKeyboard() {
        if (root == null) return;
        InputMethodManager imm = ctx.getSystemService(InputMethodManager.class);
        if (imm != null) imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
    }

    // ---- Clipboard -------------------------------------------------------------------------

    private void lookAtClipboard() {
        int kind = Clip.kind(ctx);
        if (kind == clipKind) return;
        clipKind = kind;
        clipOn = false;
        clipDot.setOn(false);
        clipRow.setVisibility(kind == Clip.NONE ? View.INVISIBLE : View.VISIBLE);
        clipLabel.setText(ctx.getString(R.string.clip_with,
            ctx.getString(kind == Clip.IMAGE ? R.string.clip_image : R.string.clip_text)));
        clipLabel.setTextColor(ctx.getColor(R.color.status));
    }

    private void toggleClip() {
        clipOn = !clipOn;
        clipDot.setOn(clipOn);
        clipLabel.setTextColor(ctx.getColor(clipOn ? R.color.text_strong : R.color.status));
        buzz(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    /** Passing over the clipboard dot switches it. The whole path counts, so a quick swipe cannot jump over it. */
    private void passClipDot(float x, float y) {
        if (clipKind == Clip.NONE) return;
        float cx = homeX + clipDx;
        float cy = homeY + clipDy;
        float dx = x - lastX;
        float dy = y - lastY;
        float length = dx * dx + dy * dy;
        float along = length == 0 ? 0 : Math.max(0, Math.min(1, ((cx - lastX) * dx + (cy - lastY) * dy) / length));
        double nearest = Math.hypot(lastX + dx * along - cx, lastY + dy * along - cy);
        if (clipArmed && nearest < 20 * d) {
            clipArmed = false;
            toggleClip();
        }
        if (Math.hypot(x - cx, y - cy) > 32 * d) clipArmed = true;
    }

    // ---- Moving the button -----------------------------------------------------------------

    private void carryDot() {
        mode = Mode.DRAG;
        pauseForDrag();
        choose(-1);
        updateHint();
        buzz(HapticFeedbackConstants.LONG_PRESS);
    }

    private void pauseForDrag() {
        if (speech.active()) pause();
    }

    private void drop(float x, float y) {
        left = x < width / 2f;
        wantY = y;
        mode = Mode.OPEN;
        orderClipRow();
        layoutParts();
        updateHint();
        host.place(left, y / height);
    }

    // ---- Hints -----------------------------------------------------------------------------

    private void updateHint() {
        String s;
        switch (mode) {
            case HOLD:
                if (fan.icons.isEmpty()) s = ctx.getString(R.string.hint_no_apps);
                else if (chosen >= 0) s = ctx.getString(R.string.hint_open, fan.icons.get(chosen).target.label);
                else if (Math.hypot(lastX - homeX, lastY - homeY) > FanGeometry.FAR * d) s = ctx.getString(R.string.hint_cancel);
                else s = ctx.getString(R.string.hint_move);
                break;
            case OPEN:
                s = ctx.getString(fan.icons.isEmpty() ? R.string.hint_no_apps
                    : speech.active() ? R.string.hint_tap : R.string.hint_resume);
                break;
            case DRAG:
                s = ctx.getString(R.string.hint_drop);
                break;
            default:
                return;
        }
        if (!s.contentEquals(hint.getText())) hint.setText(s);
    }

    private void buzz(int kind) {
        if (root != null) root.performHapticFeedback(kind);
    }

    private int px(float dp) {
        return Math.round(dp * d);
    }

    // ---- The window's own touches (tap mode) -----------------------------------------------

    @SuppressLint("ViewConstructor")
    private final class Root extends FrameLayout {
        private float startX, startY;

        Root(Context c) {
            super(c);
            setClipChildren(false);
            if (Build.VERSION.SDK_INT >= 28) setAccessibilityPaneTitle(c.getString(R.string.app_name));
        }

        @Override public void onWindowFocusChanged(boolean focused) {
            super.onWindowFocusChanged(focused);
            if (focused && root == this && mode != Mode.LAUNCH && mode != Mode.CLOSING) lookAtClipboard();
        }

        @Override public WindowInsets onApplyWindowInsets(WindowInsets w) {
            if (root != this) return w;
            int l, t, r, b, ime;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = w.getInsetsIgnoringVisibility(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                l = bars.left;
                t = bars.top;
                r = bars.right;
                b = bars.bottom;
                ime = w.getInsets(WindowInsets.Type.ime()).bottom;
            } else {
                l = w.getSystemWindowInsetLeft();
                t = w.getSystemWindowInsetTop();
                r = w.getSystemWindowInsetRight();
                int bottom = w.getSystemWindowInsetBottom();
                ime = bottom > 120 * d ? bottom : 0;
                b = Math.min(bottom, px(48));
            }
            if (l != insetLeft || t != insetTop || r != insetRight || b != insetBottom || ime != keyboard) {
                insetLeft = l;
                insetTop = t;
                insetRight = r;
                insetBottom = b;
                keyboard = ime;
                post(TalkOverlay.this::layoutParts);
            }
            return w;
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) {
            if (e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                if (e.getAction() == KeyEvent.ACTION_UP && !e.isCanceled()) interrupt();
                return true;
            }
            return super.dispatchKeyEvent(e);
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX();
            float y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = x;
                    startY = y;
                    grabbedDot = mode == Mode.OPEN && Math.hypot(x - dotX.x, y - dotY.x) < 30 * d;
                    break;
                case MotionEvent.ACTION_MOVE:
                    if (grabbedDot && mode == Mode.OPEN && Math.hypot(x - startX, y - startY) > SLOP * d) carryDot();
                    if (mode == Mode.DRAG) {
                        dotX.target = x;
                        dotY.target = y;
                    }
                    break;
                case MotionEvent.ACTION_UP:
                    if (mode == Mode.DRAG) drop(x, y);
                    else if (mode == Mode.OPEN && grabbedDot) toggleListening();
                    else if (mode == Mode.OPEN) close();
                    grabbedDot = false;
                    break;
                case MotionEvent.ACTION_CANCEL:
                    if (mode == Mode.DRAG) drop(dotX.x, dotY.x);
                    grabbedDot = false;
                    break;
                default:
                    break;
            }
            return true;
        }
    }
}

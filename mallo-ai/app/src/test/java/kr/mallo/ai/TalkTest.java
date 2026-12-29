package kr.mallo.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.speech.SpeechRecognizer;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.TextView;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSpeechRecognizer;

import java.util.Arrays;
import java.util.List;

/** The whole trip: press the edge line, talk, let go toward an app, and check what that app receives. */
@RunWith(RobolectricTestRunner.class)
@Config(qualifiers = "ko-rKR-w411dp-h891dp-420dpi")
public class TalkTest {
    private Phone phone;
    private ServiceController<EdgeService> service;
    private float d;

    @Before public void setUp() {
        phone = new Phone().allowEverything()
            .installRecognizer(Phone.GOOGLE, "com.google.android.voicesearch.serviceapi.GoogleRecognitionService", true)
            .installAi("com.openai.chatgpt", "ChatGPT", 0xFFFFFFFF, "C", true)
            .installAi("com.anthropic.claude", "Claude", 0xFFD97757, "A", true)
            .installAi("com.google.android.apps.bard", "Gemini", 0xFFFFFFFF, "G", false)
            .installAi("com.samsung.android.app.notes", "삼성 노트", 0xFFE5342A, "N", false);
        new Prefs(phone.app).setTargets(Arrays.asList(
            "com.openai.chatgpt", "com.anthropic.claude", "com.google.android.apps.bard", "com.samsung.android.app.notes"));
        d = phone.app.getResources().getDisplayMetrics().density;
        service = Robolectric.buildService(EdgeService.class, new Intent(phone.app, EdgeService.class)).create().startCommand(0, 1);
        Phone.settle();
    }

    @After public void tearDown() {
        service.destroy();
        Phone.settle();
    }

    // ---- Hold and let go -------------------------------------------------------------------

    @Test public void holdTalkAndLetGoTowardClaude() {
        pressLine();
        assertEquals(TalkOverlay.Mode.HOLD, talk().mode());
        assertEquals("마이크를 켜는 중", hintInText());
        Phone.recognizer().triggerOnReadyForSpeech(new android.os.Bundle());
        assertEquals("듣고 있어요", hintInText());
        assertEquals("원하는 AI 쪽으로 움직이세요", bottomHint());

        Phone.recognizer().triggerOnPartialResults(Phone.words("지금 말로"));
        Phone.recognizer().triggerOnPartialResults(Phone.words("지금 말로 텍스트를 작성하고 있습니다"));
        assertEquals("지금 말로 텍스트를 작성하고 있습니다", spoken());

        moveToward(1, 0.6f);
        assertEquals("Claude 열기", bottomHint());
        letGoToward(1, 0.6f);
        assertEquals("Claude 여는 중", bottomHint());
        Phone.recognizer().triggerOnResults(Phone.words("지금 말로 텍스트를 작성하고 있습니다"));

        Intent sent = sentIntent();
        assertEquals(Intent.ACTION_SEND, sent.getAction());
        assertEquals("text/plain", sent.getType());
        assertEquals("com.anthropic.claude", sent.getComponent().getPackageName());
        assertEquals("지금 말로 텍스트를 작성하고 있습니다", sent.getStringExtra(Intent.EXTRA_TEXT));
        assertTrue((sent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);

        Phone.pass(900);
        assertEquals("window goes away by itself", TalkOverlay.Mode.CLOSED, talk().mode());
        assertNull(talkWindow());
    }

    @Test public void everyIconGoesToItsOwnApp() {
        String[] expected = {"com.openai.chatgpt", "com.anthropic.claude", "com.google.android.apps.bard", "com.samsung.android.app.notes"};
        for (int i = 0; i < expected.length; i++) {
            pressLine();
            Phone.recognizer().triggerOnPartialResults(Phone.words("안녕"));
            moveToward(i, 1f);
            letGoToward(i, 1f);
            Phone.pass(1000);   // no final result arrives: what was heard so far is sent anyway
            assertEquals(expected[i], sentIntent().getComponent().getPackageName());
            Phone.pass(900);
        }
    }

    @Test public void lastWordsSaidWhileLettingGoAreIncluded() {
        pressLine();
        Phone.recognizer().triggerOnPartialResults(Phone.words("내일 예약"));
        letGoToward(0, 1f);
        assertNull("waits for the last words", shadowOf(phone.app).peekNextStartedActivity());
        Phone.recognizer().triggerOnResults(Phone.words("내일 예약 확인해 줘"));
        assertEquals("내일 예약 확인해 줘", sentIntent().getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void comingBackToTheStartCancels() {
        pressLine();
        Phone.recognizer().triggerOnPartialResults(Phone.words("취소할 말"));
        moveToward(1, 1f);
        Phone.pass(500);
        Phone.touch(line(), MotionEvent.ACTION_MOVE, lineX(), lineY());
        assertEquals("원하는 AI 쪽으로 움직이세요", bottomHint());
        Phone.touch(line(), MotionEvent.ACTION_UP, lineX(), lineY());
        Phone.pass(400);
        assertEquals(TalkOverlay.Mode.CLOSED, talk().mode());
        assertNull(shadowOf(phone.app).getNextStartedActivity());
    }

    @Test public void lettingGoVeryFarAwayCancels() {
        pressLine();
        Phone.pass(400);
        Phone.touch(line(), MotionEvent.ACTION_MOVE, 40 * d, lineY());
        assertEquals("여기서 떼면 취소됩니다", bottomHint());
        Phone.touch(line(), MotionEvent.ACTION_UP, 40 * d, lineY());
        Phone.pass(400);
        assertEquals(TalkOverlay.Mode.CLOSED, talk().mode());
        assertNull(shadowOf(phone.app).getNextStartedActivity());
    }

    /** In the original recording an app gets chosen the moment the end of the line is touched. Not here. */
    @Test public void pressingTheEndOfTheLineChoosesNothing() {
        for (float offset : new float[] {-36, -20, 0, 20, 36}) {
            Phone.touch(line(), MotionEvent.ACTION_DOWN, lineX(), lineY() + offset * d);
            Phone.pass(400);
            Phone.touch(line(), MotionEvent.ACTION_MOVE, lineX() - 2 * d, lineY() + offset * d);
            assertEquals("원하는 AI 쪽으로 움직이세요", bottomHint());
            Phone.touch(line(), MotionEvent.ACTION_UP, lineX() - 2 * d, lineY() + offset * d);
            Phone.pass(400);
            assertNull(shadowOf(phone.app).getNextStartedActivity());
        }
    }

    @Test public void sayingNothingJustOpensTheApp() {
        pressLine();
        letGoToward(1, 1f);
        Intent sent = sentIntent();
        assertEquals(Intent.ACTION_MAIN, sent.getAction());
        assertEquals("com.anthropic.claude", sent.getComponent().getPackageName());
    }

    // ---- Tap -------------------------------------------------------------------------------

    @Test public void tapKeepsTheWindowOpenThenAnIconSends() {
        tapLine();
        assertEquals(TalkOverlay.Mode.OPEN, talk().mode());
        assertEquals("말한 뒤 보낼 앱을 누르세요", bottomHint());
        Phone.recognizer().triggerOnPartialResults(Phone.words("회의 정리해 줘"));
        Phone.recognizer().triggerOnResults(Phone.words("회의 정리해 줘"));
        icon(2).performClick();
        Phone.settle();
        assertEquals("회의 정리해 줘", sentIntent().getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void editedTextIsWhatGetsSent() {
        tapLine();
        Phone.recognizer().triggerOnPartialResults(Phone.words("두피문신 가격"));
        text().performClick();
        assertTrue("the text can be typed into", text().isFocusableInTouchMode());
        assertFalse("listening stops while typing", recording());
        text().setText("두피문신 상담 문구 써 줘");
        icon(0).performClick();
        assertEquals("두피문신 상담 문구 써 줘", sentIntent().getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void talkingCanContinueAfterEditing() {
        tapLine();
        Phone.recognizer().triggerOnPartialResults(Phone.words("첫 문장"));
        text().performClick();
        text().setText("고친 문장");
        tapDot();
        assertTrue(recording());
        Phone.recognizer().triggerOnPartialResults(Phone.words("이어서 한 말"));
        assertEquals("고친 문장 이어서 한 말", spoken());
    }

    @Test public void tappingEmptySpaceCloses() {
        tapLine();
        Phone.touch(talkWindow(), MotionEvent.ACTION_DOWN, 60 * d, 700 * d);
        Phone.touch(talkWindow(), MotionEvent.ACTION_UP, 60 * d, 700 * d);
        Phone.pass(400);
        assertEquals(TalkOverlay.Mode.CLOSED, talk().mode());
        assertFalse("the microphone is released", recording());
    }

    @Test public void backClosesTheWindow() {
        tapLine();
        talkWindow().dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
        talkWindow().dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
        Phone.pass(400);
        assertEquals(TalkOverlay.Mode.CLOSED, talk().mode());
    }

    @Test public void turningTheScreenOffClosesTheWindow() {
        tapLine();
        phone.app.sendBroadcast(new Intent(Intent.ACTION_SCREEN_OFF));
        Phone.pass(400);
        assertEquals(TalkOverlay.Mode.CLOSED, talk().mode());
    }

    // ---- Moving the button -----------------------------------------------------------------

    @Test public void draggingTheDotMovesTheButtonToTheOtherSide() {
        tapLine();
        FanView fan = fan();
        Phone.touch(talkWindow(), MotionEvent.ACTION_DOWN, fan.dotX, fan.dotY);
        Phone.touch(talkWindow(), MotionEvent.ACTION_MOVE, fan.dotX - 40 * d, fan.dotY);
        assertEquals(TalkOverlay.Mode.DRAG, talk().mode());
        Phone.touch(talkWindow(), MotionEvent.ACTION_MOVE, 50 * d, 300 * d);
        Phone.touch(talkWindow(), MotionEvent.ACTION_UP, 50 * d, 300 * d);
        assertTrue(new Prefs(phone.app).left());
        Phone.pass(600);
        assertEquals("dot rests at the left edge", 34 * d, fan.dotX, 2 * d);
        assertEquals("and at the height where it was dropped", 300 * d, fan.dotY, 2 * d);
        assertTrue("icons open into the screen", icon(1).getTranslationX() > fan.dotX);
        WindowManager.LayoutParams p = (WindowManager.LayoutParams) line().getLayoutParams();
        assertEquals("the line moved too", android.view.Gravity.LEFT, p.gravity & android.view.Gravity.HORIZONTAL_GRAVITY_MASK);

        // And it works from there.
        Phone.touch(talkWindow(), MotionEvent.ACTION_DOWN, 300 * d, 760 * d);
        Phone.touch(talkWindow(), MotionEvent.ACTION_UP, 300 * d, 760 * d);
        Phone.pass(400);
        Phone.touch(line(), MotionEvent.ACTION_DOWN, 8 * d, 300 * d);
        Phone.pass(400);
        fan = fan();
        float x = 34 * d + FanGeometry.dx(3, 4, true) * d, y = 300 * d + FanGeometry.dy(3, 4) * d;
        Phone.touch(line(), MotionEvent.ACTION_MOVE, x, y);
        assertEquals("삼성 노트 열기", bottomHint());
        Phone.touch(line(), MotionEvent.ACTION_UP, x, y);
        assertEquals("com.samsung.android.app.notes", sentIntent().getComponent().getPackageName());
    }

    @Test public void backGestureOverlapMovesTheLineInward() {
        pressLine();
        Phone.touch(line(), MotionEvent.ACTION_MOVE, lineX() - 12 * d, lineY());
        Phone.touch(line(), MotionEvent.ACTION_CANCEL, lineX() - 12 * d, lineY());
        assertTrue(new Prefs(phone.app).inset());
        assertTrue(((WindowManager.LayoutParams) line().getLayoutParams()).x > 0);
        Phone.pass(400);
        assertEquals(TalkOverlay.Mode.CLOSED, talk().mode());
    }

    // ---- Clipboard -------------------------------------------------------------------------

    @Test public void clipboardIsNotSentUnlessSwitchedOn() {
        copy("고객 문의 원문");
        tapLine();
        focusWindow();
        assertEquals("클립보드의 텍스트 함께 보내기", clipLabel());
        Phone.recognizer().triggerOnPartialResults(Phone.words("요약해 줘"));
        Phone.recognizer().triggerOnResults(Phone.words("요약해 줘"));
        icon(1).performClick();
        Phone.settle();
        assertEquals("요약해 줘", sentIntent().getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void passingOverTheClipboardDotAddsIt() {
        copy("고객 문의 원문");
        pressLine();
        focusWindow();
        Phone.pass(400);
        Phone.recognizer().triggerOnPartialResults(Phone.words("요약해 줘"));
        float x = fan().dotX + FanGeometry.CLIP_DX * d, y = fan().dotY + FanGeometry.CLIP_DY * d;
        Phone.touch(line(), MotionEvent.ACTION_MOVE, x + 60 * d, y + 60 * d);
        Phone.touch(line(), MotionEvent.ACTION_MOVE, x - 60 * d, y - 60 * d);   // a quick swipe, one step across it
        moveToward(1, 1f);
        letGoToward(1, 1f);
        Phone.recognizer().triggerOnResults(Phone.words("요약해 줘"));
        assertEquals("요약해 줘\n\n고객 문의 원문", sentIntent().getStringExtra(Intent.EXTRA_TEXT));
    }

    @Test public void emptyClipboardShowsNoSwitch() {
        tapLine();
        focusWindow();
        Phone.pass(300);
        assertEquals(View.INVISIBLE, clipRow().getVisibility());
    }

    // ---- Voice recognition going wrong -----------------------------------------------------

    @Test public void pausesDoNotLoseEarlierSentences() {
        tapLine();
        Phone.recognizer().triggerOnPartialResults(Phone.words("첫 번째 문장"));
        Phone.recognizer().triggerOnResults(Phone.words("첫 번째 문장입니다"));
        Phone.pass(200);
        Phone.recognizer().triggerOnError(SpeechRecognizer.ERROR_NO_MATCH);   // five seconds of silence
        Phone.pass(200);
        Phone.recognizer().triggerOnPartialResults(Phone.words("두 번째"));
        assertEquals("첫 번째 문장입니다 두 번째", spoken());
        assertTrue("still listening", recording());
    }

    @Test public void fallsBackToTheNextRecognizer() {
        phone.installRecognizer("com.google.android.tts", "com.google.android.tts.Recognizer", true);
        tapLine();
        SpeechRecognizer first = ShadowSpeechRecognizer.getLatestSpeechRecognizer();
        Phone.recognizer().triggerOnError(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS);
        Phone.pass(100);
        assertTrue("a different recognizer was started", first != ShadowSpeechRecognizer.getLatestSpeechRecognizer());
        Phone.recognizer().triggerOnPartialResults(Phone.words("들려요"));
        assertEquals("들려요", spoken());
    }

    @Test public void tellsTheUserWhatIsWrongWhenNothingWorks() {
        tapLine();
        Phone.recognizer().triggerOnError(SpeechRecognizer.ERROR_NETWORK);
        Phone.pass(100);
        assertEquals("인터넷 연결을 확인해 주세요.", hintInText());
        assertFalse(recording());
    }

    @Test public void recognizerRanking() {
        phone.installRecognizer("com.samsung.android.bixby.agent", "com.samsung.Stub", true)
            .installRecognizer("com.google.android.tts", "com.google.android.tts.Recognizer", true);
        android.provider.Settings.Secure.putString(phone.app.getContentResolver(),
            "voice_recognition_service", "com.samsung.android.bixby.agent/com.samsung.Stub");
        List<android.content.ComponentName> order = Speech.engines(phone.app);
        assertEquals(Phone.GOOGLE, order.get(0).getPackageName());
        assertEquals("com.google.android.tts", order.get(1).getPackageName());
        assertEquals("com.samsung.android.bixby.agent", order.get(2).getPackageName());
    }

    // ---- Repeated use ----------------------------------------------------------------------

    @Test public void twoMessagesInARowAreTwoDifferentRequests() {
        Intent[] sent = new Intent[2];
        for (int i = 0; i < 2; i++) {
            pressLine();
            Phone.recognizer().triggerOnPartialResults(Phone.words("메시지 " + i));
            letGoToward(1, 1f);
            Phone.recognizer().triggerOnResults(Phone.words("메시지 " + i));
            sent[i] = sentIntent();
            Phone.pass(900);
        }
        assertEquals("메시지 1", sent[1].getStringExtra(Intent.EXTRA_TEXT));
        if (android.os.Build.VERSION.SDK_INT >= 29) assertFalse(sent[0].filterEquals(sent[1]));
    }

    @Test public void pressingAgainWhileItClosesWorks() {
        tapLine();
        Phone.touch(talkWindow(), MotionEvent.ACTION_DOWN, 60 * d, 700 * d);
        Phone.touch(talkWindow(), MotionEvent.ACTION_UP, 60 * d, 700 * d);
        pressLine();
        assertEquals(TalkOverlay.Mode.HOLD, talk().mode());
        assertNotNull(talkWindow());
    }

    // ---- Helpers ---------------------------------------------------------------------------

    private TalkOverlay talk() { return service.get().talk; }

    private View line() { return Windows.find(HandleView.class); }
    private View talkWindow() { return Windows.rootOf(FanView.class); }
    private FanView fan() { return Windows.inside(talkWindow(), FanView.class); }
    private EditText text() { return Windows.inside(talkWindow(), EditText.class); }
    private IconView icon(int i) { return fan().icons.get(i); }
    private String spoken() { return text().getText().toString(); }
    private String hintInText() { return text().getHint().toString(); }
    private boolean recording() { return talk().listening(); }

    private String bottomHint() {
        android.view.ViewGroup root = (android.view.ViewGroup) talkWindow();
        return ((TextView) root.getChildAt(root.getChildCount() - 1)).getText().toString();
    }

    private View clipRow() { return (View) Windows.inside(talkWindow(), ClipDot.class).getParent(); }
    private String clipLabel() { return Windows.inside(clipRow(), TextView.class).getText().toString(); }

    private float lineX() { return (411.4f - 12) * d; }
    private float lineY() { return 0.56f * 891.4f * d; }

    private void pressLine() {
        Phone.touch(line(), MotionEvent.ACTION_DOWN, lineX(), lineY());
        Phone.pass(350);
    }

    private void tapLine() {
        Phone.touch(line(), MotionEvent.ACTION_DOWN, lineX(), lineY());
        Phone.pass(80);
        Phone.touch(line(), MotionEvent.ACTION_UP, lineX(), lineY());
        Phone.pass(500);
    }

    private void tapDot() {
        Phone.touch(talkWindow(), MotionEvent.ACTION_DOWN, fan().dotX, fan().dotY);
        Phone.touch(talkWindow(), MotionEvent.ACTION_UP, fan().dotX, fan().dotY);
        Phone.pass(100);
    }

    private void moveToward(int i, float how) { finger(MotionEvent.ACTION_MOVE, i, how); }
    private void letGoToward(int i, float how) {
        finger(MotionEvent.ACTION_MOVE, i, how);
        finger(MotionEvent.ACTION_UP, i, how);
    }

    private void finger(int action, int i, float how) {
        int n = fan().icons.size();
        float homeX = (411.4f - 34) * d;
        Phone.touch(line(), action, homeX + FanGeometry.dx(i, n, false) * d * how, lineY() + FanGeometry.dy(i, n) * d * how);
    }

    private void copy(String s) {
        phone.app.getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("", s));
    }

    private void focusWindow() {
        talkWindow().dispatchWindowFocusChanged(true);
        Phone.pass(32);
    }

    private Intent sentIntent() {
        Phone.pass(32);
        Intent i = shadowOf(phone.app).getNextStartedActivity();
        assertNotNull("no app was opened", i);
        return i;
    }
}

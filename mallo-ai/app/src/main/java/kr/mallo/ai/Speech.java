package kr.mallo.ai;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Continuous dictation on top of the phone's speech recognizer.
 *
 * The recognizer ends by itself at every pause. This class starts it again and keeps what was said,
 * so one press can hold as many sentences as the user likes. If one recognizer on the phone does not
 * work (common on Galaxy phones, where the default can be a stub), the next one is tried.
 *
 * Main thread only.
 */
final class Speech {

    interface Listener {
        /** The microphone is open now. */
        void onListening();
        /** Everything heard since {@link #start()}. */
        void onHeard(String text);
        /** Loudness, 0 to 1. */
        void onLevel(float level);
        /** Listening ended by itself. The message is null when it was simply quiet for a while. */
        void onStopped(String problem);
    }

    private static final String TAG = "MalloAI";
    private static final String LANGUAGE = "ko-KR";
    private static final String GOOGLE_APP = "com.google.android.googlequicksearchbox";
    private static final String GOOGLE_SPEECH = "com.google.android.tts";

    /** How long to wait for the last words after the finger is lifted. */
    private static final long LAST_WORDS_MS = 900;
    /** Silent rounds in a row before giving up; one round is roughly five seconds. */
    private static final int MAX_QUIET_ROUNDS = 12;

    private final Context ctx;
    private final Listener out;
    private final Handler main = new Handler(Looper.getMainLooper());

    private List<ComponentName> engines = new ArrayList<>();
    private int engine;
    private ComponentName worked;
    private SpeechRecognizer recognizer;
    private Round round;

    private boolean active;
    private boolean hearing;
    private String done = "";
    private String partial = "";
    private int quiet;
    private int retries;
    private Consumer<String> whenFinished;

    private final Runnable listen = this::listen;
    private final Runnable giveUpWaiting = this::complete;

    Speech(Context ctx, Listener out) {
        this.ctx = ctx;
        this.out = out;
    }

    boolean active() {
        return active;
    }

    void start() {
        cancel();
        done = partial = "";
        quiet = retries = 0;
        engines = engines(ctx);
        engine = Math.max(0, engines.indexOf(worked));
        active = true;
        if (engines.isEmpty()) {
            fail(R.string.err_no_engine);
        } else {
            listen();
        }
    }

    /** Stops listening and hands over everything heard, waiting briefly for the last words. */
    void finish(Consumer<String> then) {
        main.removeCallbacks(listen);
        if (!active) {
            then.accept(text());
            return;
        }
        whenFinished = then;
        if (recognizer == null || (!hearing && partial.isEmpty())) {
            complete();
            return;
        }
        try {
            recognizer.stopListening();
        } catch (RuntimeException e) {
            Log.w(TAG, "stopListening", e);
        }
        main.postDelayed(giveUpWaiting, LAST_WORDS_MS);
    }

    /** Stops at once and forgets everything. */
    void cancel() {
        active = false;
        whenFinished = null;
        release();
    }

    private String text() {
        return join(done, partial);
    }

    static String join(String a, String b) {
        if (a.isEmpty()) return b;
        if (b.isEmpty()) return a;
        return Character.isWhitespace(a.charAt(a.length() - 1)) ? a + b : a + " " + b;
    }

    private void listen() {
        if (!active) return;
        try {
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(ctx, engines.get(engine));
            }
            round = new Round();
            recognizer.setRecognitionListener(round);
            recognizer.startListening(request());
        } catch (RuntimeException e) {
            Log.w(TAG, "recognizer refused to start", e);
            nextEngine(R.string.err_other);
        }
    }

    private Intent request() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUAGE)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, LANGUAGE)
            .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName())
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        if (retries == 0) {
            // Ask for more patience with pauses. Not every recognizer accepts this, so a retry goes without.
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
        }
        return i;
    }

    private void keepWhatWasSaid(String sentence) {
        done = join(done, sentence.trim());
        partial = "";
        hearing = false;
    }

    private void again(long delay) {
        main.removeCallbacks(listen);
        main.postDelayed(listen, delay);
    }

    private void nextEngine(int problem) {
        release();
        retries = 0;
        if (++engine < engines.size()) {
            Log.i(TAG, "trying recognizer " + engines.get(engine));
            again(0);
        } else {
            worked = null;
            fail(problem);
        }
    }

    private void fail(int problem) {
        if (whenFinished != null) {
            complete();
            return;
        }
        active = false;
        release();
        out.onStopped(problem == 0 ? null : ctx.getString(problem));
    }

    private void complete() {
        keepWhatWasSaid(partial);
        active = false;
        release();
        Consumer<String> then = whenFinished;
        whenFinished = null;
        if (then != null) then.accept(done);
    }

    private void release() {
        main.removeCallbacks(listen);
        main.removeCallbacks(giveUpWaiting);
        round = null;
        hearing = false;
        if (recognizer != null) {
            try {
                recognizer.cancel();
                recognizer.destroy();
            } catch (RuntimeException e) {
                Log.w(TAG, "recognizer did not close cleanly", e);
            }
            recognizer = null;
        }
    }

    /** One start-to-pause stretch of listening. Late calls from an earlier round are ignored. */
    private final class Round implements RecognitionListener {
        private final long startedAt = SystemClock.elapsedRealtime();

        @Override public void onReadyForSpeech(Bundle params) {
            if (this == round) out.onListening();
        }

        @Override public void onBeginningOfSpeech() {
            if (this == round) hearing = true;
        }

        @Override public void onRmsChanged(float rms) {
            if (this == round) out.onLevel(Math.max(0f, Math.min(1f, (rms + 2f) / 12f)));
        }

        @Override public void onPartialResults(Bundle results) {
            if (this != round) return;
            String heard = first(results);
            if (heard.isEmpty()) return;
            hearing = true;
            partial = heard;
            out.onHeard(text());
        }

        @Override public void onResults(Bundle results) {
            if (this != round) return;
            worked = engines.get(engine);
            retries = 0;
            String heard = first(results);
            if (heard.isEmpty()) heard = partial;   // some recognizers send an empty final result
            quiet = heard.isEmpty() ? quiet + 1 : 0;
            keepWhatWasSaid(heard);
            if (whenFinished != null) {
                complete();
                return;
            }
            out.onHeard(text());
            resume();
        }

        @Override public void onError(int error) {
            if (this != round) return;
            Log.i(TAG, "recognizer error " + error + " from " + engines.get(engine));
            boolean saidSomething = !partial.isEmpty();
            keepWhatWasSaid(partial);
            if (whenFinished != null) {
                complete();
                return;
            }
            switch (error) {
                case SpeechRecognizer.ERROR_NO_MATCH:
                case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                    // Just silence, unless it "timed out" instantly, which means it never listened.
                    if (SystemClock.elapsedRealtime() - startedAt < 250 && ++retries > 3) {
                        nextEngine(R.string.err_other);
                        return;
                    }
                    quiet = saidSomething ? 0 : quiet + 1;
                    resume();
                    return;
                case SpeechRecognizer.ERROR_RECOGNIZER_BUSY:
                case SpeechRecognizer.ERROR_CLIENT:
                case SpeechRecognizer.ERROR_SERVER_DISCONNECTED:
                case SpeechRecognizer.ERROR_TOO_MANY_REQUESTS:
                    if (++retries > 2) {
                        nextEngine(R.string.err_other);
                        return;
                    }
                    release();
                    again(300);
                    return;
                case SpeechRecognizer.ERROR_AUDIO:
                    if (++retries > 2) {
                        fail(R.string.err_mic_busy);
                        return;
                    }
                    release();
                    again(400);
                    return;
                case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                    nextEngine(R.string.err_permission);
                    return;
                case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
                case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                    nextEngine(R.string.err_language);
                    return;
                case SpeechRecognizer.ERROR_NETWORK:
                case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                    nextEngine(R.string.err_network);
                    return;
                default:
                    nextEngine(R.string.err_other);
            }
        }

        private void resume() {
            if (quiet >= MAX_QUIET_ROUNDS) fail(0);
            else again(60);
        }

        @Override public void onEndOfSpeech() {}
        @Override public void onBufferReceived(byte[] buffer) {}
        @Override public void onEvent(int type, Bundle params) {}
    }

    private static String first(Bundle b) {
        List<String> all = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        return all == null || all.isEmpty() || all.get(0) == null ? "" : all.get(0).trim();
    }

    /** Recognizers on this phone, best first: Google's two, then the phone's default, then the rest. */
    static List<ComponentName> engines(Context c) {
        PackageManager pm = c.getPackageManager();
        ComponentName preferred = null;
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service");
            preferred = s == null ? null : ComponentName.unflattenFromString(s);
        } catch (SecurityException e) {
            Log.i(TAG, "default recognizer is not readable");
        }
        final ComponentName phoneDefault = preferred;
        List<ComponentName> found = new ArrayList<>();
        for (ResolveInfo r : pm.queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0)) {
            if (r.serviceInfo.exported) found.add(new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name));
        }
        found.sort((a, b) -> Integer.compare(rank(pm, a, phoneDefault), rank(pm, b, phoneDefault)));
        return found;
    }

    private static int rank(PackageManager pm, ComponentName e, ComponentName phoneDefault) {
        String pkg = e.getPackageName();
        int rank = pkg.equals(GOOGLE_APP) ? 10 : pkg.equals(GOOGLE_SPEECH) ? 20 : 40;
        if (e.equals(phoneDefault)) rank -= pkg.startsWith("com.google.") ? 15 : 10;
        // A recognizer without the microphone permission cannot work until the user grants it.
        if (pm.checkPermission(Manifest.permission.RECORD_AUDIO, pkg) != PackageManager.PERMISSION_GRANTED) rank += 100;
        return rank;
    }
}

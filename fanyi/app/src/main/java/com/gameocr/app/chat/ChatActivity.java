package com.gameocr.app.chat;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.os.ParcelFileDescriptor;
import com.gameocr.app.R;

import java.io.OutputStream;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.util.Base64;
import android.content.ComponentName;
import android.content.pm.ResolveInfo;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import java.util.List;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import java.util.ArrayList;
import java.util.Locale;
import android.os.PowerManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.view.View;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.widget.FrameLayout;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** zlc 全能翻譯: the 譯聊 chat screen, ported from the chat/ module (same rooms and protocol, so it talks with 譯聊 users). */
public class ChatActivity extends Activity {
    static final String CH_MSG = "chat_messages";
    static final String CH_MSG_SILENT = "chat_messages_silent";
    private WebView web;
    private FrameLayout root;
    private int notifSeq = 0;
    private static final int PICK_FILE = 42;
    private ValueCallback<Uri[]> fileCallback;
    private View fullView;
    private WebChromeClient.CustomViewCallback fullCallback;
    private static final int MIC_PERMISSION = 2;
    private PermissionRequest pendingMic;
    private static final int SR_PERMISSION = 3;
    private static final int SR_DIALOG = 4;
    private String dialogId;
    private String srUsing = "default";

    // ---- speech recognition (hold-to-talk and call captions) ----
    private SpeechRecognizer recognizer;
    private String srId, srLocale;
    private boolean srOn, srQuiet, srMuted, srListening;
    private String[] pendingSr;
    // ---- read aloud ----
    private TextToSpeech tts;
    private boolean ttsReady;
    private final ArrayList<String[]> ttsQueue = new ArrayList<>();

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);
        web.setBackgroundColor(getColor(R.color.apricot_bg));
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) { syncBars(); }
        });
        web.setWebChromeClient(new WebChromeClient() {
            // lets <input type="file"> open the phone's photo / video picker
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    Intent i = params.createIntent();
                    if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                    startActivityForResult(i, PICK_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }

            // full-screen video playback
            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullView != null) { callback.onCustomViewHidden(); return; }
                fullView = view;
                fullCallback = callback;
                view.setBackgroundColor(Color.BLACK);
                ((FrameLayout) getWindow().getDecorView()).addView(view, new FrameLayout.LayoutParams(-1, -1));
                // full screen: hide the system bars and let the phone turn sideways for landscape videos
                getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
            }

            @Override
            public void onHideCustomView() {
                exitFullscreen();
            }

            // microphone for voice calls
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    boolean audio = false;
                    for (String r : request.getResources()) if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) audio = true;
                    if (!audio) { request.deny(); return; }
                    if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
                    } else {
                        if (pendingMic != null) pendingMic.deny();
                        pendingMic = request;
                        requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, MIC_PERMISSION);
                    }
                });
            }
        });
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(this), "Android");
        root = new FrameLayout(this);
        root.addView(web, new FrameLayout.LayoutParams(-1, -1));
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                android.graphics.Insets i = insets.getInsets(android.view.WindowInsets.Type.systemBars() | android.view.WindowInsets.Type.ime());
                v.setPadding(i.left, i.top, i.right, i.bottom);
                return android.view.WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        setContentView(root);
        paintBars(isNight());
        createChannels();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl("file:///android_asset/chat/index.html");
        }
    }

    private boolean isNight() {
        return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Colours the bar areas like the page: cream (or warm dark) on top, the sunrise wash at the bottom. */
    private void paintBars(boolean dark) {
        if (fullView != null) return;
        int top = dark ? 0xFF1D1916 : 0xFFFBF6EF;
        // before Android 8.1 the navigation buttons are always white, so they need a darker bar
        boolean lightNav = !dark && Build.VERSION.SDK_INT >= 27;
        int bottom = lightNav ? 0xFFFFB37E : 0xFF5A2D14;
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[]{top, top, top, bottom, bottom, bottom}));
        getWindow().setStatusBarColor(top);
        getWindow().setNavigationBarColor(bottom);
        View decor = getWindow().getDecorView();
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        int flags = decor.getSystemUiVisibility() & ~light;
        if (!dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (lightNav) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(flags);
    }

    /** Asks the page whether it shows its light or dark look, so the bars always match it. */
    private void syncBars() {
        web.evaluateJavascript("matchMedia('(prefers-color-scheme: dark)').matches", r -> paintBars("true".equals(r)));
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        getTheme().applyStyle(R.style.Theme_Fanyi_Chat, true); // light or dark variant, which the page follows
        super.onConfigurationChanged(c);
        web.setBackgroundColor(getColor(R.color.apricot_bg));
        web.postDelayed(this::syncBars, 250);
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = getSystemService(NotificationManager.class);
        NotificationChannel loud = new NotificationChannel(CH_MSG, "新消息 New messages", NotificationManager.IMPORTANCE_HIGH);
        loud.enableVibration(true);
        nm.createNotificationChannel(loud);
        NotificationChannel quiet = new NotificationChannel(CH_MSG_SILENT, "新消息（静音）Silent", NotificationManager.IMPORTANCE_LOW);
        quiet.setSound(null, null);
        nm.createNotificationChannel(quiet);
        NotificationChannel keep = new NotificationChannel(ChatKeepAliveService.CHANNEL, "保持在线 Stay online", NotificationManager.IMPORTANCE_LOW);
        keep.setShowBadge(false);
        nm.createNotificationChannel(keep);
    }

    private void exitFullscreen() {
        if (fullView == null) return;
        ((FrameLayout) getWindow().getDecorView()).removeView(fullView);
        fullView = null;
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        paintBars(isNight());
        syncBars();
        setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        if (fullCallback != null) fullCallback.onCustomViewHidden();
        fullCallback = null;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == SR_PERMISSION && pendingSr != null) {
            String[] p = pendingSr;
            pendingSr = null;
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) srBegin(p[0], p[1], "1".equals(p[2]));
            else srEmit(p[0], "error", "perm", true);
            srEmit(p[0], "end", null, false);
            return;
        }
        if (requestCode == MIC_PERMISSION && pendingMic != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED)
                pendingMic.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});
            else pendingMic.deny();
            pendingMic = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SR_DIALOG && dialogId != null) {
            String id = dialogId;
            dialogId = null;
            ArrayList<String> r = data == null ? null : data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
            if (resultCode == RESULT_OK && r != null && !r.isEmpty()) srEmit(id, "final", r.get(0), false);
            else srEmit(id, "error", resultCode == RESULT_CANCELED ? "cancel" : String.valueOf(resultCode), false);
            srEmit(id, "end", null, false);
            return;
        }
        if (requestCode != PICK_FILE || fileCallback == null) return;
        Uri[] result = null;
        if (resultCode == RESULT_OK && data != null) {
            if (data.getClipData() != null) {
                int n = data.getClipData().getItemCount();
                result = new Uri[n];
                for (int i = 0; i < n; i++) result[i] = data.getClipData().getItemAt(i).getUri();
            } else if (data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
        }
        fileCallback.onReceiveValue(result);
        fileCallback = null;
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (web != null) web.evaluateJavascript("window.__appVisible=true;window.onAppVisible&&window.onAppVisible()", null);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        for (int i = 0; i < 50; i++) nm.cancel(1000 + i);
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (web != null) web.evaluateJavascript("window.__appVisible=false", null);
    }

    @Override
    protected void onDestroy() {
        srOn = false;
        unmuteBeeps();
        if (recognizer != null) { try { recognizer.destroy(); } catch (Exception ignored) { } recognizer = null; }
        if (tts != null) { try { tts.shutdown(); } catch (Exception ignored) { } tts = null; }
        if (isFinishing()) stopService(new Intent(this, ChatKeepAliveService.class));
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        if (fullView != null) { exitFullscreen(); return; }
        web.evaluateJavascript("window.onAndroidBack ? window.onAndroidBack() : false", v -> {
            if ("true".equals(v)) return;
            if ("\"bg\"".equals(v)) { moveTaskToBack(true); return; }
            ChatActivity.super.onBackPressed();
        });
    }


    /* ================= speech recognition ================= */
    // The phone's recognizer (usually Google's) stops after each sentence; while srOn it is started again
    // so speech keeps turning into text until the page says stop.
    private void srEmit(String id, String kind, String a, boolean b) {
        final String js = "window.__sr&&__sr(" + JSONObject.quote(id) + "," + JSONObject.quote(kind) + ","
                + (a == null ? "null" : JSONObject.quote(a)) + "," + b + ")";
        web.post(() -> web.evaluateJavascript(js, null));
    }

    private Intent srIntent() {
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, srLocale);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, srLocale);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L);
        i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L);
        return i;
    }

    private void srBegin(String id, String locale, boolean quiet) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            srEmit(id, "error", "unavailable", true);
            srEmit(id, "end", null, false);
            return;
        }
        if (recognizer == null) {
            ComponentName svc = pickRecognizer();
            srUsing = svc == null ? "default" : svc.flattenToShortString();
            recognizer = svc == null ? SpeechRecognizer.createSpeechRecognizer(this) : SpeechRecognizer.createSpeechRecognizer(this, svc);
            recognizer.setRecognitionListener(new RecognitionListener() {
                @Override public void onReadyForSpeech(Bundle b) { }
                @Override public void onBeginningOfSpeech() { }
                @Override public void onRmsChanged(float v) { }
                @Override public void onBufferReceived(byte[] bytes) { }
                @Override public void onEndOfSpeech() { }
                @Override public void onEvent(int t, Bundle b) { }

                @Override
                public void onPartialResults(Bundle b) {
                    ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (r != null && !r.isEmpty() && srId != null) srEmit(srId, "partial", r.get(0), false);
                }

                @Override
                public void onResults(Bundle b) {
                    srListening = false;
                    ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if (r != null && !r.isEmpty() && srId != null) srEmit(srId, "final", r.get(0), false);
                    srNext(0);
                }

                @Override
                public void onError(int code) {
                    srListening = false;
                    if (srId == null) return;
                    boolean fatal = code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                            || (Build.VERSION.SDK_INT >= 31 && (code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                            || code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE));
                    srEmit(srId, "error", String.valueOf(code), fatal);
                    if (fatal) srOn = false;
                    srNext(code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY ? 600 : code == SpeechRecognizer.ERROR_AUDIO ? 900 : 150);
                }
            });
        }
        srId = id;
        srLocale = locale;
        srQuiet = quiet;
        srOn = true;
        if (quiet) muteBeeps();
        srListen();
    }

    /** Google's recognizer if the phone has it; otherwise the phone's default. */
    private ComponentName pickRecognizer() {
        try {
            List<ResolveInfo> l = getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0);
            for (String pkg : new String[]{"com.google.android.googlequicksearchbox", "com.google.android.tts", "com.google.android.as"}) {
                for (ResolveInfo r : l) {
                    if (r.serviceInfo != null && pkg.equals(r.serviceInfo.packageName))
                        return new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private void srListen() {
        if (!srOn || recognizer == null) return;
        try {
            if (srListening) recognizer.cancel();
            recognizer.startListening(srIntent());
            srListening = true;
        } catch (Exception e) {
            srNext(800);
        }
    }

    /** After one sentence: listen again, or tell the page the session is over. */
    private void srNext(long delay) {
        if (srOn) {
            web.postDelayed(this::srListen, delay);
        } else if (srId != null) {
            String id = srId;
            srId = null;
            unmuteBeeps();
            srEmit(id, "end", null, false);
        }
    }

    // The recognizer beeps every time it starts; during call captions that would happen every few seconds.
    @SuppressWarnings("deprecation")
    private void muteBeeps() {
        if (srMuted || Build.VERSION.SDK_INT < 23) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        for (int st : new int[]{AudioManager.STREAM_MUSIC, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION}) {
            try { am.adjustStreamVolume(st, AudioManager.ADJUST_MUTE, 0); } catch (Exception ignored) { }
        }
        srMuted = true;
    }

    private void unmuteBeeps() {
        if (!srMuted || Build.VERSION.SDK_INT < 23) return;
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            for (int st : new int[]{AudioManager.STREAM_MUSIC, AudioManager.STREAM_SYSTEM, AudioManager.STREAM_NOTIFICATION}) {
                try { am.adjustStreamVolume(st, AudioManager.ADJUST_UNMUTE, 0); } catch (Exception ignored) { }
            }
        }
        srMuted = false;
    }

    /* ================= voice message to text ================= */
    // Android 13+ can hand a recording to the speech recognizer instead of the microphone, so a voice
    // message is sent first and turned into text afterwards. Tries Google's recognizer, then the on-device
    // one, then the phone's default; the text comes back through window.__srpcm[id].
    private void pcmEmit(String id, String kind, String a) {
        final String js = "window.__srpcm&&__srpcm[" + JSONObject.quote(id) + "]&&__srpcm[" + JSONObject.quote(id) + "]("
                + JSONObject.quote(kind) + "," + (a == null ? "null" : JSONObject.quote(a)) + ")";
        web.post(() -> web.evaluateJavascript(js, null));
    }

    private final java.util.HashMap<String, StringBuilder> pcmErrs = new java.util.HashMap<>();

    private void pcmDone(String id, String text) {
        StringBuilder e = pcmErrs.remove(id);
        if (text == null && e != null && e.length() > 0) pcmEmit(id, "err", e.toString());
        if (text != null) pcmEmit(id, "final", text);
        pcmEmit(id, "end", null);
    }

    private void pcmRecognize(String id, String locale, byte[] pcm, int step) {
        if (Build.VERSION.SDK_INT < 33) { pcmErrs.put(id, new StringBuilder("A" + Build.VERSION.SDK_INT)); pcmDone(id, null); return; }
        if (!pcmErrs.containsKey(id)) pcmErrs.put(id, new StringBuilder());
        SpeechRecognizer r = null;
        for (int k = step; k < 4 && r == null; k++, step = k) {
            try {
                if (k <= 1) { ComponentName c = pickRecognizer(); if (c != null) r = SpeechRecognizer.createSpeechRecognizer(this, c); }
                else if (k == 2) { if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) r = SpeechRecognizer.createOnDeviceSpeechRecognizer(this); }
                else if (SpeechRecognizer.isRecognitionAvailable(this)) r = SpeechRecognizer.createSpeechRecognizer(this);
            } catch (Exception ignored) { r = null; }
        }
        if (r == null) { pcmDone(id, null); return; }
        final SpeechRecognizer rec = r;
        final int next = step;
        final StringBuilder text = new StringBuilder();
        final boolean[] done = {false};
        final Runnable finish = () -> {
            if (done[0]) return;
            done[0] = true;
            web.postDelayed(() -> { try { rec.destroy(); } catch (Exception ignored) { } }, 3000);
            String t = text.toString().trim();
            if (!t.isEmpty()) pcmDone(id, t);
            else pcmRecognize(id, locale, pcm, next);
        };
        rec.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { }
            @Override public void onBeginningOfSpeech() { }
            @Override public void onRmsChanged(float v) { }
            @Override public void onBufferReceived(byte[] bytes) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onEvent(int t, Bundle b) { }
            @Override public void onPartialResults(Bundle b) { }
            private void add(Bundle b) {
                ArrayList<String> l = b == null ? null : b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (l != null && !l.isEmpty() && !l.get(0).trim().isEmpty()) {
                    boolean cjk = locale.startsWith("zh") || locale.startsWith("ja");
                    if (text.length() > 0 && !cjk) text.append(' ');
                    text.append(l.get(0).trim());
                }
            }
            @Override public void onSegmentResults(Bundle b) { add(b); }
            @Override public void onEndOfSegmentedSession() { finish.run(); }
            @Override public void onResults(Bundle b) { add(b); finish.run(); }
            @Override public void onError(int code) {
                StringBuilder e = pcmErrs.get(id);
                if (e != null) e.append(e.length() > 0 ? "," : "").append(next - 1).append(':').append(code);
                // language pack missing on this phone: ask the recognizer to download it for next time
                if (code == SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE || code == SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED) {
                    try {
                        Intent d = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                        d.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale);
                        rec.triggerModelDownload(d);
                    } catch (Exception ignored) { }
                }
                finish.run();
            }
        });
        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale);
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0]);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT);
            i.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, 16000);
            if (next == 1) i.putExtra(RecognizerIntent.EXTRA_SEGMENTED_SESSION, RecognizerIntent.EXTRA_AUDIO_SOURCE);
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
            rec.startListening(i);
            new Thread(() -> {
                try (OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                    out.write(pcm);
                    out.write(new byte[16000 * 2]); // a second of silence so the last words are finished
                } catch (Exception ignored) {
                }
                try { pipe[0].close(); } catch (Exception ignored) { }
            }).start();
            web.postDelayed(finish, 25000 + pcm.length / 32);
        } catch (Exception e) {
            finish.run();
        }
    }

    /* ================= read aloud ================= */
    private void ttsEmit(String id, String kind, String info) {
        final String js = "window.__tts&&__tts(" + JSONObject.quote(id) + "," + JSONObject.quote(kind) + ","
                + (info == null ? "null" : JSONObject.quote(info)) + ")";
        web.post(() -> web.evaluateJavascript(js, null));
    }

    private void ttsRun(String id, String text, String locale) {
        int r = tts.setLanguage(Locale.forLanguageTag(locale));
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
            ttsEmit(id, "err", "nolang");
            return;
        }
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        boolean inCall = am != null && am.getMode() == AudioManager.MODE_IN_COMMUNICATION;
        tts.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(inCall ? AudioAttributes.USAGE_VOICE_COMMUNICATION : AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
        Bundle p = new Bundle();
        p.putString(TextToSpeech.Engine.KEY_PARAM_UTTERANCE_ID, id);
        if (tts.speak(text, TextToSpeech.QUEUE_ADD, p, id) != TextToSpeech.SUCCESS) ttsEmit(id, "err", "speak");
    }

    class Bridge {
        private final Context ctx;
        Bridge(Context c) { ctx = c; }


        /** Turns a recorded voice message (16 kHz mono 16-bit PCM, base64) into text. */
        @JavascriptInterface
        public void srPcm(String id, String locale, String base64) {
            final byte[] pcm;
            try { pcm = Base64.decode(base64, Base64.DEFAULT); } catch (Exception e) { pcmEmit(id, "end", null); return; }
            runOnUiThread(() -> pcmRecognize(id, locale, pcm, 0));
        }

        /** Which recognizer is used and which ones the phone has (shown in settings to help find problems). */
        @JavascriptInterface
        public String srInfo() {
            JSONArray a = new JSONArray();
            try {
                for (ResolveInfo r : getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), 0))
                    if (r.serviceInfo != null) a.put(r.serviceInfo.packageName);
            } catch (Exception ignored) {
            }
            JSONObject o = new JSONObject();
            try {
                ComponentName c = pickRecognizer();
                o.put("using", recognizer != null ? srUsing : (c == null ? "default" : c.flattenToShortString()));
                o.put("def", Settings.Secure.getString(getContentResolver(), "voice_recognition_service"));
                o.put("services", a);
            } catch (Exception ignored) {
            }
            return o.toString();
        }

        @JavascriptInterface
        public boolean srDialogAvailable() {
            try {
                return !getPackageManager().queryIntentActivities(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH), 0).isEmpty();
            } catch (Exception e) {
                return false;
            }
        }

        /** The phone's own voice input window; the text comes back through window.__sr like the recognizer. */
        @JavascriptInterface
        public void srDialog(String id, String locale, String prompt) {
            runOnUiThread(() -> {
                Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, locale);
                i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, locale);
                i.putExtra(RecognizerIntent.EXTRA_PROMPT, prompt);
                i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
                dialogId = id;
                try {
                    startActivityForResult(i, SR_DIALOG);
                } catch (Exception e) {
                    dialogId = null;
                    srEmit(id, "error", "nodialog", true);
                    srEmit(id, "end", null, false);
                }
            });
        }

        /* ---- speech recognition: results arrive in window.__sr(id, kind, text, fatal) ---- */
        @JavascriptInterface
        public boolean srAvailable() {
            return SpeechRecognizer.isRecognitionAvailable(ctx);
        }

        @JavascriptInterface
        public void srStart(String id, String locale, boolean quiet) {
            runOnUiThread(() -> {
                if (srId != null && !srId.equals(id)) {
                    String old = srId;
                    srOn = false;
                    srId = null;
                    if (recognizer != null) recognizer.cancel();
                    srListening = false;
                    srEmit(old, "end", null, false);
                }
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    pendingSr = new String[]{id, locale, quiet ? "1" : "0"};
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, SR_PERMISSION);
                    return;
                }
                srBegin(id, locale, quiet);
            });
        }

        /** Stop listening; the last sentence still arrives, then "end". */
        @JavascriptInterface
        public void srStop(String id) {
            runOnUiThread(() -> {
                if (srId == null || !srId.equals(id)) return;
                srOn = false;
                if (recognizer != null && srListening) recognizer.stopListening();
                else srNext(0);
            });
        }

        @JavascriptInterface
        public void srCancel(String id) {
            runOnUiThread(() -> {
                if (srId == null || !srId.equals(id)) return;
                srOn = false;
                srListening = false;
                if (recognizer != null) recognizer.cancel();
                srNext(0);
            });
        }

        /* ---- read aloud: window.__tts(id, "start"|"done"|"err", info) ---- */
        @JavascriptInterface
        public void ttsSpeak(String id, String text, String locale) {
            runOnUiThread(() -> {
                if (tts == null) {
                    ttsQueue.add(new String[]{id, text, locale});
                    tts = new TextToSpeech(ChatActivity.this, status -> {
                        ttsReady = status == TextToSpeech.SUCCESS;
                        if (ttsReady) {
                            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                                @Override public void onStart(String u) { ttsEmit(u, "start", null); }
                                @Override public void onDone(String u) { ttsEmit(u, "done", null); }
                                @Override public void onError(String u) { ttsEmit(u, "err", "speak"); }
                                @Override public void onStop(String u, boolean interrupted) { ttsEmit(u, "done", null); }
                            });
                        }
                        for (String[] q : ttsQueue) {
                            if (ttsReady) ttsRun(q[0], q[1], q[2]);
                            else ttsEmit(q[0], "err", "notts");
                        }
                        ttsQueue.clear();
                    });
                    return;
                }
                if (!ttsReady) { ttsQueue.add(new String[]{id, text, locale}); return; }
                ttsRun(id, text, locale);
            });
        }

        @JavascriptInterface
        public void ttsStop() {
            runOnUiThread(() -> { if (tts != null && ttsReady) tts.stop(); });
        }

        @JavascriptInterface
        public void vibrate(int ms) {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(ms);
        }

        /** The phone's system font scale (1.0 = default). */
        @JavascriptInterface
        public float fontScale() {
            return ctx.getResources().getConfiguration().fontScale;
        }

        /** Plays the phone's default notification sound. */
        @JavascriptInterface
        public void playTone() {
            try {
                Ringtone r = RingtoneManager.getRingtone(ctx, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION));
                if (r != null) r.play();
            } catch (Exception ignored) {
            }
        }

        /** Shows a system notification for a new message (used while the app is in the background). */
        @JavascriptInterface
        public void notify(String title, String body, boolean silent) {
            NotificationManager nm = (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
            Intent it = new Intent(ctx, ChatActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pi = PendingIntent.getActivity(ctx, 1, it, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(ctx, silent ? CH_MSG_SILENT : CH_MSG)
                    : new Notification.Builder(ctx);
            b.setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle(title)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true)
                    .setShowWhen(true)
                    .setWhen(System.currentTimeMillis())
                    .setContentIntent(pi);
            if (Build.VERSION.SDK_INT < 26) {
                b.setPriority(silent ? Notification.PRIORITY_LOW : Notification.PRIORITY_HIGH);
                if (!silent) b.setDefaults(Notification.DEFAULT_ALL);
            }
            nm.notify(1000 + (notifSeq++ % 50), b.build());
        }

        /** Keeps the app alive in the background while the user is in a room. */
        @JavascriptInterface
        public void startKeepAlive(String title, String text) {
            Intent i = new Intent(ctx, ChatKeepAliveService.class).putExtra("title", title).putExtra("text", text);
            try {
                if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
                else ctx.startService(i);
            } catch (Exception ignored) {
            }
        }

        /** Call started or ended: phone-call audio mode, speaker on, and keep the microphone alive in the background. */
        @SuppressWarnings("deprecation")
        @JavascriptInterface
        public void callMode(boolean on, String title, String text) {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                am.setMode(on ? AudioManager.MODE_IN_COMMUNICATION : AudioManager.MODE_NORMAL);
                am.setSpeakerphoneOn(on);
            }
            if (on) {
                Intent i = new Intent(ctx, ChatKeepAliveService.class).putExtra("title", title).putExtra("text", text).putExtra("mic", true);
                try {
                    if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i);
                    else ctx.startService(i);
                } catch (Exception ignored) {
                }
            }
        }

        @SuppressWarnings("deprecation")
        @JavascriptInterface
        public void setSpeaker(boolean on) {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) am.setSpeakerphoneOn(on);
        }

        @JavascriptInterface
        public void stopKeepAlive() {
            ctx.stopService(new Intent(ctx, ChatKeepAliveService.class));
        }

        @JavascriptInterface
        public boolean batteryOk() {
            if (Build.VERSION.SDK_INT < 23) return true;
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isIgnoringBatteryOptimizations(ctx.getPackageName());
        }

        @SuppressLint("BatteryLife")
        @JavascriptInterface
        public void askBattery() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        /** Uploads a voice recording for online speech-to-text (multipart form); answer in window.__httpPostCb[id](status, body). */
        @JavascriptInterface
        public void httpPostAudio(final String id, final String url, final String key, final String base64, final String fieldsJson) {
            if (url == null || !url.startsWith("https://")) return;
            new Thread(() -> {
                int status = 0;
                String body = null;
                HttpURLConnection c = null;
                try {
                    byte[] wav = Base64.decode(base64, Base64.DEFAULT);
                    String b = "----yiliao" + System.currentTimeMillis();
                    ByteArrayOutputStream form = new ByteArrayOutputStream();
                    JSONObject f = new JSONObject(fieldsJson == null ? "{}" : fieldsJson);
                    java.util.Iterator<String> it = f.keys();
                    while (it.hasNext()) {
                        String k = it.next();
                        form.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"" + k + "\"\r\n\r\n" + f.optString(k) + "\r\n").getBytes("UTF-8"));
                    }
                    form.write(("--" + b + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"voice.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes("UTF-8"));
                    form.write(wav);
                    form.write(("\r\n--" + b + "--\r\n").getBytes("UTF-8"));
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(10000);
                    c.setReadTimeout(30000);
                    c.setDoOutput(true);
                    c.setRequestMethod("POST");
                    c.setRequestProperty("Authorization", "Bearer " + key);
                    c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + b);
                    c.setFixedLengthStreamingMode(form.size());
                    try (OutputStream o = c.getOutputStream()) { form.writeTo(o); }
                    status = c.getResponseCode();
                    InputStream in = status < 400 ? c.getInputStream() : c.getErrorStream();
                    if (in != null) {
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        in.close();
                        body = out.toString("UTF-8");
                    }
                } catch (Exception e) {
                    body = String.valueOf(e.getMessage());
                } finally {
                    if (c != null) c.disconnect();
                }
                final String js = "window.__httpPostCb&&__httpPostCb[" + JSONObject.quote(id) + "]&&__httpPostCb[" + JSONObject.quote(id) + "]("
                        + status + "," + (body == null ? "null" : JSONObject.quote(body)) + ")";
                web.post(() -> web.evaluateJavascript(js, null));
            }).start();
        }

        /** The speech-to-text key built into this APK ("" if none). */
        @JavascriptInterface
        public String sttKey() {
            return com.gameocr.app.BuildConfig.GROQ_KEY;
        }

        @JavascriptInterface
        public void openUrl(String url) {
            if (url == null || !url.startsWith("https://")) return;
            runOnUiThread(() -> {
                try { startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) { }
            });
        }

        /** Native JSON POST (Groq chat completions for message translation). Result comes back via window.__httpCb, null on failure. */
        @JavascriptInterface
        public void httpPostJson(final String id, final String url, final String key, final String json) {
            if (url == null || !url.startsWith("https://")) return;
            new Thread(() -> {
                String body = null;
                HttpURLConnection c = null;
                try {
                    byte[] data = (json == null ? "{}" : json).getBytes("UTF-8");
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(20000);
                    c.setDoOutput(true);
                    c.setRequestMethod("POST");
                    if (key != null && !key.isEmpty()) c.setRequestProperty("Authorization", "Bearer " + key);
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                    c.setFixedLengthStreamingMode(data.length);
                    try (OutputStream o = c.getOutputStream()) { o.write(data); }
                    if (c.getResponseCode() == 200) {
                        InputStream in = c.getInputStream();
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        in.close();
                        body = out.toString("UTF-8");
                    }
                } catch (Exception ignored) {
                } finally {
                    if (c != null) c.disconnect();
                }
                final String js = "window.__httpCb && window.__httpCb(" + JSONObject.quote(id) + "," + (body == null ? "null" : JSONObject.quote(body)) + ")";
                web.post(() -> web.evaluateJavascript(js, null));
            }).start();
        }

        /** Native GET used when the page cannot reach a translation service with fetch(). Result comes back via window.__httpCb. */
        @JavascriptInterface
        public void httpGet(final String id, final String url) {
            if (url == null || !url.startsWith("https://")) return;
            new Thread(() -> {
                String body = null;
                HttpURLConnection c = null;
                try {
                    c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(8000);
                    c.setReadTimeout(12000);
                    c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome Mobile Safari/537.36");
                    if (c.getResponseCode() == 200) {
                        InputStream in = c.getInputStream();
                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        in.close();
                        body = out.toString("UTF-8");
                    }
                } catch (Exception ignored) {
                } finally {
                    if (c != null) c.disconnect();
                }
                final String js = "window.__httpCb && window.__httpCb(" + JSONObject.quote(id) + "," + (body == null ? "null" : JSONObject.quote(body)) + ")";
                web.post(() -> web.evaluateJavascript(js, null));
            }).start();
        }
    }
}

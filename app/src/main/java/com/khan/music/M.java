package com.khan.music;

import android.app.Activity;
import android.content.Intent;
import android.media.audiofx.AudioEffect;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import java.util.ArrayList;
import java.util.Locale;
import org.json.JSONObject;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

public class M extends Activity {
    static volatile M inst;
    WebView w;
    SpeechRecognizer rec;
    TextToSpeech tts;
    boolean ttsReady, cmdMode, wakeWanted, visible, pendCmd, pendReq;
    String recLang = "hi-IN", pendLang = "hi-IN", pendingSay;
    long lastRms = 0;
    final Handler uiH = new Handler(Looper.getMainLooper());

    static void js(final String code) {
        final M m = inst;
        if (m == null || m.w == null) return;
        m.runOnUiThread(new Runnable() {
            public void run() { m.w.evaluateJavascript(code, null); }
        });
    }

    class Br {
        @JavascriptInterface
        public String getState() { S s = S.inst; return s == null ? "{}" : s.snap; }

        @JavascriptInterface
        public String getQueue() { S s = S.inst; return s == null ? "[]" : s.qsnap; }

        @JavascriptInterface
        public String getDownloads() { S s = S.inst; return s == null ? "[]" : s.dlJson(); }

        @JavascriptInterface
        public void api(final String kind, final String arg, final int cb) {
            final S s = S.inst;
            if (s != null) s.api(kind, arg, cb);
            else js("__cb(" + cb + ",false,\"service\")");
        }

        @JavascriptInterface
        public void playQueue(final String j, final int n) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setQueue(j, n));
        }

        @JavascriptInterface
        public void playRadio(final String j) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.playRadio(j));
        }

        @JavascriptInterface
        public void playNext(final String j) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.playNext(j));
        }

        @JavascriptInterface
        public void addQueue(final String j) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.addQueue(j));
        }

        @JavascriptInterface
        public void share(final String text) {
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        Intent i = new Intent(Intent.ACTION_SEND);
                        i.setType("text/plain");
                        i.putExtra(Intent.EXTRA_TEXT, text);
                        startActivity(Intent.createChooser(i, "Share"));
                    } catch (Exception e) { }
                }
            });
        }

        @JavascriptInterface
        public void setPref(final String k, final String v) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setPref(k, v));
        }

        @JavascriptInterface
        public void speed(final double f) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setSpeed((float) f));
        }

        @JavascriptInterface
        public void removeAt(final int n) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.removeAt(n));
        }

        @JavascriptInterface
        public void clearNext() {
            final S s = S.inst;
            if (s != null) s.post(() -> s.clearNext());
        }

        @JavascriptInterface
        public String getDlSize() {
            S s = S.inst;
            return s == null ? "0" : String.valueOf(s.dlSize());
        }

        @JavascriptInterface
        public void deleteAllDl() {
            final S s = S.inst;
            if (s != null) s.post(() -> s.deleteAllDl());
        }

        @JavascriptInterface
        public void openEq() {
            final S s = S.inst;
            final int sid = s == null ? 0 : s.audioSession();
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        Intent i = new Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL);
                        i.putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sid);
                        i.putExtra(AudioEffect.EXTRA_PACKAGE_NAME, getPackageName());
                        i.putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC);
                        startActivityForResult(i, 77);
                    } catch (Exception e) {
                        js("toast('Equalizer app nahi mila')");
                    }
                }
            });
        }

        @JavascriptInterface
        public void setVol(final int pct) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setVol(pct));
        }

        @JavascriptInterface
        public void setBoost(final int b) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setBoost(b));
        }

        @JavascriptInterface
        public void moveNext(final int n) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.moveNext(n));
        }

        @JavascriptInterface
        public void listen(final String lang) {
            runOnUiThread(new Runnable() { public void run() { beginRec(true, lang); } });
        }

        @JavascriptInterface
        public void stopListen() {
            runOnUiThread(new Runnable() { public void run() { destroyRec(); } });
        }

        @JavascriptInterface
        public void wake(final boolean on, final String lang) {
            runOnUiThread(new Runnable() {
                public void run() {
                    wakeWanted = on;
                    recLang = lang;
                    if (on) { if (!cmdMode && visible) beginRec(false, lang); }
                    else if (!cmdMode) destroyRec();
                }
            });
        }

        @JavascriptInterface
        public void speakLocal(final String text) {
            runOnUiThread(new Runnable() { public void run() { speakTts(text); } });
        }

        @JavascriptInterface
        public void duck(final boolean on) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.duck(on));
        }

        @JavascriptInterface
        public void playIndex(final int n) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.playAt(n));
        }

        @JavascriptInterface
        public void toggle() {
            final S s = S.inst;
            if (s != null) s.post(() -> s.toggle());
        }

        @JavascriptInterface
        public void next() {
            final S s = S.inst;
            if (s != null) s.post(() -> s.next());
        }

        @JavascriptInterface
        public void prev() {
            final S s = S.inst;
            if (s != null) s.post(() -> s.prev());
        }

        @JavascriptInterface
        public void seek(final double sec) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.seek((long) (sec * 1000)));
        }

        @JavascriptInterface
        public void shuffle(final boolean b) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setShuffle(b));
        }

        @JavascriptInterface
        public void repeat(final boolean b) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.setRepeat(b));
        }

        @JavascriptInterface
        public void sleep(final int min) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.sleep(min));
        }

        @JavascriptInterface
        public void refresh() {
            final S s = S.inst;
            if (s != null) s.post(() -> s.push());
        }

        @JavascriptInterface
        public void download(final String id, final String t, final String by, final String d) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.download(id, t, by, d));
        }

        @JavascriptInterface
        public void removeDl(final String id) {
            final S s = S.inst;
            if (s != null) s.post(() -> s.removeDl(id));
        }

        @JavascriptInterface
        public String getKv(String k) {
            return getSharedPreferences("khan", MODE_PRIVATE).getString("kv_" + k, "");
        }

        @JavascriptInterface
        public void setKv(String k, String v) {
            getSharedPreferences("khan", MODE_PRIVATE).edit().putString("kv_" + k, v).apply();
        }

        @JavascriptInterface
        public void openUrl(final String u) {
            if (u == null || !u.startsWith("https://")) return;
            runOnUiThread(new Runnable() {
                public void run() {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(u)));
                    } catch (Exception e) { }
                }
            });
        }
    }

    // ---------------- voice (speech recognition + fallback TTS) ----------------

    boolean ensureMic(boolean cmd, String lang) {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission("android.permission.RECORD_AUDIO") != PackageManager.PERMISSION_GRANTED) {
            pendCmd = cmd;
            pendLang = lang;
            pendReq = true;
            requestPermissions(new String[]{"android.permission.RECORD_AUDIO"}, 7);
            return false;
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int rc, String[] p, int[] g) {
        if (rc == 7 && pendReq) {
            pendReq = false;
            if (g.length > 0 && g[0] == PackageManager.PERMISSION_GRANTED) beginRec(pendCmd, pendLang);
            else js("window.voiceError&&voiceError(9)");
        }
    }

    static boolean hasWake(String t) {
        String s = t.toLowerCase();
        String[] w = {"hey khan", "hello khan", "hi khan", "ok khan", "okay khan", "hey khan music",
            "हे खान", "हेलो खान", "हैलो खान", "ओके खान", "हाय खान", "अरे खान", "हे खां", "हेलो खां"};
        for (String x : w) if (s.contains(x)) return true;
        return false;
    }

    void destroyRec() {
        if (rec != null) {
            try { rec.cancel(); rec.destroy(); } catch (Exception e) { }
            rec = null;
        }
        cmdMode = false;
    }

    void restartWake() {
        uiH.postDelayed(new Runnable() {
            public void run() { if (wakeWanted && !cmdMode && visible && rec == null) beginRec(false, recLang); }
        }, 400);
    }

    void beginRec(final boolean cmd, String lang) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { js("window.voiceError&&voiceError(-1)"); return; }
        if (!ensureMic(cmd, lang)) return;
        if (rec != null) { try { rec.cancel(); rec.destroy(); } catch (Exception e) { } rec = null; }
        cmdMode = cmd;
        recLang = lang;
        rec = SpeechRecognizer.createSpeechRecognizer(this);
        rec.setRecognitionListener(new RecognitionListener() {
            public void onReadyForSpeech(Bundle b) { if (cmd) js("window.voiceState&&voiceState('listen')"); }
            public void onBeginningOfSpeech() { }
            public void onRmsChanged(float v) {
                long now = System.currentTimeMillis();
                if (cmd && now - lastRms > 90) { lastRms = now; js("window.voiceLevel&&voiceLevel(" + v + ")"); }
            }
            public void onBufferReceived(byte[] b) { }
            public void onEndOfSpeech() { }
            public void onEvent(int t, Bundle b) { }
            public void onError(int code) {
                if (cmd) {
                    cmdMode = false;
                    js("window.voiceError&&voiceError(" + code + ")");
                } else if (code != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    destroyRec();
                    restartWake();
                }
            }
            public void onPartialResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r == null || r.isEmpty()) return;
                String t = r.get(0);
                if (cmd) {
                    js("window.voicePartial&&voicePartial(" + JSONObject.quote(t) + ")");
                } else if (hasWake(t)) {
                    destroyRec();
                    js("window.wakeHit&&wakeHit(" + JSONObject.quote(t) + ")");
                }
            }
            public void onResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                String t = (r == null || r.isEmpty()) ? "" : r.get(0);
                if (cmd) {
                    cmdMode = false;
                    js("window.voiceResult&&voiceResult(" + JSONObject.quote(t) + ")");
                } else if (hasWake(t)) {
                    destroyRec();
                    js("window.wakeHit&&wakeHit(" + JSONObject.quote(t) + ")");
                } else {
                    destroyRec();
                    restartWake();
                }
            }
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
        rec.startListening(i);
    }

    void speakTts(String text) {
        if (tts == null) {
            pendingSay = text;
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                public void onInit(int st) {
                    if (st == TextToSpeech.SUCCESS) {
                        ttsReady = true;
                        tts.setLanguage(new Locale("hi", "IN"));
                        if (pendingSay != null) { tts.speak(pendingSay, TextToSpeech.QUEUE_FLUSH, null, "khan"); pendingSay = null; }
                    }
                }
            });
            return;
        }
        if (ttsReady) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "khan"); else pendingSay = text;
    }

    void handleIntent(Intent i) {
        if (i != null && "com.khan.music.VOICE".equals(i.getAction())) {
            uiH.postDelayed(new Runnable() {
                public void run() { js("window.voiceReq&&voiceReq()"); }
            }, 700);
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleIntent(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        if (wakeWanted && !cmdMode && rec == null) beginRec(false, recLang);
    }

    @Override
    protected void onPause() {
        visible = false;
        destroyRec();
        super.onPause();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        inst = this;
        getWindow().setStatusBarColor(0xFF0A0A0F);
        getWindow().setNavigationBarColor(0xFF0A0A0F);
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        }
        startForegroundService(new Intent(this, S.class));
        w = new WebView(this);
        w.setBackgroundColor(0xFF0A0A0F);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        w.addJavascriptInterface(new Br(), "Android");
        w.setWebViewClient(new WebViewClient());
        w.setWebChromeClient(new WebChromeClient());
        setContentView(w);
        w.loadUrl("file:///android_asset/index.html");
        handleIntent(getIntent());
    }

    @Override
    public void onBackPressed() {
        if (w == null) { moveTaskToBack(true); return; }
        w.evaluateJavascript("(window.bk&&bk())?1:0", new ValueCallback<String>() {
            public void onReceiveValue(String v) {
                if (!"1".equals(v)) moveTaskToBack(true);
            }
        });
    }

    @Override
    protected void onDestroy() {
        if (inst == this) inst = null;
        destroyRec();
        if (tts != null) { try { tts.shutdown(); } catch (Exception e) { } }
        super.onDestroy();
    }
}

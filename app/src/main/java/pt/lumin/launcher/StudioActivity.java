package pt.lumin.launcher;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * LUMIN Estúdio — módulos web dentro do launcher (Webcraft ao vivo, Filmes, Emergência, Money, Ementas, Music, PDFs, Histórias, APKs).
 * Original: LUMIN — launcher/app Android. A interface vive em assets/index.html (WebView);
 * esta classe dá-lhe acesso nativo: apps instaladas, telefone, SMS, voz, ficheiros.
 */
public class StudioActivity extends Activity {
    private static final String HOST = "appassets.androidplatform.net";
    private static final int REQ_MIC = 7;
    private WebView web;
    private StudioChrome chrome;
    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private String pendingLang = "pt-PT";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        web = new WebView(this);
        web.setBackgroundColor(0xFF07070B);
        setContentView(web);

        StudioChrome.setup(this, web);
        web.getSettings().setAllowFileAccess(false);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .setDomain(HOST)
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (HOST.equals(u.getHost())) return false;
                String sc = u.getScheme() == null ? "" : u.getScheme();
                if (sc.equals("http") || sc.equals("https")) {
                    if (!false && r.isForMainFrame()) return false; // apps da fábrica navegam dentro da app
                    if (isExternal(u)) openExternal(u);
                    else WebAppActivity.Companion.open(StudioActivity.this, u.toString(), "LUMIN");
                    return true;
                }
                openExternal(u);
                return true;
            }
        });
        chrome = new StudioChrome(this);
        web.setWebChromeClient(chrome);
        web.addJavascriptInterface(new Bridge(), "LuminNative");
        String view = getIntent().getStringExtra("view");
        web.loadUrl("https://" + HOST + "/assets/estudio/index.html" + (pt.lumin.launcher.BuildConfig.HEALTH ? "" : "?nosos=1&nofin=1") + (view == null ? "" : "#" + view));

        tts = new TextToSpeech(this, st -> {
            if (st == TextToSpeech.SUCCESS) tts.setLanguage(new Locale("pt", "PT"));
        });
    }

    private void openExternal(Uri u) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, u);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (ActivityNotFoundException ignored) { }
    }

    private void js(final String code) {
        runOnUiThread(() -> web.evaluateJavascript(code, null));
    }

    private static String q(String s) {
        return JSONObject.quote(s == null ? "" : s);
    }

    @Override
    public void onBackPressed() {
        if (chrome.exitFullscreen()) return;
        web.evaluateJavascript("window.luminBack&&window.luminBack()", v -> {
            if (!"true".equals(v)) {
                if (web.canGoBack()) web.goBack();
                else if (!false) StudioActivity.super.onBackPressed();
            }
        });
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String v = intent.getStringExtra("view");
        if (v != null) js("window.go&&go(" + q(v) + ")");
    }

    /** Abre o Estúdio LUMIN (opcionalmente num módulo: films, sos, money, menu, music, web, img, story, pdf, apk, chat). */
    public static void open(Context ctx, String view) {
        Intent i = new Intent(ctx, StudioActivity.class);
        if (view != null) i.putExtra("view", view);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        ctx.startActivity(i);
    }

    static boolean isExternal(Uri u) {
        String s = u.toString().toLowerCase();
        String h = u.getHost() == null ? "" : u.getHost();
        return s.endsWith(".apk") || h.endsWith("githubusercontent.com") || s.contains("/releases/download/")
                || h.contains("play.google.com") || h.contains("wa.me") || h.contains("whatsapp.com");
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (recognizer != null) recognizer.destroy();
        super.onDestroy();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] res) {
        chrome.onPermission(code, res);
        if (code == REQ_MIC) {
            if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startListening(pendingLang);
            else js("window.luminOnSpeechError&&luminOnSpeechError('sem permissão de microfone')");
        }
    }

    @Override
    protected void onActivityResult(int c, int r, Intent d) { chrome.onResult(c, r, d); }

    private void startListening(String lang) {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            js("window.luminOnSpeechError&&luminOnSpeechError('reconhecimento de voz indisponível')");
            return;
        }
        if (recognizer == null) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(new RecognitionListener() {
                public void onResults(Bundle r) {
                    ArrayList<String> m = r.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    String t = (m != null && !m.isEmpty()) ? m.get(0) : "";
                    js("window.luminOnSpeech&&luminOnSpeech(" + q(t) + ")");
                }
                public void onError(int e) { js("window.luminOnSpeechError&&luminOnSpeechError('código " + e + "')"); }
                public void onReadyForSpeech(Bundle p) { }
                public void onBeginningOfSpeech() { }
                public void onRmsChanged(float v) { }
                public void onBufferReceived(byte[] b) { }
                public void onEndOfSpeech() { }
                public void onPartialResults(Bundle p) { }
                public void onEvent(int t, Bundle p) { }
            });
        }
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
        recognizer.startListening(i);
    }

    /** Métodos chamados a partir do JavaScript (window.LuminNative). */
    public class Bridge {
        @JavascriptInterface public boolean isLauncher() { return false; }

        /** Chave de IA já configurada no launcher (⚙ Cérebro), para o Estúdio não pedir outra vez. */
        @JavascriptInterface
        public String hostKey() {
            return getSharedPreferences("lumin", MODE_PRIVATE).getString("api_key", "");
        }

        @JavascriptInterface public void close() { runOnUiThread(StudioActivity.this::finish); }

        @JavascriptInterface
        public String getApps() {
            PackageManager pm = getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
            List<JSONObject> out = new ArrayList<>();
            for (ResolveInfo r : list) {
                String pkg = r.activityInfo.packageName;
                if (pkg.equals(getPackageName())) continue;
                try {
                    JSONObject o = new JSONObject();
                    o.put("label", r.loadLabel(pm).toString());
                    o.put("pkg", pkg);
                    out.add(o);
                } catch (Exception ignored) { }
            }
            Collections.sort(out, (a, c) -> a.optString("label").compareToIgnoreCase(c.optString("label")));
            return new JSONArray(out).toString();
        }

        @JavascriptInterface
        public String getIcon(String pkg) {
            try {
                Drawable d = getPackageManager().getApplicationIcon(pkg);
                int sz = 96;
                Bitmap bm = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bm);
                d.setBounds(0, 0, sz, sz);
                d.draw(c);
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                bm.compress(Bitmap.CompressFormat.PNG, 100, o);
                return "data:image/png;base64," + Base64.encodeToString(o.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean isInstalled(String pkg) {
            return getPackageManager().getLaunchIntentForPackage(pkg) != null;
        }

        @JavascriptInterface
        public void launch(String pkg) {
            Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
            if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); }
        }

        @JavascriptInterface public void openUrl(String url) { openExternal(Uri.parse(url)); }

        /** Agentes LUMIN sem internet: a IA instalada no telemóvel. */
        @JavascriptInterface public boolean localReady() { return LocalAi.ready(StudioActivity.this); }

        @JavascriptInterface
        public void localAsk(final String id, String system, String prompt) {
            LocalAi.ask(StudioActivity.this, system, prompt, (text, done, err) -> runOnUiThread(() -> {
                if (web == null) return;
                String js = done
                        ? "window.__localDone(" + JSONObject.quote(id) + "," + JSONObject.quote(text) + "," + (err == null ? "null" : JSONObject.quote(err)) + ")"
                        : "window.__localTok(" + JSONObject.quote(id) + "," + JSONObject.quote(text) + ")";
                web.evaluateJavascript(js, null);
            }));
        }

        @JavascriptInterface
        public void openInApp(String url, String title) {
            Uri u = Uri.parse(url);
            if (isExternal(u)) openExternal(u);
            else runOnUiThread(() -> WebAppActivity.Companion.open(StudioActivity.this, url, title == null || title.isEmpty() ? "LUMIN" : title));
        }

        /** Lê texto de um URL sem restrições CORS (ex.: legendas). Corre fora da UI thread. */
        @JavascriptInterface
        public String fetchText(String url) {
            try {
                java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                c.setInstanceFollowRedirects(true);
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                try (java.io.InputStream in = c.getInputStream()) {
                    ByteArrayOutputStream o = new ByteArrayOutputStream();
                    byte[] buf = new byte[16384];
                    int n;
                    while ((n = in.read(buf)) > 0 && o.size() < 4_000_000) o.write(buf, 0, n);
                    return o.toString("UTF-8");
                }
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public boolean torch(boolean on) {
            try {
                CameraManager cm = (CameraManager) getSystemService(CAMERA_SERVICE);
                for (String id : cm.getCameraIdList()) {
                    Boolean f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (f != null && f) { cm.setTorchMode(id, on); return true; }
                }
            } catch (Exception ignored) { }
            return false;
        }

        @JavascriptInterface
        @SuppressWarnings("deprecation")
        public void vibrate(int ms) {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(ms);
        }

        @JavascriptInterface
        public void share(String text) {
            Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text);
            Intent c = Intent.createChooser(i, "Partilhar");
            c.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(c);
        }

        @JavascriptInterface
        public void dial(String number) {
            Intent i = new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + (number == null ? "" : number)));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception ignored) { }
        }

        @JavascriptInterface
        public void sms(String number, String body) {
            Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + (number == null ? "" : number)));
            if (body != null && !body.isEmpty()) i.putExtra("sms_body", body);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) {
                Intent m = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_MESSAGING);
                m.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(m); } catch (Exception ignored) { }
            }
        }

        @JavascriptInterface
        public void openHomeSettings() {
            Intent i = new Intent(Settings.ACTION_HOME_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) { startActivity(new Intent(Settings.ACTION_SETTINGS)); }
        }

        @JavascriptInterface
        public void speak(String text) {
            if (tts != null) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lumin");
        }

        @JavascriptInterface public void stopSpeak() { if (tts != null) tts.stop(); }

        @JavascriptInterface
        public void listen(final String lang) {
            pendingLang = lang == null ? "pt-PT" : lang;
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
                } else startListening(pendingLang);
            });
        }

        /** Guarda um ficheiro (base64) na pasta Transferências. */
        @JavascriptInterface
        public String saveFile(String name, String mime, String b64) {
            try {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Downloads.DISPLAY_NAME, name);
                    v.put(MediaStore.Downloads.MIME_TYPE, mime);
                    v.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/LUMIN");
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                    try (OutputStream o = getContentResolver().openOutputStream(uri)) { o.write(data); }
                    openFile(uri, mime);
                } else {
                    File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "LUMIN");
                    dir.mkdirs();
                    File f = new File(dir, name);
                    try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
                }
                return "Guardado em Transferências/LUMIN/" + name;
            } catch (Exception e) {
                return "Erro a guardar: " + e.getMessage();
            }
        }
    }

    private void openFile(Uri uri, String mime) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) { }
    }
}

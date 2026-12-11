package pt.lumin.launcher;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;
import android.widget.Toast;

/** Comportamento comum dos WebViews LUMIN: localização, vídeo em ecrã inteiro, upload e downloads. */
public class StudioChrome extends WebChromeClient {
    public static final int REQ_LOC = 11, REQ_FILE = 12;
    private final Activity act;
    private View custom;
    private CustomViewCallback customCb;
    private int prevOrientation;
    private String geoOrigin;
    private GeolocationPermissions.Callback geoCb;
    private ValueCallback<Uri[]> fileCb;

    public StudioChrome(Activity a) { act = a; }

    public static void setup(Activity a, WebView w) {
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setTextZoom(100);
        s.setSupportMultipleWindows(false);
        CookieManager.getInstance().setAcceptThirdPartyCookies(w, true);
        w.setDownloadListener((url, ua, cd, mime, len) -> {
            try {
                if (url.startsWith("blob:") || url.startsWith("data:")) {
                    Toast.makeText(a, "Transferência não suportada aqui", Toast.LENGTH_SHORT).show();
                    return;
                }
                String name = URLUtil.guessFileName(url, cd, mime);
                DownloadManager.Request r = new DownloadManager.Request(Uri.parse(url));
                r.setMimeType(mime);
                r.addRequestHeader("User-Agent", ua);
                String ck = CookieManager.getInstance().getCookie(url);
                if (ck != null) r.addRequestHeader("Cookie", ck);
                r.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                r.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "LUMIN/" + name);
                ((DownloadManager) a.getSystemService(Context.DOWNLOAD_SERVICE)).enqueue(r);
                Toast.makeText(a, "A transferir " + name, Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(a, "Erro na transferência", Toast.LENGTH_SHORT).show();
            }
        });
    }

    @Override
    public void onPermissionRequest(PermissionRequest request) {
        for (String r : request.getResources()) {
            if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)
                    && act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                act.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 99);
            }
        }
        request.grant(request.getResources());
    }

    @Override
    public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
        if (act.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            cb.invoke(origin, true, false);
        } else {
            geoOrigin = origin;
            geoCb = cb;
            act.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC);
        }
    }

    /** Chamar a partir de onRequestPermissionsResult da Activity. */
    public void onPermission(int code, int[] res) {
        if (code == REQ_LOC && geoCb != null) {
            boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
            geoCb.invoke(geoOrigin, ok, false);
            geoCb = null;
        }
    }

    @Override
    public boolean onShowFileChooser(WebView w, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (fileCb != null) fileCb.onReceiveValue(null);
        fileCb = cb;
        try {
            act.startActivityForResult(p.createIntent(), REQ_FILE);
            return true;
        } catch (Exception e) {
            fileCb = null;
            return false;
        }
    }

    /** Chamar a partir de onActivityResult da Activity. */
    public void onResult(int code, int result, Intent data) {
        if (code == REQ_FILE && fileCb != null) {
            fileCb.onReceiveValue(FileChooserParams.parseResult(result, data));
            fileCb = null;
        }
    }

    @Override
    public void onShowCustomView(View v, CustomViewCallback cb) {
        if (custom != null) { cb.onCustomViewHidden(); return; }
        custom = v;
        customCb = cb;
        prevOrientation = act.getRequestedOrientation();
        v.setBackgroundColor(Color.BLACK);
        ((ViewGroup) act.getWindow().getDecorView()).addView(v, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        act.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
        hideBars(true);
    }

    @Override
    public void onHideCustomView() {
        if (custom == null) return;
        ((ViewGroup) act.getWindow().getDecorView()).removeView(custom);
        custom = null;
        if (customCb != null) customCb.onCustomViewHidden();
        customCb = null;
        act.setRequestedOrientation(prevOrientation);
        hideBars(false);
    }

    public boolean exitFullscreen() {
        if (custom != null) { onHideCustomView(); return true; }
        return false;
    }

    @SuppressWarnings("deprecation")
    private void hideBars(boolean hide) {
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController c = act.getWindow().getInsetsController();
            if (c == null) return;
            if (hide) {
                c.hide(WindowInsets.Type.systemBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            } else c.show(WindowInsets.Type.systemBars());
        } else {
            act.getWindow().getDecorView().setSystemUiVisibility(hide
                    ? View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    : 0);
        }
    }
}

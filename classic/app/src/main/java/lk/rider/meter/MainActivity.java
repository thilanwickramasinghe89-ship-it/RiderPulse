package lk.rider.meter;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebViewClient;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.webkit.WebView;
import androidx.core.content.FileProvider;
import java.io.File;

public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private static final int TAKE_PHOTO = 2;
    private File shot;
    private ValueCallback<Uri[]> picked;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WebView web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        RiderFiles files = new RiderFiles(this);
        files.attach(web);
        web.addJavascriptInterface(files, "RiderFiles");
        // Phone and email links open in the matching app.
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri url = request.getUrl();
                if ("tel".equals(url.getScheme()) || "mailto".equals(url.getScheme())) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, url));
                    } catch (Exception ignored) {
                        // No app can handle it; the number stays visible on screen.
                    }
                }
                return true;
            }
        });
        // Lets "restore from backup" choose a file.
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (picked != null) picked.onReceiveValue(null);
                picked = callback;
                if (params.isCaptureEnabled()) {
                    try {
                        File dir = new File(getCacheDir(), "capture");
                        dir.mkdirs();
                        shot = new File(dir, "label.jpg");
                        Uri out = FileProvider.getUriForFile(MainActivity.this, getPackageName() + ".fileprovider", shot);
                        Intent cam = new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                                .putExtra(android.provider.MediaStore.EXTRA_OUTPUT, out)
                                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivityForResult(cam, TAKE_PHOTO);
                        return true;
                    } catch (Exception e) {
                        picked = null;
                        callback.onReceiveValue(null);
                        return true;
                    }
                }
                try {
                    Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                    startActivityForResult(pick, PICK_FILE);
                } catch (Exception e) {
                    picked = null;
                    return false;
                }
                return true;
            }
        });
        web.loadUrl("file:///android_asset/index.html");
        // Android 15+ draws edge to edge, so keep the page clear of system bars and the keyboard.
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFFEEF1F0);
        root.addView(web);
        if (Build.VERSION.SDK_INT >= 30) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        } else {
            root.setFitsSystemWindows(true);
        }
        setContentView(root);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == TAKE_PHOTO && picked != null) {
            if (result == RESULT_OK && shot != null && shot.exists()) {
                picked.onReceiveValue(new Uri[]{FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", shot)});
            } else {
                picked.onReceiveValue(null);
            }
            picked = null;
            return;
        }
        if (request == PICK_FILE && picked != null) {
            picked.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
            picked = null;
        }
    }
}

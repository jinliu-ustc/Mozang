package cn.mozang.gallery;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.WindowInsets;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Set;

/** Hosts the bundled gallery. Only the whole-album picker may request image library access. */
public final class MainActivity extends Activity {
    private static final int PICK = 100;
    // Stable IndexedDB origin. No DNS request is made, the HTML comes from assets.
    private static final String ORIGIN = "https://mozang.invalid/";
    private WebView web;
    private ValueCallback<Uri[]> selection;
    private AlbumPicker albums;

    @Override
    @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF0E0E0E);
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return WindowInsets.CONSUMED;
            });
        }
        web = new WebView(this);
        web.setBackgroundColor(0xFF0E0E0E);
        WebSettings settings = web.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setBlockNetworkLoads(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setSupportZoom(false); // the gallery handles pinch gestures
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return true;
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                                        FileChooserParams params) {
                finishSelection(null);
                selection = callback;
                boolean album = false;
                for (String type : params.getAcceptTypes()) {
                    if ("application/x-mozang-album".equals(type)) {
                        albums = new AlbumPicker(MainActivity.this, MainActivity.this::finishSelection);
                        albums.open();
                        return true;
                    }
                    if (type != null && type.startsWith("image/")) album = true;
                }
                choosePhotos(album, params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE);
                return true;
            }
        });
        root.addView(web, FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        setContentView(root);
        try (InputStream in = getAssets().open("index.html")) {
            ByteArrayOutputStream html = new ByteArrayOutputStream();
            byte[] bytes = new byte[8192];
            int n;
            while ((n = in.read(bytes)) != -1) html.write(bytes, 0, n);
            String page = html.toString(StandardCharsets.UTF_8.name())
                    .replace("data-platform=\"web\"", "data-platform=\"android\"");
            web.loadDataWithBaseURL(ORIGIN, page, "text/html", null, ORIGIN);
        } catch (IOException e) {
            Toast.makeText(this, "无法加载画廊，请重新安装", Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void choosePhotos(boolean album, boolean multiple) {
        if (album && Build.VERSION.SDK_INT >= 33) {
            Intent photos = new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*");
            if (multiple) photos.putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, MediaStore.getPickImagesMaxLimit());
            if (launchPicker(photos)) return;
        }
        Intent documents = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
        Intent gallery = new Intent(Intent.ACTION_GET_CONTENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, multiple);
        if (album && launchPicker(gallery)) return;
        if (launchPicker(documents)) return;
        if (!album && launchPicker(gallery)) return;
        finishSelection(null);
        Toast.makeText(this, "系统没有可用的图片选择器", Toast.LENGTH_LONG).show();
    }

    private boolean launchPicker(Intent intent) {
        try {
            startActivityForResult(intent, PICK);
            return true;
        } catch (android.content.ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == AlbumPicker.ACCESS && albums != null) albums.permissionResult();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == AlbumPicker.FOLDER && albums != null) {
            albums.folderResult(result == RESULT_OK && data != null ? data.getData() : null);
            return;
        }
        if (request != PICK || selection == null) return;
        Set<Uri> images = new LinkedHashSet<>();
        if (result == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null) {
                for (int i = 0; i < clip.getItemCount(); i++) {
                    addContentUri(images, clip.getItemAt(i).getUri());
                }
            }
            addContentUri(images, data.getData());
        }
        finishSelection(images.isEmpty() ? null : images.toArray(new Uri[0]));
    }

    private static void addContentUri(Set<Uri> output, Uri uri) {
        if (uri != null && "content".equals(uri.getScheme())) output.add(uri);
    }

    private void finishSelection(Uri[] result) {
        if (albums != null) {
            albums.close();
            albums = null;
        }
        ValueCallback<Uri[]> current = selection;
        selection = null;
        if (current != null) current.onReceiveValue(result);
    }

    @Override public void onBackPressed() {
        web.evaluateJavascript("typeof window.mogeBack === 'function' && window.mogeBack()",
                consumed -> {
                    if (!"true".equals(consumed)) moveTaskToBack(true);
                });
    }

    @Override protected void onDestroy() {
        finishSelection(null);
        if (web != null) {
            ((FrameLayout) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}

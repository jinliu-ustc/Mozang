package cn.mozang.gallery;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ContentUris;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.MediaStore.Images.Media;
import android.webkit.ValueCallback;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A single whole-album selection. No image data is read until the user confirms. */
final class AlbumPicker {
    static final int ACCESS = 101, FOLDER = 102;
    private final Activity activity;
    private final ValueCallback<Uri[]> result;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final CancellationSignal cancel = new CancellationSignal();
    private AlertDialog dialog;

    AlbumPicker(Activity activity, ValueCallback<Uri[]> result) {
        this.activity = activity;
        this.result = result;
    }

    void close() {
        cancel.cancel();
        worker.shutdownNow();
        if (dialog != null) dialog.dismiss();
    }

    private AlertDialog.Builder prompt(String title) {
        return new AlertDialog.Builder(activity, R.style.AlbumDialog)
                .setTitle(title)
                .setNegativeButton("取消", (d, which) -> result.onReceiveValue(null))
                .setOnCancelListener(d -> result.onReceiveValue(null));
    }

    private void show(AlertDialog.Builder builder) {
        if (dialog != null) dialog.dismiss();
        dialog = builder.show();
    }

    private boolean granted(String permission) {
        return activity.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED;
    }

    private String readPermission() {
        return Build.VERSION.SDK_INT >= 33 ? Manifest.permission.READ_MEDIA_IMAGES
                : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean limited() {
        return Build.VERSION.SDK_INT >= 34 && !granted(readPermission())
                && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED);
    }

    void open() {
        if (granted(readPermission()) || limited()) {
            permissionResult();
            return;
        }
        String permission = Build.VERSION.SDK_INT >= 33 ? "照片" : "存储读取";
        show(prompt("导入整个相册")
                .setMessage("查看相册需要" + permission + "权限。墨藏只查询本机图片，用来显示相册和张数，确认后才导入。"
                        + "\n\n也可以直接选文件夹，无需授予此权限。")
                .setPositiveButton("查看相册", (d, which) -> requestAccess())
                .setNeutralButton("选文件夹", (d, which) -> chooseFolder()));
    }

    private void requestAccess() {
        String[] permissions = Build.VERSION.SDK_INT >= 34
                ? new String[]{readPermission(), Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED}
                : new String[]{readPermission()};
        activity.requestPermissions(permissions, ACCESS);
    }

    void permissionResult() {
        // Check the actual grant, including Android 14's partial access, after every request.
        if (!granted(readPermission()) && !limited()) {
            offerFolder("没有照片权限，仍可选择一个文件夹导入。");
            return;
        }
        background(this::readAlbums, this::showAlbums);
    }

    private void offerFolder(String reason) {
        AlertDialog.Builder builder = prompt("导入整个相册").setMessage(reason)
                .setPositiveButton("选文件夹", (d, which) -> chooseFolder());
        if (limited()) builder.setNeutralButton("重选照片", (d, which) -> requestAccess());
        show(builder);
    }

    private static final class Album {
        final String name;
        final Uri collection;
        final List<Long> ids = new ArrayList<>();

        Album(String name, Uri collection) {
            this.name = name == null || name.isEmpty() ? "未命名相册" : name;
            this.collection = collection;
        }
    }

    private List<Album> readAlbums() {
        Map<String, Album> albums = new LinkedHashMap<>();
        String[] fields = Build.VERSION.SDK_INT >= 29
                ? new String[]{Media._ID, Media.BUCKET_ID, Media.BUCKET_DISPLAY_NAME, Media.VOLUME_NAME}
                : new String[]{Media._ID, Media.BUCKET_ID, Media.BUCKET_DISPLAY_NAME};
        // The image collection already filters inaccessible rows on Android 14+.
        try (Cursor rows = activity.getContentResolver().query(Media.EXTERNAL_CONTENT_URI,
                fields, Media.MIME_TYPE + " != ?", new String[]{"image/svg+xml"},
                Media.DATE_ADDED + " DESC, " + Media._ID + " DESC", cancel)) {
            if (rows == null) throw new IllegalStateException();
            while (rows.moveToNext()) {
                cancel.throwIfCanceled();
                String volume = Build.VERSION.SDK_INT >= 29 ? rows.getString(3) : null;
                String key = volume + "/" + rows.getString(1);
                Album album = albums.get(key);
                if (album == null) {
                    Uri source = volume == null ? Media.EXTERNAL_CONTENT_URI : Media.getContentUri(volume);
                    album = new Album(rows.getString(2), source);
                    albums.put(key, album);
                }
                album.ids.add(rows.getLong(0));
            }
        }
        return new ArrayList<>(albums.values());
    }

    private void showAlbums(List<Album> albums) {
        if (albums.isEmpty()) {
            offerFolder("没有找到可读取的相册。可以改选照片所在的文件夹。");
            return;
        }
        String[] labels = new String[albums.size()];
        for (int i = 0; i < labels.length; i++) {
            Album a = albums.get(i);
            labels[i] = a.name + "　" + a.ids.size() + " 张";
        }
        boolean partial = limited();
        AlertDialog.Builder builder = prompt(partial ? "选择相册 · 仅已授权照片" : "选择相册")
                .setItems(labels, (d, i) -> {
                    Album a = albums.get(i);
                    confirm("「" + a.name + "」", a.ids.size(), partial
                            ? "只导入已授权的照片，原图会保留。" : "照片将复制到墨藏，原图会保留。",
                            () -> background(() -> albumUris(a), result));
                })
                .setNeutralButton("选文件夹", (d, which) -> chooseFolder());
        if (partial) builder.setPositiveButton("重选照片", (d, which) -> requestAccess());
        show(builder);
    }

    private Uri[] albumUris(Album album) {
        Uri[] images = new Uri[album.ids.size()];
        for (int i = 0; i < images.length; i++) {
            cancel.throwIfCanceled();
            images[i] = ContentUris.withAppendedId(album.collection, album.ids.get(i));
        }
        return images;
    }

    private void chooseFolder() {
        Intent tree = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            activity.startActivityForResult(tree, FOLDER);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(activity, "系统不支持选择文件夹，请改用单张或多张选择", Toast.LENGTH_LONG).show();
            result.onReceiveValue(null);
        }
    }

    void folderResult(Uri tree) {
        if (tree == null || !"content".equals(tree.getScheme())) {
            result.onReceiveValue(null);
            return;
        }
        background(() -> readFolder(tree), images -> {
            if (images.length == 0) {
                offerFolder("当前文件夹没有图片。请选择直接存放照片的文件夹。");
                return;
            }
            confirm("这个文件夹", images.length, "不含子文件夹。照片将复制到墨藏，原图会保留。",
                    () -> result.onReceiveValue(images));
        });
    }

    private Uri[] readFolder(Uri tree) {
        Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(tree,
                DocumentsContract.getTreeDocumentId(tree));
        List<Uri> images = new ArrayList<>();
        // Only inspect immediate child IDs and MIME types. Never recurse or persist the tree grant.
        String[] fields = {Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE};
        try (Cursor rows = activity.getContentResolver().query(children, fields, null, null, null, cancel)) {
            if (rows == null) throw new IllegalStateException();
            while (rows.moveToNext()) {
                cancel.throwIfCanceled();
                String type = rows.getString(1);
                if (type != null && type.startsWith("image/") && !"image/svg+xml".equals(type)) {
                    images.add(DocumentsContract.buildDocumentUriUsingTree(tree, rows.getString(0)));
                }
            }
        }
        return images.toArray(new Uri[0]);
    }

    private void confirm(String name, int count, String detail, Runnable accept) {
        show(prompt("导入" + name + "中的 " + count + " 张照片？")
                .setMessage(detail).setPositiveButton("导入", (d, which) -> accept.run()));
    }

    private <T> void background(Callable<T> query, ValueCallback<T> done) {
        show(prompt("正在读取照片列表…"));
        worker.execute(() -> {
            try {
                T data = query.call();
                activity.runOnUiThread(() -> {
                    if (cancel.isCanceled()) return;
                    dialog.dismiss();
                    done.onReceiveValue(data);
                });
            } catch (Exception e) {
                activity.runOnUiThread(() -> {
                    if (!cancel.isCanceled()) offerFolder("无法读取照片列表。请检查权限或改选文件夹。");
                });
            }
        });
    }
}

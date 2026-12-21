package lk.rider.meter;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import org.json.JSONArray;
import org.json.JSONObject;
import androidx.core.content.FileProvider;
import java.util.ArrayList;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

/** Lets the bundled page save Excel reports. */
public class RiderFiles {
    private static String mimeOf(String name) {
        if (name.endsWith(".pdf")) return "application/pdf";
        if (name.endsWith(".docx")) return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
        if (name.endsWith(".json")) return "application/json";
        if (name.endsWith(".zip")) return "application/zip";
        return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    }
    private final Context context;
    private WebView web;


    private static boolean okRel(String r) {
        return r != null && r.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}/[A-Za-z-]+");
    }

    private static boolean okJpg(String n) {
        return n != null && n.matches("[A-Za-z0-9_-]+\\.jpg");
    }

    /** Puts a marked photo into Pictures/RiderPulse/<date>/<status>/ so it shows in the gallery. */
    @JavascriptInterface
    public synchronized String exportPhoto(String rel, String name, String base64) {
        if (Build.VERSION.SDK_INT < 29 || !okRel(rel) || !okJpg(name)) return "";
        try {
            removeExport(rel, name);
            ContentResolver r = context.getContentResolver();
            ContentValues v = new ContentValues();
            v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            v.put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg");
            v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/RiderPulse/" + rel);
            v.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri u = r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            if (u == null) return "";
            try (OutputStream o = r.openOutputStream(u)) {
                o.write(Base64.decode(base64, Base64.DEFAULT));
            }
            v.clear();
            v.put(MediaStore.MediaColumns.IS_PENDING, 0);
            r.update(u, v, null, null);
            return "Pictures/RiderPulse/" + rel;
        } catch (Exception e) {
            Log.e("RiderPulse", "export failed", e);
            return "";
        }
    }

    @JavascriptInterface
    public synchronized void removeExport(String rel, String name) {
        if (Build.VERSION.SDK_INT < 29 || !okRel(rel) || !okJpg(name)) return;
        try {
            context.getContentResolver().delete(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                    new String[]{name, Environment.DIRECTORY_PICTURES + "/RiderPulse/" + rel + "/"});
        } catch (Exception ignored) {
            // nothing to remove
        }
    }


    private boolean onUi(java.util.function.BooleanSupplier job) {
        if (!(context instanceof Activity)) return false;
        final boolean[] result = {false};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        ((Activity) context).runOnUiThread(() -> {
            try {
                result[0] = job.getAsBoolean();
            } catch (Exception ignored) {
                result[0] = false;
            }
            latch.countDown();
        });
        try { latch.await(3, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return result[0];
    }

    /** Opens the phone's dialer with the number filled in (no permission needed). */
    @JavascriptInterface
    public boolean call(String number) {
        if (number == null || !number.matches("\\+?[0-9]{7,15}")) return false;
        return onUi(() -> {
            context.startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + number)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        });
    }

    /** Opens Pictures/RiderPulse/<date>/<status> in the Files app. */
    @JavascriptInterface
    public boolean openFolder(String rel) {
        if (!okRel(rel)) return false;
        return onUi(() -> {
            Uri dir = android.provider.DocumentsContract.buildDocumentUri(
                    "com.android.externalstorage.documents", "primary:Pictures/RiderPulse/" + rel);
            context.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(dir, "vnd.android.document/directory")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            return true;
        });
    }

    private File photoDir() {
        File d = new File(context.getFilesDir(), "photos");
        d.mkdirs();
        return d;
    }

    private static boolean okPhoto(String name) {
        return name != null && name.matches("p[0-9]+\\.jpg");
    }

    /** Keeps a parcel label photo inside the app. */
    @JavascriptInterface
    public synchronized boolean savePhoto(String name, String base64) {
        if (!okPhoto(name)) return false;
        try (FileOutputStream out = new FileOutputStream(new File(photoDir(), name))) {
            out.write(Base64.decode(base64, Base64.DEFAULT));
            return true;
        } catch (Exception e) {
            Log.e("RiderPulse", "photo save failed", e);
            return false;
        }
    }

    @JavascriptInterface
    public synchronized String readPhoto(String name) {
        if (!okPhoto(name)) return "";
        File f = new File(photoDir(), name);
        if (!f.exists()) return "";
        try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
            byte[] b = new byte[(int) f.length()];
            int n = 0;
            while (n < b.length) {
                int r = in.read(b, n, b.length - n);
                if (r < 0) break;
                n += r;
            }
            return Base64.encodeToString(b, Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    /** Small preview of a saved photo (for the Photos grid). max = longest side in pixels. */
    @JavascriptInterface
    public synchronized String readThumb(String name, int max) {
        if (!okPhoto(name)) return "";
        File f = new File(photoDir(), name);
        if (!f.exists()) return "";
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int s = 1;
            while (o.outWidth / (s * 2) >= max && o.outHeight / (s * 2) >= max) s *= 2;
            BitmapFactory.Options p = new BitmapFactory.Options();
            p.inSampleSize = s;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), p);
            if (b == null) return "";
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            b.compress(Bitmap.CompressFormat.JPEG, 70, bo);
            b.recycle();
            return Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
        } catch (Throwable e) {
            return "";
        }
    }

    @JavascriptInterface
    public synchronized void deletePhoto(String name) {
        if (okPhoto(name)) new File(photoDir(), name).delete();
    }

    private boolean launchShare(Intent send) {
        if (!(context instanceof Activity)) return false;
        final Activity activity = (Activity) context;
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        final String[] targets = {"com.whatsapp", "com.whatsapp.w4b"};
        final boolean[] done = {false};
        final java.util.concurrent.CountDownLatch latch = new java.util.concurrent.CountDownLatch(1);
        activity.runOnUiThread(() -> {
            for (String pkg : targets) {
                try {
                    Intent i = new Intent(send);
                    i.setPackage(pkg);
                    activity.startActivity(i);
                    done[0] = true;
                    break;
                } catch (Exception ignored) {
                    // not installed, try the next one
                }
            }
            if (!done[0]) {
                try {
                    activity.startActivity(Intent.createChooser(new Intent(send), "WhatsApp"));
                    done[0] = true;
                } catch (Exception ignored) {
                    // nothing can take it
                }
            }
            latch.countDown();
        });
        try { latch.await(3, java.util.concurrent.TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
        return done[0];
    }

    /** items: JSON array of {name, b64}. Opens WhatsApp (or the share sheet) with the pictures. */
    @JavascriptInterface
    public synchronized boolean shareImages(String itemsJson, String text) {
        try {
            JSONArray items = new JSONArray(itemsJson);
            File dir = new File(context.getCacheDir(), "share");
            dir.mkdirs();
            File[] old = dir.listFiles();
            if (old != null) for (File x : old) x.delete();
            ArrayList<Uri> uris = new ArrayList<>();
            for (int i = 0; i < items.length() && i < 30; i++) {
                JSONObject o = items.getJSONObject(i);
                String name = o.getString("name");
                if (!name.matches("[A-Za-z0-9_-]+\\.jpg")) continue;
                File f = new File(dir, (i + 1) + "_" + name);
                try (FileOutputStream out = new FileOutputStream(f)) {
                    out.write(Base64.decode(o.getString("b64"), Base64.DEFAULT));
                }
                uris.add(FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", f));
            }
            if (uris.isEmpty()) return false;
            Intent send;
            if (uris.size() == 1) {
                send = new Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris.get(0));
            } else {
                send = new Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            }
            send.setType("image/jpeg");
            if (text != null && !text.isEmpty()) send.putExtra(Intent.EXTRA_TEXT, text);
            return launchShare(send);
        } catch (Exception e) {
            Log.e("RiderPulse", "share failed", e);
            return false;
        }
    }

    @JavascriptInterface
    public boolean shareText(String text) {
        return launchShare(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text));
    }

    void attach(WebView view) {
        this.web = view;
    }

    private void sendScan(String value, boolean error) {
        if (web == null) return;
        final String js = "window.onScan&&window.onScan(" + JSONObject.quote(value == null ? "" : value) + "," + error + ")";
        web.post(() -> web.evaluateJavascript(js, null));
    }


    private void sendOcr(String text, boolean error) {
        if (web == null) return;
        final String js = "window.onOcr&&window.onOcr(" + JSONObject.quote(text == null ? "" : text) + "," + error + ")";
        web.post(() -> web.evaluateJavascript(js, null));
    }

    /** Reads the text on a parcel label photo on the phone (no internet needed). */
    @JavascriptInterface
    public void recognize(String base64) {
        if (!(context instanceof Activity)) return;
        final Activity activity = (Activity) context;
        new Thread(() -> {
            try {
                byte[] b = Base64.decode(base64, Base64.DEFAULT);
                final Bitmap bm = BitmapFactory.decodeByteArray(b, 0, b.length);
                if (bm == null) {
                    sendOcr("", true);
                    return;
                }
                activity.runOnUiThread(() -> TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        .process(InputImage.fromBitmap(bm, 0))
                        .addOnSuccessListener(t -> {
                            StringBuilder sb = new StringBuilder();
                            for (Text.TextBlock bl : t.getTextBlocks()) sb.append(bl.getText()).append("\n\n");
                            sendOcr(sb.length() > 0 ? sb.toString() : t.getText(), false);
                        })
                        .addOnFailureListener(e -> sendOcr("", true)));
            } catch (Exception e) {
                sendOcr("", true);
            }
        }).start();
    }

    /** Opens Google's barcode scanner (no camera permission needed) and returns the text to the page. */
    @JavascriptInterface
    public void scan() {
        if (!(context instanceof Activity)) return;
        final Activity activity = (Activity) context;
        activity.runOnUiThread(() -> {
            try {
                GmsBarcodeScanner scanner = GmsBarcodeScanning.getClient(activity);
                scanner.startScan()
                        .addOnSuccessListener(code -> sendScan(code.getRawValue(), false))
                        .addOnFailureListener(e -> sendScan("", true));
            } catch (Exception e) {
                sendScan("", true);
            }
        });
    }

    RiderFiles(Context context) {
        this.context = context;
    }

    /** Returns where the file was saved, or an empty string if saving failed. */
    @JavascriptInterface
    public synchronized String save(String name, String base64) {
        if (!name.matches("Rider(Pulse|Meter)_[A-Za-z0-9_-]+\\.(xlsx|docx|pdf|json|zip)")) return "";
        try {
            byte[] data = Base64.decode(base64, Base64.DEFAULT);
            if (Build.VERSION.SDK_INT >= 29) return saveToDownloads(name, data);
            File dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            File file = new File(dir, name);
            try (OutputStream out = new FileOutputStream(file)) {
                out.write(data);
            }
            return file.getAbsolutePath();
        } catch (Exception e) {
            Log.e("RiderFiles", "save failed", e);
            return "";
        }
    }

    /** Opens a saved report in a spreadsheet app. Needs Android 10 or later. */
    @JavascriptInterface
    public boolean open(String name) {
        Uri uri = find(name);
        if (uri == null) return false;
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(name));
        return start(view);
    }

    /** Sends a saved report to another app, such as WhatsApp or email. */
    @JavascriptInterface
    public boolean share(String name) {
        Uri uri = find(name);
        if (uri == null) return false;
        Intent send = new Intent(Intent.ACTION_SEND).setType(mimeOf(name)).putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(android.content.ClipData.newRawUri(name, uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return start(Intent.createChooser(send, name));
    }

    private boolean start(Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            Log.e("RiderFiles", "no app for report", e);
            return false;
        }
    }

    private Uri find(String name) {
        if (Build.VERSION.SDK_INT < 29) return null;
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        try (Cursor c = context.getContentResolver().query(collection, new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                new String[]{name, Environment.DIRECTORY_DOWNLOADS + "/RiderPulse/"}, null)) {
            if (c != null && c.moveToFirst()) return Uri.withAppendedPath(collection, String.valueOf(c.getLong(0)));
        }
        return null;
    }

    private String saveToDownloads(String name, byte[] data) throws Exception {
        ContentResolver resolver = context.getContentResolver();
        Uri collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI;
        String folder = Environment.DIRECTORY_DOWNLOADS + "/RiderPulse/";
        Uri target = null;
        try (Cursor c = resolver.query(collection, new String[]{MediaStore.MediaColumns._ID},
                MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + MediaStore.MediaColumns.RELATIVE_PATH + "=?",
                new String[]{name, folder}, null)) {
            if (c != null && c.moveToFirst()) target = Uri.withAppendedPath(collection, String.valueOf(c.getLong(0)));
        }
        if (target == null) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeOf(name));
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, folder);
            target = resolver.insert(collection, values);
        }
        try (OutputStream out = resolver.openOutputStream(target, "wt")) {
            out.write(data);
        }
        return folder + name;
    }
}

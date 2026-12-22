package dev.alge.jump;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.webkit.MimeTypeMap;

import androidx.core.content.FileProvider;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Locale;

/** Download orchestration on top of the platform DownloadManager, with a persistent task list. */
public final class Downloader {
    public interface Listener {
        void onDownloadsChanged();
    }

    private static Downloader sInstance;
    private final Context ctx;
    private final DownloadManager dm;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WeakReference<Listener> listener;
    private boolean polling;
    private boolean receiverRegistered;

    private final BroadcastReceiver completeReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent intent) {
            if (intent == null || !DownloadManager.ACTION_DOWNLOAD_COMPLETE.equals(intent.getAction())) return;
            long id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1);
            syncOne(id, true);
        }
    };

    private Downloader(Context c) {
        ctx = c.getApplicationContext();
        dm = (DownloadManager) ctx.getSystemService(Context.DOWNLOAD_SERVICE);
    }

    public static synchronized Downloader get(Context c) {
        if (sInstance == null) sInstance = new Downloader(c);
        return sInstance;
    }

    public void setListener(Listener l) {
        listener = l == null ? null : new WeakReference<>(l);
    }

    public void registerReceiver() {
        if (receiverRegistered) return;
        IntentFilter f = new IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE);
        try {
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(completeReceiver, f, Context.RECEIVER_NOT_EXPORTED);
            else ctx.registerReceiver(completeReceiver, f);
            receiverRegistered = true;
        } catch (Throwable ignored) {
        }
    }

    private void notifyChanged() {
        ui.post(() -> {
            Listener l = listener == null ? null : listener.get();
            if (l != null) l.onDownloadsChanged();
        });
    }

    public static String guessName(String contentDisposition, String url, String mime) {
        String name = null;
        if (contentDisposition != null) {
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("filename\\*=UTF-8''([^;]+)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(contentDisposition);
            if (m.find()) {
                try {
                    name = Uri.decode(m.group(1));
                } catch (Exception ignored) {
                }
            }
            if (name == null) {
                m = java.util.regex.Pattern.compile("filename=\"?([^\";]+)\"?", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(contentDisposition);
                if (m.find()) name = m.group(1);
            }
        }
        if (name == null || name.trim().isEmpty()) name = Urls.fileNameFromUrl(url);
        name = name.replace('/', '_').replace('\\', '_').replace(":", "_").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) name = "download";
        if (!name.contains(".")) {
            String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
            if (ext == null) ext = extensionFromUrl(url);
            if (ext != null && !ext.isEmpty()) name = name + "." + ext;
        }
        return name;
    }

    private static String extensionFromUrl(String url) {
        String u = url;
        int q = u.indexOf('?');
        if (q >= 0) u = u.substring(0, q);
        int dot = u.lastIndexOf('.');
        int slash = u.lastIndexOf('/');
        if (dot > slash && u.length() - dot <= 6) return u.substring(dot + 1);
        return null;
    }

    private static String uniqueName(String name) {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File f = new File(dir, name);
        if (!f.exists()) return name;
        int dot = name.lastIndexOf('.');
        String base = dot > 0 ? name.substring(0, dot) : name;
        String ext = dot > 0 ? name.substring(dot) : "";
        for (int i = 1; i < 1000; i++) {
            String n = base + " (" + i + ")" + ext;
            if (!new File(dir, n).exists()) return n;
        }
        return base + "-" + System.currentTimeMillis() + ext;
    }

    /** Starts a DownloadManager download; returns the row id or -1. Must be called on the UI thread. */
    public long start(String url, String userAgent, String contentDisposition, String mime, String pageUrl) {
        if (url == null || url.isEmpty() || !Urls.isHttp(url)) {
            Ui.toast(ctx, "It can be downloaded only from \"http\" or \"https\" URLs.");
            return -1;
        }
        try {
            registerReceiver();
            String name = guessName(contentDisposition, url, mime);
            if (mime == null || mime.isEmpty() || mime.equals("application/octet-stream")) mime = Urls.guessMime(name);
            if (mime == null || mime.isEmpty()) mime = "application/octet-stream";
            if (mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/")) {
                String ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
                if (ext != null && !name.toLowerCase(Locale.ROOT).endsWith("." + ext) && !name.contains(".")) name = name + "." + ext;
            }
            name = uniqueName(name);
            String dest = Environment.DIRECTORY_DOWNLOADS + "/" + name;
            DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
            req.setMimeType(mime);
            if (userAgent != null && !userAgent.isEmpty()) req.addRequestHeader("User-Agent", userAgent);
            String cookie = Cookies.cookiesFor(url);
            if (cookie != null && !cookie.isEmpty()) req.addRequestHeader("Cookie", cookie);
            if (pageUrl != null && Urls.isHttp(pageUrl)) req.addRequestHeader("Referer", pageUrl);
            req.setTitle(name);
            req.setDescription("Downloading…");
            req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            req.setAllowedOverMetered(true);
            req.setAllowedOverRoaming(true);
            req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name);
            long dmid = dm.enqueue(req);
            String path = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), name).getAbsolutePath();
            long rowId = Data.get(ctx).addDownload(url, path, name, mime);
            Data.get(ctx).updateDownload(rowId, path, name, mime, 0, 0, 1);
            Data.get(ctx).setDownloadDmid(rowId, dmid);
            notifyChanged();
            startPolling();
            return rowId;
        } catch (Throwable t) {
            Ui.toast(ctx, "Download failed: " + t.getMessage());
            return -1;
        }
    }

    private void syncOne(long dmid, boolean announce) {
        try {
            Data.DownloadItem item = null;
            for (Data.DownloadItem it : Data.get(ctx).downloads()) {
                if (it.dmid == dmid) {
                    item = it;
                    break;
                }
            }
            if (item == null) return;
            boolean changed = syncItem(item);
            if (changed || announce) notifyChanged();
        } catch (Throwable ignored) {
        }
    }

    /** Queries DownloadManager for one task and returns true when its visible state changed. */
    private boolean syncItem(Data.DownloadItem item) {
        try {
            if (item == null || item.dmid < 0) return false;
            Cursor c = dm.query(new DownloadManager.Query().setFilterById(item.dmid));
            if (c == null) return false;
            try {
                if (!c.moveToFirst()) return false;
                int status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                long done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                long total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                String localUri = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                String filePath = null;
                if (localUri != null && localUri.startsWith("file://")) filePath = Uri.parse(localUri).getPath();
                int dbStatus = status == DownloadManager.STATUS_SUCCESSFUL ? 2 : status == DownloadManager.STATUS_FAILED ? 3 : status == DownloadManager.STATUS_PAUSED ? 4 : 1;
                if (total <= 0) total = done;
                long shownDone = status == DownloadManager.STATUS_SUCCESSFUL ? Math.max(total, done) : done;
                boolean changed = item.status != dbStatus || item.done != shownDone || item.total != total;
                boolean pathChanged = filePath != null && !filePath.equals(item.path);
                if (changed || pathChanged) {
                    String path = filePath != null ? filePath : item.path;
                    Data.get(ctx).updateDownload(item.id, path, null, null, total, shownDone, dbStatus);
                }
                return changed;
            } finally {
                c.close();
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            boolean active = false;
            boolean changed = false;
            for (Data.DownloadItem it : Data.get(ctx).downloads()) {
                if (it.status == 0 || it.status == 1) {
                    changed |= syncItem(it);
                    active = true;
                }
            }
            if (changed) notifyChanged();
            if (active) ui.postDelayed(this, 800);
            else polling = false;
        }
    };

    private void startPolling() {
        if (polling) return;
        polling = true;
        ui.postDelayed(pollTask, 600);
    }

    public void resumePolling() {
        for (Data.DownloadItem it : Data.get(ctx).downloads()) {
            if (it.status == 0 || it.status == 1) {
                startPolling();
                return;
            }
        }
    }

    public void openFile(Activity a, String path, String mime) {
        try {
            File f = new File(path);
            if (!f.exists()) {
                Ui.toast(a, "The file does not exist");
                return;
            }
            if (mime == null || mime.isEmpty()) mime = Urls.guessMime(path);
            Uri uri = FileProvider.getUriForFile(a, a.getPackageName() + ".provider", f);
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, mime);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            a.startActivity(Intent.createChooser(i, "Open with"));
        } catch (ActivityNotFoundException e) {
            Ui.toast(a, "No available ways to open this file.");
        } catch (Throwable t) {
            Ui.toast(a, "No available ways to open this file.");
        }
    }

    public void delete(Data.DownloadItem it, boolean deleteFile) {
        deleteAll(java.util.Collections.singletonList(it), deleteFile);
    }

    /** Removes one or more download tasks/files and notifies listeners once. */
    public void deleteAll(List<Data.DownloadItem> items, boolean deleteFile) {
        if (items == null || items.isEmpty()) return;
        for (Data.DownloadItem it : items) {
            if (it == null) continue;
            try {
                if (it.dmid >= 0) dm.remove(it.dmid);
            } catch (Throwable ignored) {
            }
            if (deleteFile && it.path != null) {
                File f = new File(it.path);
                if (f.exists()) f.delete();
            }
            Data.get(ctx).deleteDownload(it.id);
        }
        notifyChanged();
    }

    /** Opens a local saved file (saved pages) in the browser WebView or externally. */
    public static Uri uriFor(Context c, File f) {
        return FileProvider.getUriForFile(c, c.getPackageName() + ".provider", f);
    }
}

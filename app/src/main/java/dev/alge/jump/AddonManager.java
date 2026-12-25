package dev.alge.jump;

import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import dev.alge.jump.addon.IJumpAddonService;

/** Central manager for extension and service add-ons. */
public final class AddonManager {
    public static final String ACTION_ADDON_SERVICE = "dev.alge.jump.action.ADDON_SERVICE";
    public static final String ACTION_BROWSER_CONTROL = "dev.alge.jump.action.BROWSER_CONTROL";
    public static final String PERM_BROWSER_CONTROL = "browser.control";
    public static final String PERM_BROWSER_AUTOMATION = "browser.automation";
    public static final String PERM_PAGE_SCRIPTS = "page.scripts";
    public static final String HOST_PACKAGE = "dev.alge.jump";
    public static final String SCRIPTS_ADDON_ID = "dev.alge.jump.addon.scripts";

    public interface Callback {
        void done(boolean ok, String message);
    }

    public interface ResolveCallback {
        void done(boolean ok, AddonRepo.Addon addon, AddonRepo.Version version, String message);
    }

    public interface Listener {
        void onAddonsChanged();
    }

    private static AddonManager sInstance;
    private final Context ctx;
    private final Data data;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newCachedThreadPool();
    private final Map<String, Bound> services = new ConcurrentHashMap<>();
    private final Map<String, String> serviceErrors = new ConcurrentHashMap<>();
    private final List<Listener> listeners = new ArrayList<>();
    private boolean heartbeatActive;
    private static final long HEARTBEAT_MS = 2000;

    private static final class Bound {
        final String id;
        final String pkg;
        IJumpAddonService svc;
        ServiceConnection conn;
        boolean connected;
        String error = "";
        String state = "";

        Bound(String id, String pkg) {
            this.id = id;
            this.pkg = pkg;
        }
    }

    private AddonManager(Context c) {
        ctx = c.getApplicationContext();
        data = Data.get(ctx);
    }

    public static synchronized AddonManager get(Context c) {
        if (sInstance == null) sInstance = new AddonManager(c);
        return sInstance;
    }

    public void addListener(Listener l) {
        if (l != null && !listeners.contains(l)) listeners.add(l);
    }

    public void removeListener(Listener l) {
        listeners.remove(l);
    }

    private void notifyChanged() {
        main.post(() -> {
            for (Listener l : new ArrayList<>(listeners)) {
                try {
                    l.onAddonsChanged();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void callback(Callback cb, boolean ok, String message) {
        if (cb == null) return;
        main.post(() -> {
            try {
                cb.done(ok, message == null ? "" : message);
            } catch (Throwable ignored) {
            }
        });
    }

    private void resolveCb(ResolveCallback cb, boolean ok, AddonRepo.Addon addon, AddonRepo.Version ver, String message) {
        if (cb == null) return;
        main.post(() -> {
            try {
                cb.done(ok, addon, ver, message == null ? "" : message);
            } catch (Throwable ignored) {
            }
        });
    }

    private static void runMain(Handler main, Runnable r) {
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else main.post(r);
    }

    // ---- repositories -------------------------------------------------------------------
    public List<Data.AddonRepo> repos() {
        return data.addonRepos();
    }

    public AddonRepo.Index parseIndex(Data.AddonRepo r) {
        if (r == null) return new AddonRepo.Index();
        try {
            return AddonRepo.parse(r.indexJson == null ? "" : r.indexJson, r.url);
        } catch (Throwable t) {
            AddonRepo.Index empty = new AddonRepo.Index();
            empty.repoUrl = r.url;
            empty.name = r.name == null || r.name.isEmpty() ? "Add-on repository" : r.name;
            return empty;
        }
    }

    public void addRepo(String url, Callback cb) {
        final String rawUrl = url == null ? "" : url.trim();
        if (rawUrl.isEmpty()) {
            callback(cb, false, "Repository URL is empty");
            return;
        }
        io.execute(() -> {
            try {
                AddonRepo.Fetched fetched = AddonRepo.fetch(rawUrl);
                AddonRepo.Index idx = AddonRepo.parse(fetched.json, fetched.url);
                long now = System.currentTimeMillis();
                data.saveAddonRepo(fetched.url, idx.name, fetched.json, now, now);
                callback(cb, true, "Repository added");
                notifyChanged();
            } catch (Throwable t) {
                callback(cb, false, "Repository failed: " + msg(t));
            }
        });
    }

    public void refreshRepos(Callback cb) {
        io.execute(() -> {
            List<Data.AddonRepo> list = data.addonRepos();
            if (list.isEmpty()) {
                callback(cb, false, "No repositories");
                return;
            }
            int ok = 0, fail = 0;
            for (Data.AddonRepo r : list) {
                try {
                    AddonRepo.Fetched fetched = AddonRepo.fetch(r.url);
                    AddonRepo.Index idx = AddonRepo.parse(fetched.json, fetched.url);
                    long now = System.currentTimeMillis();
                    if (!fetched.url.equals(r.url)) data.deleteAddonRepo(r.url);
                    data.saveAddonRepo(fetched.url, idx.name, fetched.json, r.added, now);
                    ok++;
                } catch (Throwable t) {
                    fail++;
                }
            }
            callback(cb, fail == 0, ok + " refreshed" + (fail > 0 ? ", " + fail + " failed" : ""));
            notifyChanged();
        });
    }

    public void removeRepo(String url) {
        data.deleteAddonRepo(url);
        notifyChanged();
    }

    public AddonRepo.Index findIndex(String repoUrl) {
        return parseIndex(data.addonRepo(repoUrl));
    }

    // ---- installation -------------------------------------------------------------------
    /** Fetches one repository transiently to install an add-on by direct link. */
    public void resolveFromRepo(String repoUrl, String addonId, ResolveCallback cb) {
        io.execute(() -> {
            try {
                AddonRepo.Fetched fetched = AddonRepo.fetch(repoUrl);
                AddonRepo.Index idx = AddonRepo.parse(fetched.json, fetched.url);
                AddonRepo.Addon addon = null;
                if (addonId != null) {
                    for (AddonRepo.Addon a : idx.addons) {
                        if (a.id.equals(addonId)) {
                            addon = a;
                            break;
                        }
                    }
                }
                if (addon == null) throw new IllegalArgumentException("Add-on not found in repository");
                AddonRepo.Version ver = addon.latest();
                if (ver == null) throw new IllegalArgumentException("Add-on has no version");
                if (ver.apiVersion > AddonManifest.API_VERSION) {
                    throw new IllegalArgumentException("Add-on requires a newer Jump API");
                }
                resolveCb(cb, true, addon, ver, "");
            } catch (Throwable t) {
                resolveCb(cb, false, null, null, msg(t));
            }
        });
    }

    public void installResolved(AddonRepo.Addon addon, AddonRepo.Version ver, Callback cb) {
        if (addon == null || ver == null) {
            callback(cb, false, "Add-on not found");
            return;
        }
        io.execute(() -> {
            try {
                if (AddonManifest.TYPE_EXTENSION.equals(addon.type)) {
                    installExtension(addon, ver, cb);
                } else {
                    installService(addon, ver, cb);
                }
            } catch (Throwable t) {
                callback(cb, false, msg(t));
            }
        });
    }

    public void installFromRepo(String repoUrl, String addonId, Callback cb) {
        io.execute(() -> {
            try {
                Data.AddonRepo repo = data.addonRepo(repoUrl);
                if (repo == null) throw new IllegalArgumentException("Repository not found");
                AddonRepo.Index idx = AddonRepo.parse(repo.indexJson == null ? "" : repo.indexJson, repo.url);
                AddonRepo.Addon addon = null;
                for (AddonRepo.Addon a : idx.addons) {
                    if (a.id.equals(addonId)) {
                        addon = a;
                        break;
                    }
                }
                if (addon == null) throw new IllegalArgumentException("Add-on not found in repository");
                AddonRepo.Version ver = addon.latest();
                if (ver == null) throw new IllegalArgumentException("Add-on has no version");
                if (ver.apiVersion > AddonManifest.API_VERSION) {
                    throw new IllegalArgumentException("Add-on requires a newer Jump API");
                }
                if (AddonManifest.TYPE_EXTENSION.equals(addon.type)) {
                    installExtension(addon, ver, cb);
                } else {
                    installService(addon, ver, cb);
                }
            } catch (Throwable t) {
                callback(cb, false, msg(t));
            }
        });
    }

    private void installExtension(AddonRepo.Addon addon, AddonRepo.Version ver, Callback cb) {
        String safe = safeName(addon.id);
        File tmpZip = new File(ctx.getCacheDir(), "addon_" + safe + ".zip");
        try {
            downloadVerified(ver.url, ver.sha256, tmpZip, 20L * 1024 * 1024);
            installExtensionArchive(tmpZip, addon.id, addon.repoUrl, false, cb);
        } catch (Throwable t) {
            callback(cb, false, "Install failed: " + msg(t));
        } finally {
            deleteQuietly(tmpZip);
        }
    }

    /** Installs a locally picked extension ZIP. Manual installs are restricted until trusted. */
    public void installExtensionFromUri(Uri uri, Callback cb) {
        io.execute(() -> {
            File tmpZip = new File(ctx.getCacheDir(), "addon_manual_" + System.nanoTime() + ".zip");
            try {
                copyUriToFile(uri, tmpZip, 20L * 1024 * 1024);
                installExtensionArchive(tmpZip, null, "", true, cb);
            } catch (Throwable t) {
                callback(cb, false, "Install failed: " + msg(t));
            } finally {
                deleteQuietly(tmpZip);
            }
        });
    }

    private void installExtensionArchive(File zip, String expectedId, String repoUrl, boolean restricted, Callback cb) {
        File addonsDir = new File(ctx.getFilesDir(), "addons");
        if (!addonsDir.exists()) addonsDir.mkdirs();
        File tmpDir = new File(addonsDir, "install_" + System.nanoTime() + ".tmp");
        try {
            if (!tmpDir.mkdirs()) throw new IOException("Unable to create add-on directory");
            extractZip(zip, tmpDir);
            File mf = new File(tmpDir, "addon.json");
            if (!mf.isFile()) throw new IllegalArgumentException("Missing addon.json");
            String manifestJson = readFile(mf);
            AddonManifest m = AddonManifest.parse(manifestJson);
            if (!AddonManifest.TYPE_EXTENSION.equals(m.type)) throw new IllegalArgumentException("Not an extension add-on");
            if (m.apiVersion > AddonManifest.API_VERSION) throw new IllegalArgumentException("Add-on requires a newer Jump API");
            if (expectedId != null && !expectedId.equals(m.id)) {
                throw new IllegalArgumentException("Manifest id does not match repository id");
            }
            for (AddonManifest.ContentScript cs : m.contentScripts) {
                for (String p : cs.js) requireInside(tmpDir, p);
                for (String p : cs.css) requireInside(tmpDir, p);
            }
            Data.Addon existing = data.addonById(m.id);
            if (existing != null && !AddonManifest.TYPE_EXTENSION.equals(existing.type)) {
                throw new IllegalArgumentException("Add-on id conflicts with a service add-on");
            }
            File finalDir = new File(addonsDir, safeName(m.id));
            deleteRecursive(finalDir);
            if (!tmpDir.renameTo(finalDir)) throw new IOException("Unable to install add-on files");
            Data.Addon rec = new Data.Addon();
            rec.id = m.id;
            rec.type = AddonManifest.TYPE_EXTENSION;
            rec.name = m.name;
            rec.version = m.version;
            rec.versionCode = m.versionCode;
            rec.packageName = "";
            rec.path = finalDir.getAbsolutePath();
            rec.enabled = !restricted && (existing == null || existing.enabled || existing.restricted);
            rec.permissions = joinPermissions(m.permissions);
            rec.repoUrl = restricted ? "" : (repoUrl == null ? "" : repoUrl);
            rec.signer = "";
            rec.manifest = manifestJson;
            rec.installed = true;
            rec.restricted = restricted;
            rec.updated = System.currentTimeMillis();
            if (restricted && existing != null) data.addonStorageClear(m.id);
            data.saveAddon(rec);
            callback(cb, true, restricted ? "Installed " + m.name + " (restricted)" : "Installed " + m.name);
            notifyChanged();
        } catch (Throwable t) {
            deleteRecursive(tmpDir);
            callback(cb, false, "Install failed: " + msg(t));
        }
    }

    private void copyUriToFile(Uri uri, File dest, long maxBytes) throws Exception {
        if (uri == null) throw new IllegalArgumentException("No file selected");
        try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Unable to open file");
            long total = 0;
            try (FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) throw new IllegalArgumentException("File is too large");
                    out.write(buf, 0, n);
                }
            }
        }
    }

    private void installService(AddonRepo.Addon addon, AddonRepo.Version ver, Callback cb) {
        String safe = safeName(addon.id);
        File apk = new File(ctx.getCacheDir(), "addon_" + safe + ".apk");
        try {
            downloadVerified(ver.url, ver.sha256, apk, 60L * 1024 * 1024);
            PackageInfo pi = archiveInfo(apk);
            if (pi == null) throw new IllegalArgumentException("Invalid APK");
            if (!addon.id.equals(pi.packageName)) {
                throw new IllegalArgumentException("APK package does not match add-on id");
            }
            long apkCode = Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
            if (ver.versionCode > 0 && apkCode != ver.versionCode) {
                throw new IllegalArgumentException("APK version does not match repository");
            }
            String signer = signerFingerprint(pi);
            if (signer.isEmpty()) throw new IllegalArgumentException("APK has no signer");
            Data.Addon existing = data.addonById(addon.id);
            if (existing != null && existing.signer != null && !existing.signer.isEmpty() && !existing.signer.equals(signer)) {
                throw new IllegalArgumentException("APK signer does not match installed add-on");
            }
            if (existing != null && existing.installed) {
                unbindServiceAddon(existing.id);
            }
            Data.Addon rec = new Data.Addon();
            rec.id = addon.id;
            rec.type = AddonManifest.TYPE_SERVICE;
            rec.name = addon.name;
            rec.version = ver.version;
            rec.versionCode = ver.versionCode;
            rec.packageName = pi.packageName;
            rec.path = apk.getAbsolutePath();
            rec.enabled = false;
            rec.permissions = joinPermissions(ver.permissions);
            rec.repoUrl = addon.repoUrl;
            rec.signer = signer;
            rec.manifest = "";
            rec.installed = false;
            rec.restricted = false;
            rec.updated = System.currentTimeMillis();
            data.saveAddon(rec);
            try {
                launchInstaller(apk);
            } catch (Throwable t) {
                data.deleteAddon(rec.id);
                throw t;
            }
            callback(cb, true, "Opening installer");
            notifyChanged();
        } catch (Throwable t) {
            deleteQuietly(apk);
            callback(cb, false, "Install failed: " + msg(t));
        }
    }

    private void launchInstaller(File apk) throws Exception {
        Uri uri = FileProvider.getUriForFile(ctx, ctx.getPackageName() + ".provider", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            i.setClipData(ClipData.newRawUri("apk", uri));
        } catch (Throwable ignored) {
        }
        ctx.startActivity(i);
    }

    private void downloadVerified(String url, String sha256, File dest, long maxBytes) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try {
            c.setConnectTimeout(20000);
            c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "JumpBrowser/" + JumpApp.VERSION);
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) throw new IllegalArgumentException("Download HTTP " + code);
            long total = 0;
            try (InputStream in = c.getInputStream(); FileOutputStream out = new FileOutputStream(dest)) {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > maxBytes) throw new IllegalArgumentException("Download is too large");
                    md.update(buf, 0, n);
                    out.write(buf, 0, n);
                }
            }
            String actual = hex(md.digest());
            if (!actual.equalsIgnoreCase(sha256)) throw new IllegalArgumentException("SHA-256 mismatch");
        } catch (Throwable t) {
            deleteQuietly(dest);
            throw t;
        } finally {
            c.disconnect();
        }
    }

    private static void extractZip(File zip, File dest) throws Exception {
        String destRoot = dest.getCanonicalPath();
        int files = 0;
        long total = 0;
        try (ZipInputStream zin = new ZipInputStream(new FileInputStream(zip))) {
            ZipEntry e;
            byte[] buf = new byte[16384];
            while ((e = zin.getNextEntry()) != null) {
                String name = e.getName().replace('\\', '/');
                if (e.isDirectory()) continue;
                AddonManifest.validateRelativePath(name);
                if (++files > 500) throw new IllegalArgumentException("Too many add-on files");
                File f = new File(dest, name);
                String canon = f.getCanonicalPath();
                if (!canon.startsWith(destRoot + File.separator)) throw new IllegalArgumentException("Unsafe add-on path");
                File parent = f.getParentFile();
                if (parent != null && !parent.exists() && !parent.mkdirs()) throw new IOException("Unable to create directory");
                long fileBytes = 0;
                try (FileOutputStream out = new FileOutputStream(f)) {
                    int n;
                    while ((n = zin.read(buf)) > 0) {
                        fileBytes += n;
                        total += n;
                        if (fileBytes > 5L * 1024 * 1024 || total > 10L * 1024 * 1024) {
                            throw new IllegalArgumentException("Add-on archive is too large");
                        }
                        out.write(buf, 0, n);
                    }
                }
            }
        }
    }

    private static void requireInside(File dir, String relative) throws Exception {
        String root = dir.getCanonicalPath();
        File f = new File(dir, relative);
        if (!f.isFile()) throw new IllegalArgumentException("Missing add-on file: " + relative);
        if (!f.getCanonicalPath().startsWith(root + File.separator)) throw new IllegalArgumentException("Unsafe add-on path");
    }

    // ---- installed add-ons --------------------------------------------------------------
    public List<Data.Addon> installed() {
        return data.addons();
    }

    public Data.Addon addon(String id) {
        return data.addonById(id);
    }

    public void setEnabled(String id, boolean enabled) {
        Data.Addon a = data.addonById(id);
        if (a == null) return;
        if (a.restricted) return;
        if (AddonManifest.TYPE_SERVICE.equals(a.type)) {
            serviceErrors.remove(id);
            data.setAddonEnabled(id, enabled);
            if (enabled) {
                Data.Addon fresh = data.addonById(id);
                if (fresh != null && fresh.installed) bindServiceAddon(fresh);
            } else {
                unbindServiceAddonNow(id);
            }
            notifyChanged();
        } else {
            data.setAddonEnabled(id, enabled);
            // Extension rows update in place (so the switch animates without a full list rebuild).
        }
    }

    /** Trusts a manually installed or externally present add-on and enables it. */
    public void unrestrict(String id) {
        Data.Addon a = data.addonById(id);
        if (a == null || !a.restricted) return;
        data.setAddonRestricted(id, false, true);
        if (AddonManifest.TYPE_SERVICE.equals(a.type)) {
            serviceErrors.remove(id);
            Data.Addon fresh = data.addonById(id);
            if (fresh != null && fresh.installed) bindServiceAddon(fresh);
        }
        notifyChanged();
    }

    public void uninstall(String id, Callback cb) {
        Data.Addon a = data.addonById(id);
        if (a == null) {
            callback(cb, false, "Add-on not found");
            return;
        }
        if (AddonManifest.TYPE_EXTENSION.equals(a.type)) {
            File dir = a.path != null && !a.path.isEmpty() ? new File(a.path) : new File(new File(ctx.getFilesDir(), "addons"), safeName(id));
            deleteRecursive(dir);
            data.addonStorageClear(id);
            data.deleteAddon(id);
            callback(cb, true, "Uninstalled " + a.name);
            notifyChanged();
            return;
        }
        unbindServiceAddonNow(id);
        String pkg = a.packageName;
        if (pkg != null && !pkg.isEmpty() && installedPackage(pkg) != null) {
            try {
                Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
                // Keep the record until Android reports the package gone (or the user cancels).
                callback(cb, true, "Uninstall requested");
            } catch (Throwable t) {
                data.deleteAddon(id);
                callback(cb, true, "Removed add-on record");
            }
        } else {
            data.deleteAddon(id);
            callback(cb, true, "Uninstalled " + a.name);
        }
        notifyChanged();
    }

    // ---- service add-ons ----------------------------------------------------------------
    public void reconcileServices() {
        runMain(main, () -> {
            boolean changed = false;
            Set<String> knownServices = new HashSet<>();
            for (Data.Addon a : new ArrayList<>(data.addons())) {
                if (AddonManifest.TYPE_EXTENSION.equals(a.type)) {
                    File dir = addonDir(ctx, a);
                    if (a.installed && dir != null && !dir.isDirectory()) {
                        data.deleteAddon(a.id);
                        changed = true;
                    }
                    continue;
                }
                if (!AddonManifest.TYPE_SERVICE.equals(a.type)) continue;
                String pkg = a.packageName == null || a.packageName.isEmpty() ? a.id : a.packageName;
                knownServices.add(pkg);
                PackageInfo pi = installedPackage(pkg);
                if (pi == null) {
                    // Package disappeared (uninstalled externally, or installer was cancelled).
                    unbindServiceAddonNow(a.id);
                    data.deleteAddon(a.id);
                    serviceErrors.remove(a.id);
                    changed = true;
                    continue;
                }
                String signer = signerFingerprint(pi);
                if (a.restricted) {
                    if (a.enabled) {
                        data.setAddonEnabled(a.id, false);
                        unbindServiceAddonNow(a.id);
                        changed = true;
                    }
                    String name = appLabel(pi, a.id);
                    String version = pi.versionName == null ? "" : pi.versionName;
                    int versionCode = (int) versionCodeOf(pi);
                    if (!name.equals(a.name) || !version.equals(a.version) || a.versionCode != versionCode
                            || !signer.equals(a.signer) || !a.installed || !pkg.equals(a.packageName)) {
                        a.name = name;
                        a.version = version;
                        a.versionCode = versionCode;
                        a.packageName = pkg;
                        a.signer = signer;
                        a.installed = true;
                        a.restricted = true;
                        a.enabled = false;
                        a.updated = System.currentTimeMillis();
                        data.saveAddon(a);
                        changed = true;
                    }
                    continue;
                }
                if (a.signer != null && !a.signer.isEmpty() && !a.signer.equals(signer)) {
                    if (a.enabled) {
                        data.setAddonEnabled(a.id, false);
                        unbindServiceAddonNow(a.id);
                        serviceErrors.put(a.id, "Signature mismatch");
                        changed = true;
                    }
                    continue;
                }
                if (!a.installed) {
                    data.setAddonInstalled(a.id, true, true, signer);
                    serviceErrors.remove(a.id);
                    changed = true;
                    Data.Addon fresh = data.addonById(a.id);
                    if (fresh != null && !fresh.restricted) bindServiceAddon(fresh);
                } else if (a.enabled) {
                    serviceErrors.remove(a.id);
                    bindServiceAddon(a);
                }
            }

            // Discover service add-ons that are already installed on the device without a
            // Jump record (leftover after clearing app data, or installed separately).
            PackageManager pm = ctx.getPackageManager();
            List<ResolveInfo> found = null;
            try {
                found = pm.queryIntentServices(new Intent(ACTION_ADDON_SERVICE), 0);
            } catch (Throwable ignored) {
            }
            if (found != null) {
                Set<String> seen = new HashSet<>();
                for (ResolveInfo ri : found) {
                    if (ri == null || ri.serviceInfo == null) continue;
                    String pkg = ri.serviceInfo.packageName;
                    if (pkg == null || pkg.isEmpty() || pkg.equals(HOST_PACKAGE)) continue;
                    if (!seen.add(pkg) || knownServices.contains(pkg)) continue;
                    if (data.addonById(pkg) != null) continue;
                    PackageInfo pi = installedPackage(pkg);
                    if (pi == null) continue;
                    Data.Addon rec = new Data.Addon();
                    rec.id = pkg;
                    rec.type = AddonManifest.TYPE_SERVICE;
                    rec.name = appLabel(pi, pkg);
                    rec.version = pi.versionName == null ? "" : pi.versionName;
                    rec.versionCode = (int) versionCodeOf(pi);
                    rec.packageName = pkg;
                    rec.path = "";
                    rec.enabled = false;
                    rec.permissions = "";
                    rec.repoUrl = "";
                    rec.signer = signerFingerprint(pi);
                    rec.manifest = "";
                    rec.installed = true;
                    rec.restricted = true;
                    rec.updated = System.currentTimeMillis();
                    data.saveAddon(rec);
                    changed = true;
                }
            }

            // Discover extension folders that exist without a database record.
            File addonsDir = new File(ctx.getFilesDir(), "addons");
            File[] dirs = addonsDir.isDirectory() ? addonsDir.listFiles() : null;
            if (dirs != null) {
                for (File dir : dirs) {
                    if (dir == null || !dir.isDirectory()) continue;
                    String dirName = dir.getName();
                    if (dirName.startsWith(".") || dirName.endsWith(".tmp")) continue;
                    File mf = new File(dir, "addon.json");
                    if (!mf.isFile()) continue;
                    try {
                        String manifestJson = readFile(mf);
                        AddonManifest m = AddonManifest.parse(manifestJson);
                        if (!AddonManifest.TYPE_EXTENSION.equals(m.type)) continue;
                        if (m.apiVersion > AddonManifest.API_VERSION) continue;
                        if (data.addonById(m.id) != null) continue;
                        boolean valid = true;
                        for (AddonManifest.ContentScript cs : m.contentScripts) {
                            for (String p : cs.js) {
                                try {
                                    requireInside(dir, p);
                                } catch (Throwable t) {
                                    valid = false;
                                    break;
                                }
                            }
                            if (!valid) break;
                            for (String p : cs.css) {
                                try {
                                    requireInside(dir, p);
                                } catch (Throwable t) {
                                    valid = false;
                                    break;
                                }
                            }
                            if (!valid) break;
                        }
                        if (!valid) continue;
                        Data.Addon rec = new Data.Addon();
                        rec.id = m.id;
                        rec.type = AddonManifest.TYPE_EXTENSION;
                        rec.name = m.name;
                        rec.version = m.version;
                        rec.versionCode = m.versionCode;
                        rec.packageName = "";
                        rec.path = dir.getAbsolutePath();
                        rec.enabled = false;
                        rec.permissions = joinPermissions(m.permissions);
                        rec.repoUrl = "";
                        rec.signer = "";
                        rec.manifest = manifestJson;
                        rec.installed = true;
                        rec.restricted = true;
                        rec.updated = System.currentTimeMillis();
                        data.saveAddon(rec);
                        changed = true;
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (changed) notifyChanged();
        });
    }

    public void bindEnabledServices() {
        runMain(main, () -> {
            for (Data.Addon a : data.addons()) {
                if (AddonManifest.TYPE_SERVICE.equals(a.type) && a.installed && a.enabled && !a.restricted) {
                    bindServiceAddon(a);
                }
            }
        });
    }

    private void bindServiceAddon(Data.Addon a) {
        runMain(main, () -> {
            if (a == null || !AddonManifest.TYPE_SERVICE.equals(a.type) || !a.installed || !a.enabled || a.restricted) return;
            if (a.packageName == null || a.packageName.isEmpty()) return;
            if (services.containsKey(a.id)) return;
            if (!isPackageTrusted(a)) {
                serviceErrors.put(a.id, "Signature mismatch");
                notifyChanged();
                return;
            }
            serviceErrors.remove(a.id);
            Bound b = new Bound(a.id, a.packageName);
            b.conn = new ServiceConnection() {
                @Override
                public void onServiceConnected(ComponentName name, IBinder binder) {
                    b.svc = IJumpAddonService.Stub.asInterface(binder);
                    b.connected = b.svc != null;
                    b.error = "";
                    serviceErrors.remove(b.id);
                    try {
                        if (b.svc != null) {
                            String mf = b.svc.getManifest();
                            if (mf != null && !mf.isEmpty()) {
                                try {
                                    AddonManifest m = AddonManifest.parse(mf);
                                    if (!a.id.equals(m.id)) throw new IllegalArgumentException("Service manifest id mismatch");
                                    Data.Addon rec = data.addonById(a.id);
                                    if (rec != null && !rec.restricted) {
                                        boolean dirty = false;
                                        if (!mf.equals(rec.manifest)) {
                                            rec.manifest = mf;
                                            dirty = true;
                                        }
                                        if (!m.name.isEmpty() && !m.name.equals(rec.name)) {
                                            rec.name = m.name;
                                            dirty = true;
                                        }
                                        if (!m.version.isEmpty() && !m.version.equals(rec.version)) {
                                            rec.version = m.version;
                                            dirty = true;
                                        }
                                        if (m.versionCode > 0 && m.versionCode != rec.versionCode) {
                                            rec.versionCode = m.versionCode;
                                            dirty = true;
                                        }
                                        String perms = joinPermissions(m.permissions);
                                        if (!perms.equals(rec.permissions == null ? "" : rec.permissions)) {
                                            rec.permissions = perms;
                                            dirty = true;
                                        }
                                        if (dirty) {
                                            rec.updated = System.currentTimeMillis();
                                            data.saveAddon(rec);
                                        }
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                            b.svc.start();
                            b.state = b.svc.getState();
                        }
                    } catch (Throwable t) {
                        b.error = msg(t);
                        serviceErrors.put(b.id, b.error);
                    }
                    notifyChanged();
                }

                @Override
                public void onServiceDisconnected(ComponentName name) {
                    b.connected = false;
                    b.svc = null;
                    b.state = "";
                    services.remove(b.id, b);
                    serviceErrors.put(b.id, "Service disconnected");
                    notifyChanged();
                }

                @Override
                public void onBindingDied(ComponentName name) {
                    b.connected = false;
                    b.svc = null;
                    b.state = "";
                    services.remove(b.id, b);
                    serviceErrors.put(b.id, "Service disconnected");
                    notifyChanged();
                }
            };
            services.put(a.id, b);
            // Some OEM builds block binding a freshly installed package's service until the
            // package has been launched once. Start the optional no-UI init activity first.
            try {
                Intent init = new Intent();
                init.setClassName(a.packageName, a.packageName + ".InitActivity");
                init.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(init);
            } catch (Throwable ignored) {
            }
            main.postDelayed(() -> {
                if (services.get(a.id) != b) return;
                Intent i = new Intent(ACTION_ADDON_SERVICE);
                i.setPackage(a.packageName);
                boolean ok;
                try {
                    ok = ctx.bindService(i, b.conn, Context.BIND_AUTO_CREATE);
                } catch (Throwable t) {
                    ok = false;
                    b.error = msg(t);
                }
                if (!ok) {
                    services.remove(a.id, b);
                    b.error = "Unable to bind service";
                    serviceErrors.put(a.id, b.error);
                    notifyChanged();
                } else {
                    main.postDelayed(() -> {
                        if (services.get(a.id) == b && !b.connected) {
                            try {
                                ctx.unbindService(b.conn);
                            } catch (Throwable ignored) {
                            }
                            services.remove(a.id, b);
                            b.error = "Service did not start";
                            serviceErrors.put(a.id, b.error);
                            notifyChanged();
                        }
                    }, 2500);
                }
            }, 350);
        });
    }

    /**
     * Keeps bound service add-ons responsive while the browser is in the foreground.
     * Some OEM power managers freeze background processes even when a service is bound;
     * a periodic local binder call keeps them awake without touching the network.
     */
    public void startServiceHeartbeat() {
        runMain(main, () -> {
            if (heartbeatActive) return;
            heartbeatActive = true;
            main.postDelayed(heartbeatTick, HEARTBEAT_MS);
        });
    }

    public void stopServiceHeartbeat() {
        runMain(main, () -> {
            heartbeatActive = false;
            main.removeCallbacks(heartbeatTick);
        });
    }

    private final Runnable heartbeatTick = new Runnable() {
        @Override
        public void run() {
            if (!heartbeatActive) return;
            if (services.isEmpty()) {
                main.postDelayed(this, HEARTBEAT_MS);
                return;
            }
            io.execute(() -> {
                for (Bound b : new ArrayList<>(services.values())) {
                    try {
                        if (b.svc != null) {
                            String s = b.svc.getState();
                            if (s != null) b.state = s;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                runMain(main, () -> {
                    if (heartbeatActive) main.postDelayed(heartbeatTick, HEARTBEAT_MS);
                });
            });
        }
    };

    private void unbindServiceAddon(String id) {
        runMain(main, () -> unbindServiceAddonNow(id));
    }

    private void unbindServiceAddonNow(String id) {
        serviceErrors.remove(id);
        Bound b = services.remove(id);
        if (b == null) return;
        try {
            if (b.svc != null) b.svc.stop();
        } catch (Throwable ignored) {
        }
        try {
            if (b.conn != null) ctx.unbindService(b.conn);
        } catch (Throwable ignored) {
        }
    }

    public String serviceState(String id) {
        Bound b = services.get(id);
        if (b == null) return "";
        if (b.svc == null) return "";
        try {
            String s = b.svc.getState();
            if (s != null) {
                b.state = s;
                return s;
            }
        } catch (Throwable t) {
            b.error = msg(t);
        }
        return b.state == null ? "" : b.state;
    }

    public String serviceError(String id) {
        String err = serviceErrors.get(id);
        if (err != null && !err.isEmpty()) return err;
        Bound b = services.get(id);
        return b == null ? "" : (b.error == null ? "" : b.error);
    }

    public boolean isServiceAddonAuthorized(String packageName, String permission) {
        if (packageName == null || packageName.isEmpty()) return false;
        for (Data.Addon a : data.addons()) {
            if (!AddonManifest.TYPE_SERVICE.equals(a.type) || !a.installed || !a.enabled || a.restricted) continue;
            if (!packageName.equals(a.packageName)) continue;
            if (!csvContains(a.permissions, permission)) continue;
            PackageInfo pi = installedPackage(a.packageName);
            if (pi == null) return false;
            String signer = signerFingerprint(pi);
            if (a.signer != null && !a.signer.isEmpty() && !a.signer.equals(signer)) return false;
            return true;
        }
        return false;
    }

    private boolean isPackageTrusted(Data.Addon a) {
        PackageInfo pi = installedPackage(a.packageName);
        if (pi == null) return false;
        String signer = signerFingerprint(pi);
        return a.signer == null || a.signer.isEmpty() || a.signer.equals(signer);
    }

    private static long versionCodeOf(PackageInfo pi) {
        if (pi == null) return 0;
        return Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
    }

    private String appLabel(PackageInfo pi, String fallback) {
        try {
            if (pi != null && pi.applicationInfo != null) {
                CharSequence label = ctx.getPackageManager().getApplicationLabel(pi.applicationInfo);
                if (label != null && label.length() > 0) return label.toString();
            }
        } catch (Throwable ignored) {
        }
        return fallback == null ? "" : fallback;
    }

    private PackageInfo installedPackage(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        try {
            PackageManager pm = ctx.getPackageManager();
            if (Build.VERSION.SDK_INT >= 28) return pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES);
            return pm.getPackageInfo(pkg, PackageManager.GET_SIGNATURES);
        } catch (Throwable t) {
            return null;
        }
    }

    private PackageInfo archiveInfo(File apk) {
        try {
            PackageManager pm = ctx.getPackageManager();
            String path = apk.getAbsolutePath();
            if (Build.VERSION.SDK_INT >= 28) return pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES | PackageManager.GET_SIGNATURES);
            return pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES);
        } catch (Throwable t) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private static String signerFingerprint(PackageInfo pi) {
        if (pi == null) return "";
        Signature[] sigs = null;
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                if (pi.signingInfo != null) {
                    sigs = pi.signingInfo.hasMultipleSigners()
                            ? pi.signingInfo.getApkContentsSigners()
                            : pi.signingInfo.getSigningCertificateHistory();
                }
            } catch (Throwable ignored) {
            }
        }
        if ((sigs == null || sigs.length == 0) && pi.signatures != null) sigs = pi.signatures;
        if (sigs == null || sigs.length == 0) return "";
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(sigs[0].toByteArray());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < digest.length; i++) {
                if (i > 0) sb.append(':');
                sb.append(String.format(Locale.US, "%02X", digest[i] & 0xFF));
            }
            return sb.toString();
        } catch (Throwable t) {
            return "";
        }
    }

    // ---- extension runtime --------------------------------------------------------------
    public void injectExtensions(BrowserTab tab) {
        if (tab == null || tab.web == null || !tab.isHttpPage()) return;
        String url = tab.currentUrl();
        if (url == null || url.isEmpty()) return;
        File base = new File(ctx.getFilesDir(), "addons");
        for (Data.Addon a : data.addons()) {
            if (!AddonManifest.TYPE_EXTENSION.equals(a.type) || !a.enabled || !a.installed || a.restricted) continue;
            AddonManifest m;
            try {
                m = AddonManifest.parse(a.manifest == null ? "" : a.manifest);
            } catch (Throwable t) {
                continue;
            }
            if (!m.matches(url)) continue;
            File dir = a.path != null && !a.path.isEmpty() ? new File(a.path) : new File(base, safeName(a.id));
            if (!dir.isDirectory()) continue;
            for (AddonManifest.ContentScript cs : m.contentScripts) {
                if (!AddonManifest.matchesAny(cs.matches, url)) continue;
                for (String p : cs.css) {
                    try {
                        String css = readFile(new File(dir, p));
                        if (!css.isEmpty()) tab.injectAddonCss("__jump_addon_css_" + safeName(a.id), css);
                    } catch (Throwable ignored) {
                    }
                }
                StringBuilder js = new StringBuilder();
                for (String p : cs.js) {
                    try {
                        String code = readFile(new File(dir, p));
                        if (!code.isEmpty()) {
                            if (js.length() > 0) js.append("\n;\n");
                            js.append(code);
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (js.length() > 0) {
                    tab.injectAddonScript(AddonBridge.wrapContentScript(ctx, a.id, js.toString()));
                }
            }
        }
    }

    // ---- helpers ------------------------------------------------------------------------
    public static String joinPermissions(List<String> perms) {
        if (perms == null || perms.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (String p : perms) {
            if (p == null || p.trim().isEmpty()) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(p.trim());
        }
        return sb.toString();
    }

    public static boolean csvContains(String csv, String value) {
        if (csv == null || value == null) return false;
        for (String p : csv.split(",")) if (p.trim().equals(value)) return true;
        return false;
    }

    public static List<String> permissionsOf(String csv) {
        List<String> out = new ArrayList<>();
        if (csv == null) return out;
        for (String p : csv.split(",")) {
            String t = p.trim();
            if (!t.isEmpty()) out.add(t);
        }
        return out;
    }

    /** Opens a service add-on's own native UI with a single-use token from the bound service. */
    public boolean openServiceUi(Activity a, String id) {
        if (a == null || id == null) return false;
        Bound b = services.get(id);
        if (b == null || b.svc == null) return false;
        Data.Addon rec = data.addonById(id);
        if (rec == null || rec.restricted) return false;
        AddonManifest m = parseManifest(rec);
        if (m == null || m.uiActivity.isEmpty()) return false;
        try {
            String token = b.svc.createUiToken();
            if (token == null || token.isEmpty()) return false;
            String cls = m.uiActivity;
            if (cls.startsWith(".")) cls = rec.packageName + cls;
            Intent i = new Intent();
            i.setClassName(rec.packageName, cls);
            i.putExtra("token", token);
            i.putExtra("night", Theme.isNight(a));
            a.startActivity(i);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static AddonManifest parseManifest(Data.Addon a) {
        if (a == null || a.manifest == null || a.manifest.isEmpty()) return null;
        try {
            return AddonManifest.parse(a.manifest);
        } catch (Throwable t) {
            return null;
        }
    }

    /** Injects scripts supplied by enabled service add-ons with the page.scripts permission. */
    public void injectServiceScripts(BrowserTab tab) {
        if (tab == null || tab.web == null || !tab.isHttpPage()) return;
        final String url = tab.currentUrl();
        if (url == null || url.isEmpty() || services.isEmpty()) return;
        final List<Bound> bound = new ArrayList<>(services.values());
        io.execute(() -> {
            final List<String> js = new ArrayList<>();
            final List<String> css = new ArrayList<>();
            for (Bound b : bound) {
                try {
                    if (b.svc == null) continue;
                    Data.Addon rec = data.addonById(b.id);
                    if (rec == null || !rec.enabled || rec.restricted || !csvContains(rec.permissions, PERM_PAGE_SCRIPTS)) continue;
                    String raw = b.svc.getPageScripts(url);
                    if (raw == null || raw.isEmpty()) continue;
                    JSONObject o = new JSONObject(raw);
                    JSONArray ja = o.optJSONArray("js");
                    if (ja != null) {
                        for (int i = 0; i < ja.length() && js.size() < 50; i++) {
                            String code = ja.optString(i, "");
                            if (!code.isEmpty()) js.add(code);
                        }
                    }
                    JSONArray ca = o.optJSONArray("css");
                    if (ca != null) {
                        for (int i = 0; i < ca.length() && css.size() < 50; i++) {
                            String code = ca.optString(i, "");
                            if (!code.isEmpty()) css.add(code);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            if (js.isEmpty() && css.isEmpty()) return;
            runMain(main, () -> {
                try {
                    if (tab.web == null || !url.equals(tab.currentUrl())) return;
                    int idx = 0;
                    for (String c : css) tab.injectAddonCss("__jump_service_css_" + (idx++), c);
                    for (String code : js) tab.injectAddonScript(code);
                } catch (Throwable ignored) {
                }
            });
        });
    }

    /** Per-add-on host bridge token embedded in injected content scripts and add-on pages. */
    public static String bridgeToken(Context c, String addonId) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((JumpApp.bridgeSecret(c) + ":" + addonId).getBytes(StandardCharsets.UTF_8));
            return hex(digest);
        } catch (Throwable t) {
            return "";
        }
    }

    public static File addonDir(Context c, Data.Addon a) {
        if (a == null) return null;
        File base = new File(c.getApplicationContext().getFilesDir(), "addons");
        return a.path != null && !a.path.isEmpty() ? new File(a.path) : new File(base, safeName(a.id));
    }

    public static String readAddonText(Context c, Data.Addon a, String relative) throws Exception {
        File dir = addonDir(c, a);
        if (dir == null || !dir.isDirectory()) throw new IllegalArgumentException("Add-on files are missing");
        AddonManifest.validateRelativePath(relative);
        File f = new File(dir, relative);
        String root = dir.getCanonicalPath();
        if (!f.getCanonicalPath().startsWith(root + File.separator)) {
            throw new IllegalArgumentException("Unsafe add-on file path");
        }
        if (!f.isFile()) throw new IllegalArgumentException("Add-on file not found");
        return readFile(f);
    }

    private static String safeName(String id) {
        if (id == null) return "addon";
        return id.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    private static String readFile(File f) throws IOException {
        try (FileInputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 2 * 1024 * 1024) throw new IOException("File is too large");
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] kids = f.listFiles();
            if (kids != null) for (File k : kids) deleteRecursive(k);
        }
        f.delete();
    }

    private static void deleteQuietly(File f) {
        try {
            if (f != null && f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format(Locale.US, "%02x", b & 0xFF));
        return sb.toString();
    }

    private static String msg(Throwable t) {
        if (t == null) return "Unknown error";
        String m = t.getMessage();
        return m == null || m.isEmpty() ? t.getClass().getSimpleName() : m;
    }
}

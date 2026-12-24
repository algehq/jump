package dev.alge.jump;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** SQLite storage for bookmarks/favorites, history, downloads, scripts, passwords, sniffed resources and per-site rules. */
public final class Data {
    private static Data sInstance;
    private final Context appContext;
    private final Helper helper;

    private Data(Context c) {
        appContext = c.getApplicationContext();
        helper = new Helper(appContext);
    }

    public static synchronized Data get(Context c) {
        if (sInstance == null) sInstance = new Data(c);
        return sInstance;
    }

    private static final class Helper extends SQLiteOpenHelper {
        Helper(Context c) {
            super(c, "jump.db", null, 7);
        }

        @Override
        public void onCreate(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE bookmarks(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, url TEXT, fav INTEGER DEFAULT 0, folder TEXT DEFAULT '', created INTEGER, position INTEGER DEFAULT 0)");
            db.execSQL("CREATE TABLE history(id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT, url TEXT, time INTEGER, visit INTEGER DEFAULT 1)");
            db.execSQL("CREATE TABLE downloads(id INTEGER PRIMARY KEY AUTOINCREMENT, url TEXT, path TEXT, title TEXT, mime TEXT, total INTEGER DEFAULT 0, done INTEGER DEFAULT 0, status INTEGER DEFAULT 0, time INTEGER, dmid INTEGER DEFAULT -1)");
            db.execSQL("CREATE TABLE site_rules(site TEXT PRIMARY KEY, flags INTEGER DEFAULT 0)");
            db.execSQL("CREATE TABLE site_ua(site TEXT PRIMARY KEY, ua TEXT)");
            createPasswordsTable(db);
            createSniffedTable(db);
            createAddonTables(db);
            createAddonStorageTable(db);
            createIndexes(db);
        }

        @Override
        public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
            if (oldVersion < 3) createPasswordsTable(db);
            if (oldVersion < 4) createSniffedTable(db);
            if (oldVersion < 5) createAddonTables(db);
            if (oldVersion < 6) createAddonStorageTable(db);
            if (oldVersion >= 5 && oldVersion < 7) {
                db.execSQL("ALTER TABLE addons ADD COLUMN restricted INTEGER DEFAULT 0");
            }
            if (oldVersion < 2) createIndexes(db);
            else {
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_passwords_site ON passwords(site)");
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_sniffed_page ON sniffed(page)");
            }
        }

        private static void createPasswordsTable(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS passwords(id INTEGER PRIMARY KEY AUTOINCREMENT, site TEXT, url TEXT, username TEXT, password TEXT, created INTEGER, updated INTEGER)");
        }

        private static void createSniffedTable(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS sniffed(id INTEGER PRIMARY KEY AUTOINCREMENT, page TEXT, url TEXT, type TEXT, time INTEGER, UNIQUE(page, url))");
        }

        private static void createAddonTables(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS addon_repos(url TEXT PRIMARY KEY, name TEXT, index_json TEXT, added INTEGER, fetched INTEGER)");
            db.execSQL("CREATE TABLE IF NOT EXISTS addons(id TEXT PRIMARY KEY, type TEXT, name TEXT, version TEXT, version_code INTEGER, package_name TEXT, path TEXT, enabled INTEGER DEFAULT 0, permissions TEXT, repo_url TEXT, signer TEXT, manifest TEXT, installed INTEGER DEFAULT 0, updated INTEGER, restricted INTEGER DEFAULT 0)");
        }

        private static void createAddonStorageTable(SQLiteDatabase db) {
            db.execSQL("CREATE TABLE IF NOT EXISTS addon_storage(addon_id TEXT, key TEXT, value TEXT, updated INTEGER, PRIMARY KEY(addon_id, key))");
        }

        private static void createIndexes(SQLiteDatabase db) {
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_bookmarks_url ON bookmarks(url)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_url_time ON history(url, time DESC)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_history_time ON history(time DESC)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_downloads_dmid ON downloads(dmid)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_passwords_site ON passwords(site)");
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_sniffed_page ON sniffed(page)");
        }
    }

    private final Map<String, Integer> siteFlagsCache = new HashMap<>();
    private final Map<String, String> siteUaCache = new HashMap<>();
    private int historyWrites = 0;

    // ---- Models -------------------------------------------------------------------------
    public static final class Bookmark {
        public long id;
        public String title, url, folder = "";
        public boolean fav;
        public long created, position;

        public Bookmark() {
        }

        public Bookmark(long id, String title, String url, boolean fav) {
            this.id = id;
            this.title = title;
            this.url = url;
            this.fav = fav;
        }
    }

    public static final class HistoryItem {
        public long id;
        public String title, url;
        public long time;
        public int visit;
    }

    public static final class DownloadItem {
        public long id;
        public String url, path, title, mime;
        public long total, done, time;
        public int status; // 0 pending, 1 running, 2 done, 3 failed, 4 paused, 5 queued
        public long dmid = -1;
    }

    public static final class PasswordItem {
        public long id;
        public String site, url, username, password;
        public long created, updated;
    }

    public static final class AddonRepo {
        public String url, name, indexJson;
        public long added, fetched;
    }

    public static final class Addon {
        public String id, type, name, version, packageName, path, permissions, repoUrl, signer, manifest;
        public int versionCode;
        public boolean enabled, installed, restricted;
        public long updated;
    }

    private static Bookmark readBookmark(Cursor c) {
        Bookmark b = new Bookmark();
        b.id = c.getLong(0);
        b.title = c.getString(1);
        b.url = c.getString(2);
        b.fav = c.getInt(3) == 1;
        b.folder = c.getString(4) == null ? "" : c.getString(4);
        b.created = c.getLong(5);
        b.position = c.getLong(6);
        return b;
    }

    // ---- Bookmarks / favorites ----------------------------------------------------------
    public List<Bookmark> bookmarks(boolean favoritesOnly) {
        List<Bookmark> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id,title,url,fav,folder,created,position FROM bookmarks" + (favoritesOnly ? " WHERE fav=1" : "") + " ORDER BY position ASC, id ASC", null);
        while (c.moveToNext()) out.add(readBookmark(c));
        c.close();
        return out;
    }

    public List<Bookmark> favorites() {
        return bookmarks(true);
    }

    public Bookmark findBookmark(String url) {
        if (url == null) return null;
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,title,url,fav,folder,created,position FROM bookmarks WHERE url=? LIMIT 1", new String[]{url});
        Bookmark b = c.moveToFirst() ? readBookmark(c) : null;
        c.close();
        return b;
    }

    public Bookmark findFavorite(String url) {
        if (url == null) return null;
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,title,url,fav,folder,created,position FROM bookmarks WHERE url=? AND fav=1 LIMIT 1", new String[]{url});
        Bookmark b = c.moveToFirst() ? readBookmark(c) : null;
        c.close();
        return b;
    }

    public Bookmark findBookmarkById(long id) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,title,url,fav,folder,created,position FROM bookmarks WHERE id=? LIMIT 1", new String[]{String.valueOf(id)});
        Bookmark b = c.moveToFirst() ? readBookmark(c) : null;
        c.close();
        return b;
    }

    public long addBookmark(String title, String url, boolean fav, String folder) {
        Bookmark existing = fav ? findFavorite(url) : findBookmark(url);
        if (existing != null && existing.fav == fav) {
            updateBookmark(existing.id, title, url, folder);
            return existing.id;
        }
        ContentValues v = new ContentValues();
        v.put("title", title == null || title.isEmpty() ? Urls.displayUrl(url) : title);
        v.put("url", url);
        v.put("fav", fav ? 1 : 0);
        v.put("folder", folder == null ? "" : folder);
        v.put("created", System.currentTimeMillis());
        v.put("position", countBookmarks(fav));
        return helper.getWritableDatabase().insert("bookmarks", null, v);
    }

    private int countBookmarks(boolean fav) {
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT COUNT(*) FROM bookmarks WHERE fav=?", new String[]{fav ? "1" : "0"});
        int n = c.moveToFirst() ? c.getInt(0) : 0;
        c.close();
        return n;
    }

    public long addBookmark(String title, String url, boolean fav) {
        return addBookmark(title, url, fav, "");
    }

    public void updateBookmark(long id, String title, String url, String folder) {
        ContentValues v = new ContentValues();
        if (title != null) v.put("title", title);
        if (url != null) v.put("url", url);
        if (folder != null) v.put("folder", folder);
        helper.getWritableDatabase().update("bookmarks", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteBookmark(long id) {
        helper.getWritableDatabase().delete("bookmarks", "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteBookmarkByUrl(String url, boolean fav) {
        helper.getWritableDatabase().delete("bookmarks", "url=? AND fav=?", new String[]{url, fav ? "1" : "0"});
    }

    public void reorderBookmarks(List<Bookmark> list) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            for (int i = 0; i < list.size(); i++) {
                ContentValues v = new ContentValues();
                v.put("position", i);
                db.update("bookmarks", v, "id=?", new String[]{String.valueOf(list.get(i).id)});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public List<String> folders() {
        List<String> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT DISTINCT folder FROM bookmarks WHERE folder IS NOT NULL AND folder<>'' ORDER BY folder", null);
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }

    // ---- History ------------------------------------------------------------------------
    private static HistoryItem readHistory(Cursor c) {
        HistoryItem h = new HistoryItem();
        h.id = c.getLong(0);
        h.title = c.getString(1);
        h.url = c.getString(2);
        h.time = c.getLong(3);
        h.visit = c.getInt(4);
        return h;
    }

    public void recordHistory(String title, String url) {
        if (url == null || url.startsWith("about:") || url.startsWith("jump://") || url.startsWith("data:") || url.startsWith("javascript:"))
            return;
        SQLiteDatabase db = helper.getWritableDatabase();
        long id = -1;
        int visit = 1;
        Cursor c = db.rawQuery("SELECT id,visit FROM history WHERE url=? ORDER BY time DESC LIMIT 1", new String[]{url});
        try {
            if (c.moveToFirst()) {
                id = c.getLong(0);
                visit = c.getInt(1) + 1;
            }
        } finally {
            c.close();
        }
        long now = System.currentTimeMillis();
        if (id >= 0) {
            ContentValues v = new ContentValues();
            v.put("title", title == null ? "" : title);
            v.put("time", now);
            v.put("visit", visit);
            db.update("history", v, "id=?", new String[]{String.valueOf(id)});
        } else {
            ContentValues v = new ContentValues();
            v.put("title", title == null ? "" : title);
            v.put("url", url);
            v.put("time", now);
            v.put("visit", 1);
            db.insert("history", null, v);
        }
        if (++historyWrites % 100 == 0) {
            db.execSQL("DELETE FROM history WHERE id NOT IN (SELECT id FROM history ORDER BY time DESC LIMIT 5000)");
        }
    }

    public void updateHistoryTitle(String url, String title) {
        if (title == null || title.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("title", title);
        helper.getWritableDatabase().update("history", v, "url=?", new String[]{url});
    }

    public List<HistoryItem> history(String filter) {
        List<HistoryItem> out = new ArrayList<>();
        String q = "SELECT id,title,url,time,visit FROM history";
        String[] args = null;
        if (filter != null && !filter.isEmpty()) {
            q += " WHERE title LIKE ? OR url LIKE ?";
            args = new String[]{"%" + filter + "%", "%" + filter + "%"};
        }
        q += " ORDER BY time DESC LIMIT 1000";
        Cursor c = helper.getReadableDatabase().rawQuery(q, args);
        while (c.moveToNext()) out.add(readHistory(c));
        c.close();
        return out;
    }

    public void deleteHistory(long id) {
        helper.getWritableDatabase().delete("history", "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteHistoryBySite(String site) {
        helper.getWritableDatabase().delete("history", "url LIKE ?", new String[]{"%" + site + "%"});
    }

    public void clearHistory() {
        helper.getWritableDatabase().delete("history", null, null);
    }

    // ---- Downloads ----------------------------------------------------------------------
    private static DownloadItem readDownload(Cursor c) {
        DownloadItem d = new DownloadItem();
        d.id = c.getLong(0);
        d.url = c.getString(1);
        d.path = c.getString(2);
        d.title = c.getString(3);
        d.mime = c.getString(4);
        d.total = c.getLong(5);
        d.done = c.getLong(6);
        d.status = c.getInt(7);
        d.time = c.getLong(8);
        d.dmid = c.getLong(9);
        return d;
    }

    public long addDownload(String url, String path, String title, String mime) {
        ContentValues v = new ContentValues();
        v.put("url", url);
        v.put("path", path);
        v.put("title", title);
        v.put("mime", mime);
        v.put("time", System.currentTimeMillis());
        v.put("status", 0);
        return helper.getWritableDatabase().insert("downloads", null, v);
    }

    public void updateDownload(long id, String path, String title, String mime, long total, long done, int status) {
        ContentValues v = new ContentValues();
        if (path != null) v.put("path", path);
        if (title != null) v.put("title", title);
        if (mime != null) v.put("mime", mime);
        v.put("total", total);
        v.put("done", done);
        v.put("status", status);
        helper.getWritableDatabase().update("downloads", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setDownloadDmid(long id, long dmid) {
        ContentValues v = new ContentValues();
        v.put("dmid", dmid);
        helper.getWritableDatabase().update("downloads", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void setDownloadStatus(long id, int status) {
        ContentValues v = new ContentValues();
        v.put("status", status);
        helper.getWritableDatabase().update("downloads", v, "id=?", new String[]{String.valueOf(id)});
    }

    public void deleteDownload(long id) {
        helper.getWritableDatabase().delete("downloads", "id=?", new String[]{String.valueOf(id)});
    }

    public List<DownloadItem> downloads() {
        List<DownloadItem> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT id,url,path,title,mime,total,done,status,time,dmid FROM downloads ORDER BY time DESC", null);
        while (c.moveToNext()) out.add(readDownload(c));
        c.close();
        return out;
    }

    // ---- Passwords ----------------------------------------------------------------------
    private PasswordItem readPassword(Cursor c) {
        PasswordItem p = new PasswordItem();
        p.id = c.getLong(0);
        p.site = c.getString(1) == null ? "" : c.getString(1);
        p.url = c.getString(2) == null ? "" : c.getString(2);
        p.username = c.getString(3) == null ? "" : c.getString(3);
        String enc = c.getString(4);
        String dec = Passwords.decrypt(appContext, enc);
        p.password = dec == null ? "" : dec;
        p.created = c.getLong(5);
        p.updated = c.getLong(6);
        return p;
    }

    public List<PasswordItem> passwords() {
        List<PasswordItem> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id,site,url,username,password,created,updated FROM passwords ORDER BY site COLLATE NOCASE, username COLLATE NOCASE", null);
        while (c.moveToNext()) out.add(readPassword(c));
        c.close();
        return out;
    }

    public List<PasswordItem> passwordsForSite(String site) {
        List<PasswordItem> out = new ArrayList<>();
        if (site == null || site.isEmpty()) return out;
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id,site,url,username,password,created,updated FROM passwords WHERE site=? ORDER BY username COLLATE NOCASE", new String[]{site});
        while (c.moveToNext()) out.add(readPassword(c));
        c.close();
        return out;
    }

    public long savePassword(String site, String url, String username, String password) {
        if (site == null || site.isEmpty()) return -1;
        String enc = Passwords.encrypt(appContext, password);
        if (enc == null) return -1;
        String user = username == null ? "" : username;
        long now = System.currentTimeMillis();
        SQLiteDatabase db = helper.getWritableDatabase();
        long id = -1;
        Cursor c = db.rawQuery("SELECT id FROM passwords WHERE site=? AND username=? LIMIT 1", new String[]{site, user});
        try {
            if (c.moveToFirst()) id = c.getLong(0);
        } finally {
            c.close();
        }
        ContentValues v = new ContentValues();
        v.put("site", site);
        v.put("url", url == null ? "" : url);
        v.put("username", user);
        v.put("password", enc);
        v.put("updated", now);
        if (id >= 0) {
            db.update("passwords", v, "id=?", new String[]{String.valueOf(id)});
            return id;
        }
        v.put("created", now);
        return db.insert("passwords", null, v);
    }

    public void deletePassword(long id) {
        helper.getWritableDatabase().delete("passwords", "id=?", new String[]{String.valueOf(id)});
    }

    // ---- Sniffed resources --------------------------------------------------------------
    public void addSniffed(String page, String url, String type) {
        if (page == null || page.isEmpty() || url == null || url.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("page", page);
        v.put("url", url);
        v.put("type", type == null ? "" : type);
        v.put("time", System.currentTimeMillis());
        SQLiteDatabase db = helper.getWritableDatabase();
        long id = db.insertWithOnConflict("sniffed", null, v, SQLiteDatabase.CONFLICT_IGNORE);
        if (id < 0) return;
        db.execSQL("DELETE FROM sniffed WHERE page=? AND id NOT IN (SELECT id FROM sniffed WHERE page=? ORDER BY id ASC LIMIT 200)", new Object[]{page, page});
        db.execSQL("DELETE FROM sniffed WHERE page NOT IN (SELECT page FROM sniffed GROUP BY page ORDER BY MAX(time) DESC LIMIT 30)");
    }

    public List<String[]> sniffedForPage(String page) {
        List<String[]> out = new ArrayList<>();
        if (page == null || page.isEmpty()) return out;
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT url,type FROM sniffed WHERE page=? ORDER BY id ASC LIMIT 200", new String[]{page});
        while (c.moveToNext()) {
            String u = c.getString(0);
            if (u == null || u.isEmpty()) continue;
            out.add(new String[]{u, c.getString(1) == null ? "" : c.getString(1)});
        }
        c.close();
        return out;
    }

    public void clearSniffed(String page) {
        if (page == null || page.isEmpty()) return;
        helper.getWritableDatabase().delete("sniffed", "page=?", new String[]{page});
    }


    // ---- Add-ons ------------------------------------------------------------------------
    public List<AddonRepo> addonRepos() {
        List<AddonRepo> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT url,name,index_json,added,fetched FROM addon_repos ORDER BY added ASC", null);
        while (c.moveToNext()) {
            AddonRepo r = new AddonRepo();
            r.url = c.getString(0);
            r.name = c.getString(1);
            r.indexJson = c.getString(2);
            r.added = c.getLong(3);
            r.fetched = c.getLong(4);
            out.add(r);
        }
        c.close();
        return out;
    }

    public AddonRepo addonRepo(String url) {
        if (url == null) return null;
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT url,name,index_json,added,fetched FROM addon_repos WHERE url=? LIMIT 1", new String[]{url});
        AddonRepo r = null;
        if (c.moveToFirst()) {
            r = new AddonRepo();
            r.url = c.getString(0);
            r.name = c.getString(1);
            r.indexJson = c.getString(2);
            r.added = c.getLong(3);
            r.fetched = c.getLong(4);
        }
        c.close();
        return r;
    }

    public void saveAddonRepo(String url, String name, String indexJson, long added, long fetched) {
        ContentValues v = new ContentValues();
        v.put("url", url);
        v.put("name", name == null ? "" : name);
        v.put("index_json", indexJson == null ? "" : indexJson);
        v.put("added", added);
        v.put("fetched", fetched);
        helper.getWritableDatabase().insertWithOnConflict("addon_repos", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deleteAddonRepo(String url) {
        helper.getWritableDatabase().delete("addon_repos", "url=?", new String[]{url == null ? "" : url});
    }

    private static Addon readAddon(Cursor c) {
        Addon a = new Addon();
        a.id = c.getString(0);
        a.type = c.getString(1);
        a.name = c.getString(2);
        a.version = c.getString(3);
        a.versionCode = c.getInt(4);
        a.packageName = c.getString(5);
        a.path = c.getString(6);
        a.enabled = c.getInt(7) == 1;
        a.permissions = c.getString(8);
        a.repoUrl = c.getString(9);
        a.signer = c.getString(10);
        a.manifest = c.getString(11);
        a.installed = c.getInt(12) == 1;
        a.updated = c.getLong(13);
        a.restricted = c.getInt(14) == 1;
        return a;
    }

    public List<Addon> addons() {
        List<Addon> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id,type,name,version,version_code,package_name,path,enabled,permissions,repo_url,signer,manifest,installed,updated,restricted FROM addons ORDER BY name COLLATE NOCASE", null);
        while (c.moveToNext()) out.add(readAddon(c));
        c.close();
        return out;
    }

    public Addon addonById(String id) {
        if (id == null) return null;
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT id,type,name,version,version_code,package_name,path,enabled,permissions,repo_url,signer,manifest,installed,updated,restricted FROM addons WHERE id=? LIMIT 1", new String[]{id});
        Addon a = c.moveToFirst() ? readAddon(c) : null;
        c.close();
        return a;
    }

    public void saveAddon(Addon a) {
        if (a == null || a.id == null) return;
        ContentValues v = new ContentValues();
        v.put("id", a.id);
        v.put("type", a.type);
        v.put("name", a.name);
        v.put("version", a.version);
        v.put("version_code", a.versionCode);
        v.put("package_name", a.packageName == null ? "" : a.packageName);
        v.put("path", a.path == null ? "" : a.path);
        v.put("enabled", a.enabled ? 1 : 0);
        v.put("permissions", a.permissions == null ? "" : a.permissions);
        v.put("repo_url", a.repoUrl == null ? "" : a.repoUrl);
        v.put("signer", a.signer == null ? "" : a.signer);
        v.put("manifest", a.manifest == null ? "" : a.manifest);
        v.put("installed", a.installed ? 1 : 0);
        v.put("restricted", a.restricted ? 1 : 0);
        v.put("updated", a.updated);
        helper.getWritableDatabase().insertWithOnConflict("addons", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deleteAddon(String id) {
        helper.getWritableDatabase().delete("addons", "id=?", new String[]{id == null ? "" : id});
    }

    public void setAddonEnabled(String id, boolean enabled) {
        ContentValues v = new ContentValues();
        v.put("enabled", enabled ? 1 : 0);
        v.put("updated", System.currentTimeMillis());
        helper.getWritableDatabase().update("addons", v, "id=?", new String[]{id == null ? "" : id});
    }

    public void setAddonRestricted(String id, boolean restricted, boolean enabled) {
        ContentValues v = new ContentValues();
        v.put("restricted", restricted ? 1 : 0);
        v.put("enabled", enabled ? 1 : 0);
        v.put("updated", System.currentTimeMillis());
        helper.getWritableDatabase().update("addons", v, "id=?", new String[]{id == null ? "" : id});
    }

    public void setAddonInstalled(String id, boolean installed, boolean enabled, String signer) {
        ContentValues v = new ContentValues();
        v.put("installed", installed ? 1 : 0);
        v.put("enabled", enabled ? 1 : 0);
        if (signer != null) v.put("signer", signer);
        v.put("updated", System.currentTimeMillis());
        helper.getWritableDatabase().update("addons", v, "id=?", new String[]{id == null ? "" : id});
    }

    // ---- Add-on storage -----------------------------------------------------------------
    public String addonStorageGet(String addonId, String key) {
        if (addonId == null || key == null) return null;
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT value FROM addon_storage WHERE addon_id=? AND key=? LIMIT 1", new String[]{addonId, key});
        String v = c.moveToFirst() ? c.getString(0) : null;
        c.close();
        return v;
    }

    public void addonStorageSet(String addonId, String key, String value) {
        if (addonId == null || key == null) return;
        ContentValues v = new ContentValues();
        v.put("addon_id", addonId);
        v.put("key", key);
        v.put("value", value == null ? "" : value);
        v.put("updated", System.currentTimeMillis());
        helper.getWritableDatabase().insertWithOnConflict("addon_storage", null, v, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void addonStorageRemove(String addonId, String key) {
        if (addonId == null || key == null) return;
        helper.getWritableDatabase().delete("addon_storage", "addon_id=? AND key=?", new String[]{addonId, key});
    }

    public void addonStorageClear(String addonId) {
        if (addonId == null) return;
        helper.getWritableDatabase().delete("addon_storage", "addon_id=?", new String[]{addonId});
    }

    public List<String> addonStorageKeys(String addonId) {
        List<String> out = new ArrayList<>();
        if (addonId == null) return out;
        Cursor c = helper.getReadableDatabase().rawQuery(
                "SELECT key FROM addon_storage WHERE addon_id=? ORDER BY key", new String[]{addonId});
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }

    // ---- Site rules ---------------------------------------------------------------------
    public int siteFlags(String site) {
        if (site == null || site.isEmpty()) return 0;
        synchronized (this) {
            Integer cached = siteFlagsCache.get(site);
            if (cached != null) return cached;
        }
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT flags FROM site_rules WHERE site=?", new String[]{site});
        int f = c.moveToFirst() ? c.getInt(0) : 0;
        c.close();
        synchronized (this) {
            siteFlagsCache.put(site, f);
        }
        return f;
    }

    public void setSiteFlags(String site, int flags) {
        if (site == null || site.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("site", site);
        v.put("flags", flags);
        helper.getWritableDatabase().insertWithOnConflict("site_rules", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        synchronized (this) {
            siteFlagsCache.put(site, flags);
        }
    }

    public List<String> configuredSites() {
        List<String> out = new ArrayList<>();
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT site FROM site_rules ORDER BY site", null);
        while (c.moveToNext()) out.add(c.getString(0));
        c.close();
        return out;
    }

    public String siteUa(String site) {
        if (site == null || site.isEmpty()) return null;
        synchronized (this) {
            if (siteUaCache.containsKey(site)) return siteUaCache.get(site);
        }
        Cursor c = helper.getReadableDatabase().rawQuery("SELECT ua FROM site_ua WHERE site=?", new String[]{site});
        String ua = c.moveToFirst() ? c.getString(0) : null;
        c.close();
        synchronized (this) {
            siteUaCache.put(site, ua);
        }
        return ua;
    }

    public void setSiteUa(String site, String ua) {
        if (site == null || site.isEmpty()) return;
        ContentValues v = new ContentValues();
        v.put("site", site);
        v.put("ua", ua);
        helper.getWritableDatabase().insertWithOnConflict("site_ua", null, v, SQLiteDatabase.CONFLICT_REPLACE);
        synchronized (this) {
            siteUaCache.put(site, ua);
        }
    }

    public void clearAllWebData() {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.delete("history", null, null);
        db.delete("site_rules", null, null);
        db.delete("site_ua", null, null);
        synchronized (this) {
            siteFlagsCache.clear();
            siteUaCache.clear();
        }
    }
}

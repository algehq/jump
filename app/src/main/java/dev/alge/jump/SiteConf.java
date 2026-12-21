package dev.alge.jump;

/** Per-site configuration flags stored in the site_rules table. */
public final class SiteConf {
    private SiteConf() {
    }

    public static final int JS_OFF = 1;
    public static final int DESKTOP = 2;
    public static final int ADBLOCK_OFF = 4;
    public static final int IMAGES_BLOCK = 8;
    public static final int COOKIES_BLOCK = 16;

    public static int flags(android.content.Context c, String url) {
        return Data.get(c).siteFlags(Urls.siteKey(url));
    }

    public static void setFlag(android.content.Context c, String url, int flag, boolean on) {
        String site = Urls.siteKey(url);
        if (site.isEmpty()) return;
        int f = Data.get(c).siteFlags(site);
        f = on ? (f | flag) : (f & ~flag);
        Data.get(c).setSiteFlags(site, f);
    }

    public static boolean has(android.content.Context c, String url, int flag) {
        return (flags(c, url) & flag) != 0;
    }
}

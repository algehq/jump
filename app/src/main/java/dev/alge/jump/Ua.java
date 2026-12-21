package dev.alge.jump;

import android.content.Context;

/** User-agent presets and per-site overrides. */
public final class Ua {
    private Ua() {
    }

    public static final String[] NAMES = {"Android (Phone)", "Android (Tablet)", "Custom", "iPad", "iPhone", "macOS",
            "Symbian", "Windows (Chrome)", "Windows (IE 11)"};

    private static final String PHONE = "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
    private static final String TABLET = "Mozilla/5.0 (Linux; Android 14; Tablet) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final String IPAD = "Mozilla/5.0 (iPad; CPU OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1";
    private static final String IPHONE = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.5 Mobile/15E148 Safari/604.1";
    private static final String MAC = "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final String SYMBIAN = "Mozilla/5.0 (SymbianOS/9.4; Series60/5.0 NokiaN97-1/20.0.019; Profile/MIDP-2.1 Configuration/CLDC-1.1) AppleWebKit/525 (KHTML, like Gecko) BrowserNG/7.1.18124";
    private static final String WIN_CHROME = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36";
    private static final String WIN_IE = "Mozilla/5.0 (Windows NT 10.0; WOW64; Trident/7.0; rv:11.0) like Gecko";
    public static final String DESKTOP_UA = WIN_CHROME;

    public static String preset(Context c, int choice) {
        switch (choice) {
            case 0:
                return PHONE;
            case 1:
                return TABLET;
            case 2: {
                String custom = Prefs.get(c).uaString();
                return custom == null || custom.trim().isEmpty() ? PHONE : custom.trim();
            }
            case 3:
                return IPAD;
            case 4:
                return IPHONE;
            case 5:
                return MAC;
            case 6:
                return SYMBIAN;
            case 7:
                return WIN_CHROME;
            case 8:
                return WIN_IE;
            default:
                return PHONE;
        }
    }

    public static String forTab(Context c, String url, boolean desktop) {
        Data d = Data.get(c);
        String site = Urls.siteKey(url);
        String siteUa = site.isEmpty() ? null : d.siteUa(site);
        if (siteUa != null && !siteUa.isEmpty()) return siteUa;
        if (desktop || SiteConf.has(c, url, SiteConf.DESKTOP)) return DESKTOP_UA;
        return preset(c, Prefs.get(c).uaChoice());
    }
}

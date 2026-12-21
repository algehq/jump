package dev.alge.jump;

import android.content.Context;
import android.net.Uri;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Ad filter engine. Supports the commonly used Adblock Plus subset:
 *   ||example.com^        domain anchor
 *   /path/fragment        URL substring
 *   @@||example.com^      exception
 *   example.com##.banner  cosmetic (element hiding) rule
 *   example.com#@#.banner cosmetic exception
 * plus "*" wildcards and "|" anchors. Built-in rules can be switched off and a user list can be
 * edited from General > Ad blocking.
 */
public final class AdBlock {
    private static final String[] BUILTIN = {
            "||doubleclick.net^", "||googlesyndication.com^", "||googleadservices.com^", "||google-analytics.com^",
            "||googletagmanager.com^", "||googletagservices.com^", "||adservice.google.com^", "||pagead2.googlesyndication.com^",
            "||partner.googleadservices.com^", "||adsafeprotected.com^", "||scorecardresearch.com^", "||quantserve.com^",
            "||adnxs.com^", "||adnxs-simple.com^", "||criteo.com^", "||criteo.net^", "||taboola.com^", "||outbrain.com^",
            "||popads.net^", "||popcash.net^", "||propellerads.com^", "||onclickads.net^", "||adcash.com^",
            "||moatads.com^", "||rubiconproject.com^", "||openx.net^", "||pubmatic.com^", "||casalemedia.com^",
            "||amazon-adsystem.com^", "||adsrvr.org^", "||bidswitch.net^", "||contextweb.com^", "||gumgum.com^",
            "||indexww.com^", "||lijit.com^", "||mathtag.com^", "||media.net^", "||mgid.com^", "||revcontent.com^",
            "||sharethrough.com^", "||sovrn.com^", "||spotxchange.com^", "||teads.tv^", "||tremorhub.com^", "||yieldmo.com^",
            "||zedo.com^", "||zemanta.com^", "||adform.net^", "||adroll.com^", "||adsymptotic.com^", "||smartadserver.com^",
            "||stickyadstv.com^", "||flashtalking.com^", "||serving-sys.com^", "||innovid.com^", "||spotx.tv^",
            "||2mdn.net^", "||adfox.ru^", "||adition.com^", "||advertising.com^", "||adap.tv^", "||ads.yahoo.com^",
            "||analytics.yahoo.com^", "||ads.twitter.com^", "||ads-twitter.com^", "||ads.linkedin.com^", "||ads.pinterest.com^",
            "||ads.tiktok.com^", "||analytics.tiktok.com^", "||business-api.tiktok.com^", "||app-measurement.com^",
            "||firebaseinstallations.googleapis.com^", "||crashlytics.com^", "||adjust.com^", "||appsflyer.com^",
            "||branch.io^", "||kochava.com^", "||singular.net^", "||amplitude.com^", "||mixpanel.com^", "||segment.io^",
            "||hotjar.com^", "||fullstory.com^", "||mouseflow.com^", "||clarity.ms^", "||yandex.ru/metrika^",
            "||mc.yandex.ru^", "||top-fwz1.mail.ru^", "||criteo.net^", "||adkernel.com^", "||adnium.com^",
            "||adpushup.com^", "||adsbygoogle^", "||adsco.re^", "||adskeeper.com^", "||adspyglass.com^",
            "||adtng.com^", "||adultforce.com^", "||a-ads.com^", "||bidvertiser.com^", "||buysellads.com^",
            "||chitika.com^", "||clickadu.com^", "||clickaine.com^", "||clickmagick.com^", "||cointraffic.io^",
            "||convertlanguage.com^", "||disqusads.com^", "||ezoic.net^", "||hilltopads.net^", "||infolinks.com^",
            "||juicyads.com^", "||kadam.net^", "||mediavine.com^", "||monetag.com^", "||nitropay.com^",
            "||onesignal.com^", "||exoclick.com^", "||adsterra.com^", "||acint.net^", "||clickbux.net^",
            "/pagead/", "/adserver/", "/adimages/", "/advert/", "/ads/media/", "/banners/", "/clicktrack/", "/hittrack/",
            "/show_ads", "/smartbanner/", "/sideads/", "/viewad/", "/ad/third-party", "/ads.js", "/ads.min.js",
            "/googleads.js", "/prebid.js", "/gpt.js", "/analytics.js", "/gtag/js", "/fbevents.js", "/adsense/",
            "/adblock-detector", "/popunder", "/adframe", "/sponsored/", "/promoted/", "/tracking/", "/telemetry/",
            "@@||www.google.com/search^", "@@||www.google.com/url^", "@@||google.com/recaptcha^", "@@||gstatic.com^",
            "doubleclick.net##.ads", "googlesyndication.com##.ads", "##.adsbygoogle", "##.ad-banner", "##.ad-container",
            "##.ad-slot", "##.ad-wrapper", "##.ads-container", "##.advertisement", "##.ad-unit", "##.sponsored-ads",
            "##.popup-ad", "##.interstitial-ad", "##[id^='google_ads_iframe']", "##[id^='div-gpt-ad']",
            "##ins.adsbygoogle", "##[data-ad-slot]", "##[data-ad-client]", "##.adsbox", "##.ad-placeholder"
    };

    private static AdBlock sInstance;
    private final Context ctx;
    private final List<Rule> builtin = new ArrayList<>();
    private final List<Rule> custom = new ArrayList<>();
    private final List<String> cosmetic = new ArrayList<>();
    private final List<String> cosmeticExcept = new ArrayList<>();
    private long listStamp = -1;

    private static final class Rule {
        boolean exception;
        boolean domainAnchor;
        boolean pathOnly;
        String host;
        Pattern regex;

        boolean matches(String url, String host, String pageHost) {
            if (pathOnly) return regex.matcher(url).find();
            if (host != null) {
                return host.equals(this.host) || host.endsWith("." + this.host);
            }
            return regex != null && regex.matcher(url).find();
        }
    }

    private AdBlock(Context c) {
        ctx = c.getApplicationContext();
        parseInto(BUILTIN, builtin, null, null);
    }

    public static synchronized AdBlock get(Context c) {
        if (sInstance == null) sInstance = new AdBlock(c);
        return sInstance;
    }

    /** Adds or replaces a rule line (used by the "Add filter" UI). */
    public synchronized String addRule(String line) {
        line = line == null ? "" : line.trim();
        if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) return "Empty or comment";
        String err = validate(line);
        if (err != null) return err;
        List<String> lines = readCustomLines();
        for (String l : lines) if (l.equals(line)) return "The filter already exists";
        lines.add(line);
        writeCustomLines(lines);
        rebuildCustom();
        return null;
    }

    public String validate(String line) {
        String l = line.trim();
        if (l.contains("##") || l.contains("#@#")) {
            String[] p = l.contains("#@#") ? l.split("#@#", 2) : l.split("##", 2);
            if (p[1].trim().isEmpty()) return "Invalid selector";
            return null;
        }
        if (l.startsWith("@@")) l = l.substring(2);
        if (l.startsWith("||")) l = l.substring(2);
        if (l.startsWith("|")) l = l.substring(1);
        if (l.endsWith("|")) l = l.substring(0, l.length() - 1);
        if (l.endsWith("^")) l = l.substring(0, l.length() - 1);
        if (l.isEmpty()) return "Invalid filter";
        return null;
    }

    public synchronized List<String> customRules() {
        return readCustomLines();
    }

    public synchronized void removeRule(String line) {
        List<String> lines = readCustomLines();
        lines.remove(line);
        writeCustomLines(lines);
        rebuildCustom();
    }

    private File customFile() {
        return new File(ctx.getFilesDir(), "custom_filters.txt");
    }

    private List<String> readCustomLines() {
        List<String> out = new ArrayList<>();
        File f = customFile();
        if (!f.exists()) return out;
        try (BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), StandardCharsets.UTF_8))) {
            String l;
            while ((l = r.readLine()) != null) {
                l = l.trim();
                if (!l.isEmpty() && !l.startsWith("!")) out.add(l);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    private void writeCustomLines(List<String> lines) {
        try {
            StringBuilder sb = new StringBuilder();
            for (String l : lines) sb.append(l).append('\n');
            java.io.FileOutputStream fo = new java.io.FileOutputStream(customFile());
            fo.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            fo.close();
        } catch (Exception ignored) {
        }
    }

    private synchronized void ensureCustom() {
        File f = customFile();
        long stamp = f.exists() ? f.lastModified() : 0;
        if (stamp != listStamp) {
            listStamp = stamp;
            rebuildCustom();
        }
    }

    private void rebuildCustom() {
        custom.clear();
        cosmeticExcept.clear();
        List<String> cos = new ArrayList<>();
        for (String line : readCustomLines()) {
            if (line.contains("#@#")) {
                String[] p = line.split("#@#", 2);
                String sel = p[1].trim();
                if (p[0].isEmpty() || p[0].equals("*")) {
                    for (int i = cosmetic.size() - 1; i >= 0; i--) {
                        String c = cosmetic.get(i);
                        if (c.equals("##" + sel) || c.endsWith("##" + sel)) cosmetic.remove(i);
                    }
                } else cosmeticExcept.add(p[0] + "#" + sel);
                continue;
            }
            if (line.contains("##")) {
                cosmetic.add(line);
                continue;
            }
            List<Rule> target = new ArrayList<>();
            parseInto(new String[]{line}, target, null, null);
            custom.addAll(target);
        }
        customCosmetic = cos;
    }

    private List<String> customCosmetic = new ArrayList<>();

    private static void parseInto(String[] lines, List<Rule> out, List<String> ignored1, List<String> ignored2) {
        for (String raw : lines) {
            String l = raw.trim();
            if (l.isEmpty() || l.startsWith("!") || l.startsWith("[") || l.contains("##") || l.contains("#@#")) continue;
            Rule r = new Rule();
            if (l.startsWith("@@")) {
                r.exception = true;
                l = l.substring(2);
            }
            if (l.startsWith("||")) {
                l = l.substring(2);
                int end = l.length();
                for (int i = 0; i < l.length(); i++) {
                    char ch = l.charAt(i);
                    if (ch == '^' || ch == '/' || ch == '|' || ch == '*') {
                        end = i;
                        break;
                    }
                }
                String host = l.substring(0, end).toLowerCase(Locale.ROOT);
                if (host.matches("[a-z0-9.-]+\\.[a-z]{2,}|[a-z0-9.-]+")) {
                    r.domainAnchor = true;
                    r.host = host;
                    out.add(r);
                    continue;
                }
            }
            boolean anchors = false, endAnchor = false;
            if (l.startsWith("|")) {
                l = l.substring(1);
                anchors = true;
            }
            if (l.endsWith("|")) {
                l = l.substring(0, l.length() - 1);
                endAnchor = true;
            }
            boolean hasWild = l.contains("*") || l.contains("^");
            if (l.startsWith("/") && l.endsWith("/") && l.length() > 2) {
                try {
                    r.pathOnly = true;
                    r.regex = Pattern.compile(l.substring(1, l.length() - 1));
                    out.add(r);
                    continue;
                } catch (Exception ignored) {
                }
            }
            if (!hasWild && !anchors && !endAnchor) {
                r.pathOnly = true;
                r.regex = Pattern.compile(Pattern.quote(l));
                out.add(r);
                continue;
            }
            StringBuilder re = new StringBuilder();
            if (anchors) re.append("^");
            for (int i = 0; i < l.length(); i++) {
                char ch = l.charAt(i);
                if (ch == '*') re.append(".*");
                else if (ch == '^') re.append("(?:[^A-Za-z0-9_.%-]|$)");
                else re.append(Pattern.quote(String.valueOf(ch)));
            }
            if (endAnchor) re.append("$");
            try {
                r.regex = Pattern.compile(re.toString());
                r.pathOnly = anchors || endAnchor;
                out.add(r);
            } catch (Exception ignored) {
            }
        }
    }

    public static boolean siteDisabled(Context c, String pageUrl) {
        String site = Urls.siteKey(pageUrl);
        if (site.isEmpty()) return false;
        return (Data.get(c).siteFlags(site) & SiteConf.ADBLOCK_OFF) != 0;
    }

    /** Returns true when the request must be blocked. */
    public boolean shouldBlock(String url, String pageUrl) {
        Prefs p = Prefs.get(ctx);
        if (!p.adBlock()) return false;
        if (!Urls.isHttp(url)) return false;
        if (url.startsWith("data:") || url.startsWith("blob:")) return false;
        if (pageUrl != null && siteDisabled(ctx, pageUrl)) return false;
        ensureCustom();
        String host = Urls.host(url).toLowerCase(Locale.ROOT);
        if (host.isEmpty()) return false;
        String pageHost = pageUrl == null ? "" : Urls.host(pageUrl).toLowerCase(Locale.ROOT);
        // never block the page's own first-party host unless an explicit custom rule says so
        boolean exception = false;
        if (p.builtinFilters()) {
            Rule ex = matchAny(builtin, url, host, pageHost, true);
            if (ex != null) exception = true;
        }
        Rule cex = matchAny(custom, url, host, pageHost, true);
        if (cex != null) exception = true;
        if (exception) return false;
        if (p.builtinFilters()) {
            for (Rule r : builtin) {
                if (r.exception) continue;
                if (r.domainAnchor && r.host.equals(pageHost)) continue;
                if (r.domainAnchor && r.host.equals(host) && isFirstPartySubresource(url)) {
                    // still block known ad hosts (they are not the page host in the normal case)
                }
                if (r.matches(url, host, pageHost)) return true;
            }
        }
        for (Rule r : custom) {
            if (r.exception) continue;
            if (r.matches(url, host, pageHost)) return true;
        }
        return false;
    }

    private static boolean isFirstPartySubresource(String url) {
        return false;
    }

    private static Rule matchAny(List<Rule> rules, String url, String host, String pageHost, boolean exceptionsOnly) {
        for (Rule r : rules) {
            if (exceptionsOnly && !r.exception) continue;
            if (r.matches(url, host, pageHost)) return r;
        }
        return null;
    }

    public boolean isBlockedByUser(String url) {
        ensureCustom();
        String host = Urls.host(url).toLowerCase(Locale.ROOT);
        for (Rule r : custom) if (!r.exception && r.matches(url, host, "")) return true;
        return false;
    }

    /** Cosmetic CSS for a page: generic selectors plus host-scoped rules. */
    public String cosmeticCss(String pageUrl) {
        ensureCustom();
        String site = Urls.siteKey(pageUrl);
        StringBuilder sb = new StringBuilder();
        for (String line : cosmetic) {
            int i = line.indexOf("##");
            String host = line.substring(0, i).trim().toLowerCase(Locale.ROOT);
            String sel = line.substring(i + 2).trim();
            if (sel.isEmpty()) continue;
            if (host.isEmpty() || host.equals("*")) {
                if (!isCosmeticExcepted("*", sel)) sb.append(sel).append("{display:none !important}\n");
            } else if (site.equals(host) || site.endsWith("." + host)) {
                if (!isCosmeticExcepted(site, sel)) sb.append(sel).append("{display:none !important}\n");
            }
        }
        return sb.toString();
    }

    private boolean isCosmeticExcepted(String site, String sel) {
        for (String ex : cosmeticExcept) {
            if (ex.equals(site + "#" + sel) || ex.equals("*#" + sel)) return true;
        }
        return false;
    }

    /** Rules per site for the "Blocked list" editor / per-site dialog info. */
    public List<String> rulesForHost(String host) {
        List<String> out = new ArrayList<>();
        ensureCustom();
        for (String l : readCustomLines()) {
            if (host == null || host.isEmpty() || l.toLowerCase(Locale.ROOT).contains(host.toLowerCase(Locale.ROOT))) out.add(l);
        }
        return out;
    }

    public static String summarizeSaved(Context c) {
        long bytes = Prefs.get(c).blockedBytesSaved();
        if (bytes >= 1024 * 1024) return String.format(Locale.US, "%.1f MB", bytes / 1048576.0);
        if (bytes >= 1024) return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        return bytes + " B";
    }
}

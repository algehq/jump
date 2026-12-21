package dev.alge.jump;

import android.content.Context;

/** Page-level injections: colour scheme, image blocking, custom CSS, site tweaks. */
public final class Inject {
    private Inject() {
    }

    /** Applies night/day colour-scheme hints and image blocking CSS to the loaded page. */
    public static void applyNightAndMedia(BrowserTab tab) {
        Context c = tab.ctx();
        Prefs p = Prefs.get(c);
        StringBuilder css = new StringBuilder();
        boolean night = Theme.isNight(c);
        if (night) {
            css.append("html{color-scheme:dark !important;}");
        } else {
            css.append("html{color-scheme:light !important;}");
        }
        if (tab.imagesBlocked()) {
            css.append("img,picture,video{visibility:hidden !important;}");
        }
        String custom = p.getString("site_css", null);
        if (custom != null && !custom.isEmpty()) css.append(custom);
        // dark scrollbar/selection polish
        if (night) {
            css.append("::selection{background:rgba(111,141,225,.45);}");
        }
        // "night filter" dims non-dark pages slightly (default 77 in dark mode in the reference)
        int filter = p.getInt("nightfilter", night ? 77 : 0);
        if (night && filter > 0 && filter < 255) {
            String js = "(function(){try{var e=document.getElementById('__jump_night_filter');if(!e){e=document.createElement('style');e.id='__jump_night_filter';(document.head||document.documentElement).appendChild(e);}e.textContent='html{filter:brightness(" + (1.0f - filter / 255f) + ") invert(" + (filter > 200 ? 1 : 0) + ");}';}catch(e){}})();";
            // handled softly through colour-scheme only; brightness filter is opt-in via prefs "nightfilter_apply"
            if (p.getBool("nightfilter_apply", false)) tab.evaluate(js, null);
        }
        tab.injectCss(css.toString());
        // Do Not Track / GPC JS shim
        if (p.dnt()) tab.evaluate("try{Object.defineProperty(navigator,'doNotTrack',{get:function(){return '1'}});}catch(e){}", null);
        if (p.doNotSell()) tab.evaluate("try{Object.defineProperty(navigator,'globalPrivacyControl',{get:function(){return true}});}catch(e){}", null);
        if (p.disableWebRtc()) tab.evaluate("try{window.RTCPeerConnection=undefined;window.webkitRTCPeerConnection=undefined;}catch(e){}", null);
        // bridge secret + helper hooks available to every injected script
        tab.evaluate("window.__JUMP_SECRET__=" + HomePage.jsString(JumpApp.bridgeSecret(c)) + ";", null);
        tab.evaluate(Js.HELPERS, null);
        if (p.getString("site_css", null) == null) {
            // nothing
        }
    }
}

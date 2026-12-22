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
        if (tab.imagesBlocked()) {
            css.append("img,picture,video{visibility:hidden !important;}");
        }
        String custom = p.getString("site_css", null);
        if (custom != null && !custom.isEmpty()) css.append(custom);
        // dark scrollbar/selection polish
        if (night) {
            css.append("::selection{background:rgba(224,107,71,.35);}");
        } else {
            css.append("::selection{background:rgba(196,62,24,.25);}");
        }
        tab.injectCss(css.toString());
        tab.applyNightFilter();
        // Do Not Track / GPC JS shim
        if (p.dnt()) tab.evaluate("try{Object.defineProperty(navigator,'doNotTrack',{get:function(){return '1'}});}catch(e){}", null);
        if (p.doNotSell()) tab.evaluate("try{Object.defineProperty(navigator,'globalPrivacyControl',{get:function(){return true}});}catch(e){}", null);
        if (p.disableWebRtc()) tab.evaluate("try{window.RTCPeerConnection=undefined;window.webkitRTCPeerConnection=undefined;}catch(e){}", null);
        if (SiteConf.has(c, tab.url, SiteConf.COOKIES_BLOCK)) {
            tab.evaluate("try{Object.defineProperty(document,'cookie',{configurable:true,get:function(){return ''},set:function(v){}});}catch(e){}", null);
        }
        // bridge secret + helper hooks available to every injected script
        tab.evaluate("window.__JUMP_SECRET__=" + HomePage.jsString(JumpApp.bridgeSecret(c)) + ";", null);
        tab.evaluate(Js.HELPERS, null);
    }
}

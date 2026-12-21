package dev.alge.jump;

import android.content.Context;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

/**
 * Builds the HTML for about:home. Structure, CSS metrics, swipe-down gesture, suggestion binding
 * and the native bridge protocol follow the home-page builder recovered from the reference app;
 * the logo and palette are Jump's own.
 */
public final class HomePage {
    private HomePage() {
    }

    public static final String LOGO_SVG =
            "<svg class=\"jump-logo\" width=\"100\" height=\"73\" viewBox=\"0 0 124 90\" fill=\"none\" xmlns=\"http://www.w3.org/2000/svg\">"
                    + "<circle cx=\"60\" cy=\"45\" r=\"41\" stroke=\"var(--logo-ring)\" stroke-width=\"2\"/>"
                    + "<circle cx=\"60\" cy=\"45\" r=\"30\" fill=\"var(--logo-disc)\"/>"
                    + "<path d=\"M36 31 L50 45 L36 59\" stroke=\"var(--logo-trail1)\" stroke-width=\"5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>"
                    + "<path d=\"M45 24 L58 45 L45 66\" stroke=\"var(--logo-trail2)\" stroke-width=\"4.5\" stroke-linecap=\"round\" stroke-linejoin=\"round\"/>"
                    + "<path d=\"M46 23 L66 43 L46 63 L55 72 L86 44 L86 42 L55 12 Z\" fill=\"url(#jg)\"/>"
                    + "<circle cx=\"97\" cy=\"19\" r=\"4\" fill=\"#7FE3FF\"/>"
                    + "<circle cx=\"104\" cy=\"27\" r=\"1.8\" fill=\"#FFFFFF\" fill-opacity=\".6\"/>"
                    + "<defs><linearGradient id=\"jg\" x1=\"46\" y1=\"12\" x2=\"86\" y2=\"72\" gradientUnits=\"userSpaceOnUse\">"
                    + "<stop stop-color=\"#FFFFFF\"/><stop offset=\"1\" stop-color=\"#9DBBFF\"/></linearGradient></defs>"
                    + "</svg>";

    public static String build(Context ctx, String secret) {
        Prefs p = Prefs.get(ctx);
        boolean night = Theme.isNight(ctx);
        // favinfo packed int: width (7 bits), height (7), radius (7, /200).
        int fi = p.favInfo();
        int iconW = fi & 127;
        if (iconW == 0) iconW = 48;
        int iconH = (fi >> 7) & 127;
        if (iconH == 0) iconH = iconW;
        int radiusRaw = (fi >> 14) & 127;
        int iconR = Math.round(Math.min(iconW, iconH) * radiusRaw / 200f);
        boolean noIcon = ((fi >> 21) & 1) == 1 || ((fi >> 22) & 1) == 1;

        // searchinfo packed int
        int si = p.searchInfo();
        int barRadiusRaw = si & 127;
        if (barRadiusRaw == 0) barRadiusRaw = 100;
        int barRadius = Math.round(Math.min(iconW, iconH) * barRadiusRaw / 200f);
        int barStrokeW = (si >> 21) & 7;
        if (barStrokeW == 0) barStrokeW = 1;
        boolean underline = ((si >> 24) & 1) == 1;

        String textCol = night ? "#dedede" : "#1b1b1b";
        String hintCol = night ? "#aaaaaa" : "#2b2b2b";
        String borderCol = night ? "rgba(255,255,255,0.20)" : "rgba(0,0,0,0.16)";
        String tapCol = night ? "rgba(255,255,255,0.1)" : "rgba(0,0,0,0.1)";
        String logoRing = night ? "rgba(255,255,255,0.14)" : "rgba(0,0,0,0.12)";
        String logoDisc = night ? "rgba(255,255,255,0.05)" : "rgba(0,0,0,0.04)";
        String trail1 = night ? "rgba(255,255,255,0.12)" : "rgba(0,0,0,0.10)";
        String trail2 = night ? "rgba(255,255,255,0.26)" : "rgba(0,0,0,0.20)";
        int bgColor = p.homeBgColor();
        String bgUrl = p.homeBg();
        String customCss = p.getString("home_css", "");

        StringBuilder sb = new StringBuilder(8192);
        sb.append("<!DOCTYPE html><html><head><meta content=\"text/html; charset=utf-8\" http-equiv=\"Content-Type\"/>")
                .append("<meta name=\"color-scheme\" content=\"").append(night ? "dark" : "light").append("\">")
                .append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1, user-scalable=no, minimal-ui\">")
                .append("<title>Homepage</title><style>");
        sb.append(":root{--text:").append(textCol).append(";--hint:").append(hintCol).append(";--border:").append(borderCol)
                .append(";--logo-ring:").append(logoRing).append(";--logo-disc:").append(logoDisc)
                .append(";--logo-trail1:").append(trail1).append(";--logo-trail2:").append(trail2).append(";}");
        sb.append("* { padding:0; margin:0; box-sizing:border-box; user-drag:none; -webkit-user-drag:none; }");
        sb.append("html { height:100%; overscroll-behavior-y:none; -webkit-focus-ring-color: transparent; -webkit-tap-highlight-color: ")
                .append(tapCol).append("; -webkit-user-select:none; user-select:none; font-family:-apple-system,system-ui,sans-serif; }");
        sb.append("html { background:").append(night ? "#121212" : "#ffffff").append("; }");
        if (bgColor != 0) {
            sb.append("html { background:").append(String.format("#%06x", bgColor & 0xFFFFFF)).append("; }");
        }
        if (bgUrl != null && !bgUrl.isEmpty()) {
            sb.append("html { background:url('").append(bgUrl).append("') center/cover no-repeat fixed; }");
        }
        sb.append("body { min-height:100%; max-width:100%; width:600px; margin:auto; text-align:center; }");
        sb.append("#content { position:absolute; max-width:600px; width:100%; }");
        sb.append(".logo { position:relative; display:inline-block; max-width:100%; vertical-align:middle; -webkit-tap-highlight-color:transparent; text-decoration:none; }");
        sb.append(".logo:active::after { content:''; position:absolute; inset:0; border-radius:12px; background:currentColor; opacity:.12; pointer-events:none; }");
        sb.append(".logo .jump-logo { display:block; }");
        sb.append(".logo .logo-text { display:inline-block; padding:4px 14px; font-size:46px; font-weight:700; font-style:italic; color:var(--text); letter-spacing:-1px; }");
        sb.append(".logo .logo-html { display:inline-block; color:var(--text); }");
        sb.append(".search_part { display:table; vertical-align:middle; width:90%; max-width:600px; margin:0 auto 20px; padding:0; }");
        sb.append(".search_bar_wrapper { position:relative; display:table; width:100%; margin:15px auto 0; }");
        sb.append(".search_bar { position:relative; display:table; width:100%; margin:0; }");
        sb.append("input, button { font-family:inherit; }");
        sb.append("#search_input { -webkit-user-select:text; user-select:text; height:46px; padding:0 12px; width:100%; outline:none; border:none; font-size:15px; background-color:transparent; color:inherit; text-align:left; }");
        sb.append("#search_input::placeholder { color:var(--hint); opacity:.85; }");
        sb.append("#search_submit { display:none; outline:none; height:46px; width:56px; float:right; font-size:15px; font-weight:bold; border:none; background-color:transparent; padding:0 10px; color:inherit; }");
        sb.append(".search_bar > span { display:block; overflow:hidden; }");
        sb.append("#search_bar_trigger { position:absolute; inset:0; z-index:1; width:100%; height:46px; padding:0; border:0; border-radius:").append(barRadius).append("px; background:transparent; color:inherit; }");
        sb.append(".search_bar { border").append(underline ? "-bottom" : "").append(":").append(barStrokeW).append("px solid var(--border); border-radius:")
                .append(underline ? "0" : barRadius + "px").append("; background:rgba(").append(night ? "0,0,0,0.0" : "255,255,255,0.0").append("); color:var(--text); }");
        sb.append(".search.icon { width:12px; height:12px; border:solid 2px currentColor; border-radius:100%; -webkit-transform:rotate(-45deg); transform:rotate(-45deg); text-align:center; margin:auto; position:relative; }");
        sb.append(".search.icon:before { content:''; position:absolute; top:10px; left:3px; height:5px; width:2px; background-color:currentColor; }");
        sb.append(".search_bar_active { color:var(--text); background:rgba(128,128,128,0.08); }");
        sb.append(".opSug_wpr { display:none; background:rgba(30,30,32,0.98); border:").append(barStrokeW).append("px solid var(--border); border-radius:0 0 ")
                .append(barRadius).append("px ").append(barRadius)
                .append("px; overflow-y:scroll; line-height:normal; position:absolute; width:100%; max-width:600px; margin:-1px 0 0; z-index:9999; text-align:left; }");
        if (!night) sb.append(".opSug_wpr { background:rgba(250,250,250,0.99); }");
        sb.append(".opSug_wpr::-webkit-scrollbar { width:0; }");
        sb.append(".opSug_wpr table { background:none; padding:0; width:100%; border-spacing:0; }");
        sb.append(".opSug_wpr tr { padding:0; margin:0; display:table-row; }");
        sb.append(".opSug_wpr tr:hover { color:#FFF; background:#7B90E3; }");
        sb.append(".opSug_wpr td { color:var(--text); font-size:14px; padding:10px 17px; background:none; text-align:left; vertical-align:middle; }");
        sb.append("#bookmark_part { text-align:center; max-width:600px; margin:0 auto; padding:0 12px; width:90%; }");
        sb.append("#box_container { text-align:left; margin:0 auto; font-size:0; }");
        sb.append(".box { vertical-align:top; margin:4px 9px 4px; width:").append(iconW).append("px; border:0; position:relative; display:inline-block; text-align:center; }");
        sb.append(".box a { width:100%; height:100%; position:absolute; left:0; top:0; z-index:2; }");
        sb.append(".overlay { position:absolute; left:0; top:0; border-radius:").append(iconR).append("px; width:").append(iconW).append("px; height:").append(iconH).append("px; background-repeat:no-repeat; background-size:cover; background-position:center; }");
        sb.append(".title { border-radius:").append(iconR).append("px; color:#ffffff; width:").append(iconW).append("px; line-height:").append(iconH)
                .append("px; height:").append(iconH).append("px; font-size:15px; overflow:hidden; text-overflow:ellipsis; white-space:nowrap; }");
        sb.append(".url { color:var(--hint); margin:2px 0 0; width:").append(iconW).append("px; height:20px; line-height:20px; white-space:normal; word-wrap:break-word; overflow:hidden; font-size:10px; }");
        sb.append("@supports (display:grid) { #box_container { display:grid; grid-template-columns:repeat(auto-fill, ").append(iconW)
                .append("px); justify-content:space-between; column-gap:18px; width:auto; } .box { margin:4px 0; } }");
        // vertical placement from the reference home page
        sb.append("#content { top:25%; transition:0.14s; }");
        sb.append("@media only screen and (min-height:250px) { #content { top:62px } }");
        sb.append("@media only screen and (min-height:350px) { #content { top:87px } }");
        sb.append("@media only screen and (min-height:450px) { #content { top:135px } }");
        sb.append("@media only screen and (min-height:650px) { #content { top:195px } }");
        sb.append("@media only screen and (min-height:850px) { #content { top:255px } }");
        if (ctx.getResources().getConfiguration().getLayoutDirection() == android.view.View.LAYOUT_DIRECTION_RTL) {
            sb.append("html { direction:rtl; } #search_submit { float:left; }");
        }
        sb.append(customCss);
        sb.append("</style></head><body>");
        sb.append("<div id=\"content\">");
        if (p.showSearchBar()) {
            sb.append("<div class=\"search_part\">");
            sb.append("<a class=\"logo\" href=\"jump://bookmarks\" title=\"Bookmarks\" id=\"logo\">");
            int choice = p.homeLogoChoice();
            if (choice == 2) {
                sb.append("<span class=\"logo-text\">").append(escape(p.homeLogoText())).append("</span>");
            } else if (choice == 3) {
                String html = p.getString("logohtml", "<b>Jump</b>");
                sb.append("<span class=\"logo-html\">").append(html).append("</span>");
            } else if (choice == 4) {
                // none
            } else {
                sb.append(LOGO_SVG);
            }
            sb.append("</a>");
            sb.append("<div class=\"search_bar_wrapper\"><form onsubmit=\"return search()\" class=\"search_bar\" title=\"Search\">");
            sb.append("<button type=\"button\" onclick=\"search()\" id=\"search_submit\" value=\"\" aria-label=\"Search\"><div class=\"search icon\"></div></button>");
            sb.append("<span><input class=\"search\" onfocus=\"showButton()\" onblur=\"hideButton()\" type=\"text\" value=\"\" autocomplete=\"off\" id=\"search_input\" title=\"Search\" inputmode=\"search\" enterkeyhint=\"search\"></span>");
            sb.append("</form>");
            sb.append("<button type=\"button\" id=\"search_bar_trigger\" aria-label=\"Search\"></button></div></div>");
        }
        if (p.showFavorites()) {
            List<Data.Bookmark> favs = Data.get(ctx).favorites();
            if (!favs.isEmpty()) {
                sb.append("<div id=\"bookmark_part\"><div id=\"box_container\">");
                for (int i = 0; i < favs.size(); i++) {
                    Data.Bookmark b = favs.get(i);
                    sb.append(tile(b, noIcon, tileColor(b.url)));
                }
                sb.append("</div></div>");
            }
        }
        sb.append("</div>");
        sb.append("<script type=\"text/javascript\">");
        sb.append("var __JUMP_SECRET__=").append(jsString(secret)).append(";");
        sb.append("function showButton(){var b=document.getElementById('search_submit');if(b)b.style.display='block'}\n");
        sb.append("function hideButton(){var i=document.getElementById('search_input');if(i&&''==i.value){var b=document.getElementById('search_submit');if(b)b.style.display='none'}}\n");
        sb.append("function search(){var a=document.getElementById('search_input');if(!a)return false;if(''!=a.value){try{location.href='jump://search?q='+encodeURIComponent(a.value);}catch(b){}a.value='';b_();a.blur()}return false}\n");
        sb.append("function b_(){var b=document.getElementById('search_submit');if(b)b.style.display='none';var s=document.getElementById('sug_box');if(s)s.style.display='none'}\n");
        sb.append("function callNativeSearch(){location.href='jump://search'}\n");
        sb.append("function initSearchBarTrigger(){var a=document.getElementById('search_bar_trigger'),f=document.querySelector('.search_bar');if(!a||!f||'none'==window.getComputedStyle(a).display)return;f.inert=true;f.setAttribute('aria-hidden','true');var e=f.querySelectorAll('input,button');for(var i=0;i<e.length;i++)e[i].disabled=true;a.addEventListener('click',callNativeSearch,false)}\n");
        // swipe down on the home content to open the native search page (threshold 88.2px)
        sb.append("function initGesture(){var e,t,n=document.getElementById('content');function a(a){var c='touchend'===a.type&&t>88.2;if(null!=t){n.style.transition='';n.style.transform='';n.style.opacity=''}e=null;t=null;c&&callNativeSearch()}document.body.addEventListener('touchstart',function(t){a(t);var n=document.scrollingElement||document.documentElement;1===t.touches.length&&n.scrollTop<=0&&document.activeElement!==document.getElementById('search_input')&&(e=t.touches[0])});document.body.addEventListener('touchmove',function(a){if(e){var c=a.touches[0],l=c.screenY-e.screenY;if(null==t){var o=c.screenX-e.screenX;if(!o&&!l)return;Math.abs(o)>=Math.abs(l)&&a.cancelable&&a.preventDefault();if(l<=Math.abs(o)||!a.cancelable){e=null;return}n.style.transition='none'}a.cancelable&&a.preventDefault();t=Math.max(0,Math.min(98,l));n.style.transform='translateY('+t+'px)';n.style.opacity=Math.max(.1,1-t/98)}},{passive:false});document.body.addEventListener('touchend',a);document.body.addEventListener('touchcancel',a)}initSearchBarTrigger();initGesture();\n");
        // suggestions
        sb.append("var OpenSuggestion=function(){var f,d,e,l,h;function k(){'none'!==d.style.display&&(d.style.display='none',f.classList.remove(h))}function m(b){function a(c){c=c.target.value;try{window.jump.postMessage(__JUMP_SECRET__,JSON.stringify({action:106,text:c}))}catch(g){}}b.addEventListener('input',a);b.addEventListener('focus',a);document.addEventListener('click',function(c){b.contains(c.target)||k()},!1)}function n(b){e.innerHTML='';if(b&&0!==b.length){d.style.display='block';f.classList.add(h);for(var a=0;a<b.length;a++){var c=document.createElement('tr'),g=document.createElement('td');g.appendChild(document.createTextNode(b[a].toString()));(function(v){c.onclick=function(){l(v)}})(b[a].toString());c.className='sug-item';c.appendChild(g);e.appendChild(c)}}else k()}return{bind:function(b,a,c){if(b=document.getElementById(b)){l=c;h=a.formActiveClassName||'sug-form-active';for(a=b;a&&'FORM'!==a.tagName;)a=a.parentElement;a&&(f=a,d||(d=document.createElement('div'),d.className='opSug_wpr',d.style.display='none',d.id='sug_box',a=document.createElement('table'),e=document.createElement('tbody'),e.id='sug_tbody',a.appendChild(e),d.appendChild(a),f.parentNode.insertBefore(d,f.nextSibling)),m(b))}},pushSuggestions:n}}();\n");
        sb.append("function show(str){var s=document.getElementById('search_input');s.value=str;s.blur();search()}var params={formActiveClassName:'search_bar_active'};OpenSuggestion.bind('search_input',params,show);\n");
        sb.append("</script></body></html>");
        return sb.toString();
    }

    private static String tile(Data.Bookmark b, boolean noIcon, int color) {
        String title = b.title == null ? "" : b.title;
        String host = Urls.siteKey(b.url);
        String letter = title.isEmpty() ? (host.isEmpty() ? "?" : host.substring(0, 1).toUpperCase(Locale.ROOT))
                : title.substring(0, 1).toUpperCase(Locale.ROOT);
        String icon = "https://" + host + "/favicon.ico";
        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"box\"><p class=\"title\" aria-hidden=\"true\" style=\"background:#").append(String.format("%06x", color & 0xFFFFFF)).append(";\">")
                .append(escape(letter)).append("</p><div class=\"overlay\"");
        if (!noIcon) {
            sb.append(" style=\"background-image:url('").append(escape(icon)).append("');\"");
        }
        sb.append("></div><p class=\"url\" aria-hidden=\"true\">").append(escape(Urls.displayUrl(b.url))).append("</p><a href=\"")
                .append(escape(b.url)).append("\" title=\"").append(escape(b.url)).append("\"></a></div>");
        return sb.toString();
    }

    /** Fallback tile colour: deterministic muted pastel derived from the site URL. */
    public static int tileColor(String url) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest((url == null ? "" : url).getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : d) hex.append(String.format("%02x", b));
            String h = hex.toString();
            int r = Integer.parseInt(h.substring(0, 3), 16) % 128 + 90;
            int g = Integer.parseInt(h.substring(h.length() / 2 - 3, h.length() / 2), 16) % 128 + 90;
            int b = Integer.parseInt(h.substring(h.length() - 3), 16) % 128 + 90;
            return 0xFF000000 | (r << 16) | (g << 8) | b;
        } catch (Throwable t) {
            return 0xFF6F8DE1;
        }
    }

    private static String escape(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    public static String jsString(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}

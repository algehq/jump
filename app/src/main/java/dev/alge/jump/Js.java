package dev.alge.jump;

/** JavaScript snippets injected into pages (reader mode, resource sniffer, text extraction). */
public final class Js {
    private Js() {
    }

    public static final String HELPERS =
            "(function(){window.__jumpApply=window.__jumpApply||function(){};" +
                    "try{window.__jumpPost=function(o){try{window.jump.postMessage(window.__JUMP_SECRET__||'', JSON.stringify(o));}catch(e){}};}catch(e){}" +
                    "var __jumpTouchTarget=null;" +
                    "try{document.addEventListener('touchstart',function(e){try{__jumpTouchTarget=e.target;}catch(_){}} ,true);}catch(e){}" +
                    "try{document.addEventListener('mousedown',function(e){try{__jumpTouchTarget=e.target;}catch(_){}} ,true);}catch(e){}" +
                    "window.__jumpHit=function(){try{var el=__jumpTouchTarget;if(!el)return null;var a=null,img=null,p=el;" +
                    "while(p&&p.nodeType===1){if(!a&&p.tagName==='A'&&p.href)a=p;if(!img&&p.tagName==='IMG')img=p;p=p.parentElement;}" +
                    "if(!img&&a&&a.querySelector)img=a.querySelector('img');" +
                    "if(!a&&img&&img.closest)a=img.closest('a[href]');" +
                    "return {link:a?(a.href||''):'',image:img?(img.currentSrc||img.src||''):''};}catch(e){return null;}};" +
                    "document.addEventListener('contextmenu',function(e){e.preventDefault();},false);" +
                    "})();";

    public static String reader(int textSize, int theme, String customCss) {
        String palette;
        if (theme == 1) {
            palette = "var dark=false,bg='#ffffff',fg='#1b1b1b',hint='#666666',accent='#c43e18',code='rgba(0,0,0,.06)';";
        } else if (theme == 2) {
            palette = "var dark=false,bg='#f4ecd8',fg='#3b2f2f',hint='#7a6a5a',accent='#8a4b2a',code='rgba(90,60,30,.10)';";
        } else if (theme == 3) {
            palette = "var dark=true,bg='#121212',fg='#dedede',hint='#9e9e9e',accent='#e06b47',code='rgba(255,255,255,.08)';";
        } else {
            palette = "var dark=window.matchMedia&&window.matchMedia('(prefers-color-scheme: dark)').matches;"
                    + "var bg=dark?'#121212':'#ffffff',fg=dark?'#dedede':'#1b1b1b',hint=dark?'#9e9e9e':'#666666',accent=dark?'#e06b47':'#c43e18',code=dark?'rgba(255,255,255,.08)':'rgba(0,0,0,.06)';";
        }
        String js = "(function(){try{"
                + "var els=document.querySelectorAll('article, main, [role=main], .post-content, .article-content, .entry-content, #content, .content');"
                + "var best=null, bestScore=0; var cand=els.length?els:[document.body];"
                + "for(var i=0;i<cand.length;i++){var t=cand[i].innerText||'';var sc=t.length + cand[i].querySelectorAll('p').length*50; if(sc>bestScore){bestScore=sc;best=cand[i];}}"
                + "if(!best)best=document.body;"
                + "var title=document.title||''; var h1=document.querySelector('h1'); if(h1&&h1.innerText.trim().length>2) title=h1.innerText.trim();"
                + "var clone=best.cloneNode(true);"
                + "var junk=clone.querySelectorAll('script,style,noscript,iframe,form,nav,footer,header,aside,button,input,select,textarea,svg,canvas,.ad,.ads,.advertisement,.share,.comments,[aria-hidden=true]');"
                + "for(var j=0;j<junk.length;j++)junk[j].remove();"
                + "var html=clone.innerHTML; var text=(clone.innerText||'').replace(/\\s+/g,' ');"
                + "if(text.length<120){window.__jumpPost({action:350, ok:false, msg:'It cannot work on this site.'});return;}"
                + palette
                + "var css=':root{color-scheme:'+(dark?'dark':'light')+'} body{margin:0;background:'+bg+';color:'+fg+';font-family:Georgia,serif;line-height:1.75;} article{max-width:680px;margin:0 auto;padding:26px 20px 90px;} h1{font-size:26px;line-height:1.3;margin:0 0 14px;font-family:system-ui,sans-serif;} .meta{color:'+hint+';font-size:13px;margin-bottom:22px;font-family:system-ui,sans-serif;} img,video{max-width:100%;height:auto;border-radius:8px;display:block;margin:16px auto;} p{margin:0 0 1.1em;font-size:__JUMP_SIZE__px;} h2,h3{font-family:system-ui,sans-serif;line-height:1.35;} a{color:'+accent+';} blockquote{border-left:3px solid '+accent+';margin:1em 0;padding:0 1em;color:'+hint+';} pre{overflow:auto;background:'+code+';padding:12px;border-radius:8px;} figcaption{font-size:12px;color:'+hint+';text-align:center;font-family:system-ui,sans-serif} '+__JUMP_CUSTOM__;"
                + "var esc=function(s){return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');};"
                + "document.open(); document.write('<!DOCTYPE html><html><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>'+esc(title)+'</title><style>'+css+'</style></head><body><article><h1>'+esc(title)+'</h1><div class=\"meta\">'+esc(location.host)+' &middot; Reader mode</div>'+html+'</article></body></html>'); document.close();"
                + "}catch(e){window.__jumpPost({action:350, ok:false, msg:'It cannot work on this site.'});}})();";
        return js.replace("__JUMP_SIZE__", String.valueOf(textSize)).replace("__JUMP_CUSTOM__", jsStr(customCss == null ? "" : customCss));
    }

    /** Overrides a site's viewport zoom restrictions (or restores the original meta). */
    public static String forceZoom(boolean on) {
        return "(function(on){try{var m=document.querySelector('meta[name=viewport]');if(!m)return;"
                + "if(!m.hasAttribute('data-jump-orig'))m.setAttribute('data-jump-orig',m.getAttribute('content')||'');"
                + "if(on){var c=m.getAttribute('content')||'';"
                + "c=c.replace(/user-scalable\\s*=\\s*(no|0)/ig,'user-scalable=yes').replace(/maximum-scale\\s*=\\s*[^,\\s]+/ig,'maximum-scale=10');"
                + "if(!/user-scalable/i.test(c))c+=(c?',':'')+'user-scalable=yes';"
                + "if(!/maximum-scale/i.test(c))c+=(c?',':'')+'maximum-scale=10';"
                + "m.setAttribute('content',c);}else{m.setAttribute('content',m.getAttribute('data-jump-orig')||'');}"
                + "}catch(e){}})(" + (on ? "true" : "false") + ");";
    }

    public static final String SNIFF =
            "(function(){try{var out=[];var add=function(u,t){if(!u)return;u=String(u);if(u.indexOf('data:')===0||u.indexOf('blob:')===0)return;if(out.length<200)out.push({u:u,t:t});};" +
                    "var v=document.querySelectorAll('video,audio,source');for(var i=0;i<v.length;i++){add(v[i].currentSrc||v[i].src, v[i].tagName.toLowerCase());var ss=v[i].querySelectorAll('source');for(var j=0;j<ss.length;j++)add(ss[j].src, v[i].tagName.toLowerCase());}" +
                    "var im=document.querySelectorAll('img');for(var k=0;k<im.length;k++)add(im[k].currentSrc||im[k].src,'img');" +
                    "var as=document.querySelectorAll('a[href]');for(var a=0;a<as.length;a++){var h=as[a].href;if(/\\.(mp4|m3u8|mp3|webm|mkv|flv|m4a|ogg|wav|pdf|zip|apk)(\\?|$)/i.test(h))add(h,'link');}" +
                    "window.__jumpPost({action:301, items:out});}catch(e){}})();";

    /** Auto-sniffer variant that merges resources without opening the resources page. */
    public static final String AUTO_SNIFF = SNIFF.replace("action:301", "action:303");

    public static final String EXTRACT_TEXT =
            "(function(){try{var t=document.body?document.body.innerText:'';return t.replace(/\\s+/g,' ').trim();}catch(e){return '';}})();";

    public static final String EXTRACT_SOURCE =
            "(function(){try{return document.documentElement.outerHTML;}catch(e){return '';}})();";

    public static final String PAGE_TITLE =
            "(function(){try{return document.title||'';}catch(e){return '';}})();";

    /** Finds text occurrences for the "mark as ad" + "hide element" long-press helper. */
    public static final String HIDE_ELEMENT =
            "(function(x,y){try{var e=document.elementFromPoint(x,y);if(!e)return '';e.style.setProperty('display','none','important');return e.tagName;}catch(err){return '';}})();";

    public static final String PREVIEW_LINK =
            "(function(){return '';})();";

    public static String jsStr(String s) {
        return "'" + s.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n").replace("\r", "") + "'";
    }
}

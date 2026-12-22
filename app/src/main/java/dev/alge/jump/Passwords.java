package dev.alge.jump;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.List;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypted password vault (Android Keystore AES-GCM) and page-side login helpers. */
public final class Passwords {
    private static final String KEY_ALIAS = "jump_password_key";
    private static final String TRANSFORM = "AES/GCM/NoPadding";

    private Passwords() {
    }

    public static String encrypt(Context c, String plain) {
        if (plain == null) return null;
        try {
            SecretKey key = getKey();
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
            byte[] out = new byte[iv.length + ct.length];
            System.arraycopy(iv, 0, out, 0, iv.length);
            System.arraycopy(ct, 0, out, iv.length, ct.length);
            return Base64.encodeToString(out, Base64.NO_WRAP);
        } catch (Throwable t) {
            return null;
        }
    }

    public static String decrypt(Context c, String blob) {
        if (blob == null || blob.isEmpty()) return null;
        try {
            byte[] data = Base64.decode(blob, Base64.NO_WRAP);
            if (data.length < 13) return null;
            SecretKey key = getKey();
            Cipher cipher = Cipher.getInstance(TRANSFORM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, data, 0, 12));
            return new String(cipher.doFinal(data, 12, data.length - 12), StandardCharsets.UTF_8);
        } catch (Throwable t) {
            return null;
        }
    }

    private static SecretKey getKey() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(KEY_ALIAS)) return (SecretKey) ks.getKey(KEY_ALIAS, null);
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return kg.generateKey();
    }

    static boolean neverSave(Context c, String site) {
        if (site == null || site.isEmpty()) return false;
        for (String s : Prefs.get(c).neverSavePasswords()) {
            if (s.equalsIgnoreCase(site)) return true;
        }
        return false;
    }

    static void handleSubmit(MainActivity a, BrowserTab tab, JSONObject o) {
        if (tab == null || a.inIncognito || tab.incognito || !tab.isHttpPage()) return;
        Prefs p = Prefs.get(a);
        if (!p.savedPasswords()) return;
        String url = o.optString("url", tab.currentUrl());
        String site = Urls.siteKey(url);
        if (site.isEmpty() || neverSave(a, site)) return;
        String user = o.optString("user", "").trim();
        String pass = o.optString("pass", "");
        if (pass.isEmpty()) return;
        Data d = Data.get(a);
        Data.PasswordItem sameUser = null;
        for (Data.PasswordItem item : d.passwordsForSite(site)) {
            if (item.username.equals(user)) {
                sameUser = item;
                break;
            }
        }
        if (sameUser != null && pass.equals(sameUser.password)) return;
        String key = site + "|" + user + "|" + pass;
        if (key.equals(a.passwordPromptKey)) return;
        a.passwordPromptKey = key;
        boolean update = sameUser != null;
        String msg = (update ? "Update password on " : "Save password on ") + site + "?"
                + (user.isEmpty() ? "" : "\nUsername: " + user);
        Dialogs.build(a).title(update ? "Update password" : "Save password").message(msg)
                .positive(update ? "Update" : "Save", () -> {
                    long id = Data.get(a).savePassword(site, url, user, pass);
                    Ui.toast(a, id < 0 ? "Unable to save password" : (update ? "Password updated" : "Password saved"));
                })
                .negative("Not now", null).show();
    }

    static void handleFill(MainActivity a, BrowserTab tab) {
        if (tab == null) return;
        String site = Urls.siteKey(tab.currentUrl());
        final List<Data.PasswordItem> list = Data.get(a).passwordsForSite(site);
        if (list.isEmpty()) {
            Ui.toast(a, "No saved password for this site");
            return;
        }
        if (list.size() == 1) {
            fill(a, tab, list.get(0));
            return;
        }
        String[] names = new String[list.size()];
        for (int i = 0; i < list.size(); i++) {
            String u = list.get(i).username;
            names[i] = u == null || u.isEmpty() ? "(no username)" : u;
        }
        Dialogs.build(a).title("Fill password").items(names, 0, idx -> fill(a, tab, list.get(idx))).show();
    }

    private static void fill(MainActivity a, BrowserTab tab, Data.PasswordItem item) {
        if (item == null || item.password == null || item.password.isEmpty()) {
            Ui.toast(a, "Unable to decrypt password");
            return;
        }
        tab.evaluate(fillJs(item.username, item.password), null);
        Ui.toast(a, "Password filled");
    }

    public static final String CAPTURE_JS =
            "(function(){try{if(window.__jumpPwCapture)return;window.__jumpPwCapture=true;var last=0;" +
                    "function visible(e){try{var r=e.getBoundingClientRect();var s=window.getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';}catch(x){return false;}}" +
                    "function passIn(root){if(!root||!root.querySelectorAll)return null;var ps=root.querySelectorAll('input[type=password]');for(var i=0;i<ps.length;i++){if(visible(ps[i])&&ps[i].value)return ps[i];}return null;}" +
                    "function userFor(pass,root){if(!pass)return '';var scope=pass.form||pass.closest('form');if(!scope){var p=pass.parentElement;for(var d=0;p&&d<4;d++,p=p.parentElement){if(p.querySelectorAll('input').length>1){scope=p;break;}}}if(!scope)scope=root||pass.parentElement;if(!scope)return '';var ins=scope.querySelectorAll('input');for(var i=0;i<ins.length;i++){var e=ins[i];var t=(e.type||'text').toLowerCase();if((t==='text'||t==='email'||t==='tel'||t==='number'||t==='')&&e!==pass&&visible(e)){return e.value||'';}}return '';}" +
                    "function collect(el){var root=el&&el.closest?el.closest('form'):null;if(!root&&el&&el.tagName==='FORM')root=el;var pass=null;if(el&&el.tagName==='INPUT'&&(el.type||'').toLowerCase()==='password')pass=el;if(!pass&&root)pass=passIn(root);if(!pass&&el&&el.closest){pass=passIn(el.closest('div,section,main,body')||document);}if(!pass||!pass.value)return null;return {pass:pass,user:userFor(pass,root)};}" +
                    "function report(el){var c=collect(el);if(!c)return;var now=Date.now();if(now-last<800)return;last=now;window.__jumpPost({action:800,url:location.href,user:c.user,pass:c.pass.value});}" +
                    "document.addEventListener('submit',function(e){report(e.target);},true);" +
                    "document.addEventListener('click',function(e){var t=e.target;if(!t||!t.closest)return;var btn=t.closest('button,input[type=submit],input[type=button],a,[role=button]');if(!btn)return;var txt=((btn.innerText||btn.value||'')+'').toLowerCase().replace(/\\s/g,'');var type=(btn.getAttribute('type')||'').toLowerCase();var login=/login|log-in|signin|sign-in|signup|sign-up|submit|continue|next|登录|登陆|注册|登入/.test(txt)||type==='submit';if(!login)return;var f=btn.closest('form');report(f||btn);},true);" +
                    "document.addEventListener('keydown',function(e){if(e.key==='Enter'&&e.target&&(e.target.type||'').toLowerCase()==='password'){report(e.target.form||e.target);}},true);" +
                    "}catch(e){}})();";

    public static final String FILL_CHIP_JS =
            "(function(){try{if(window.__jumpFillChipInit)return;window.__jumpFillChipInit=true;" +
                    "function visible(e){try{var r=e.getBoundingClientRect();var s=window.getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';}catch(x){return false;}}" +
                    "function hasPassword(){var ps=document.querySelectorAll('input[type=password]');for(var i=0;i<ps.length;i++)if(visible(ps[i]))return true;return false;}" +
                    "function show(){if(document.getElementById('__jump_fill_chip'))return;if(!hasPassword())return;var b=document.createElement('button');b.id='__jump_fill_chip';b.type='button';b.textContent='Fill password';b.setAttribute('aria-label','Fill password');b.style.cssText='position:fixed;left:16px;bottom:18px;z-index:2147483647;border:0;border-radius:999px;padding:10px 16px;font:600 13px system-ui,-apple-system,sans-serif;background:#c43e18;color:#fff;box-shadow:0 2px 8px rgba(0,0,0,.35);cursor:pointer;';" +
                    "b.addEventListener('click',function(ev){ev.preventDefault();ev.stopPropagation();b.remove();window.__jumpPost({action:801,url:location.href});},true);" +
                    "(document.body||document.documentElement).appendChild(b);}" +
                    "var t=0;function tick(){show();t++;if(t<120&&!document.getElementById('__jump_fill_chip'))setTimeout(tick,500);}tick();" +
                    "}catch(e){}})();";

    public static String fillJs(String username, String password) {
        return "(function(u,p){try{" +
                "function visible(e){try{var r=e.getBoundingClientRect();var s=window.getComputedStyle(e);return r.width>0&&r.height>0&&s.visibility!=='hidden'&&s.display!=='none';}catch(x){return false;}}" +
                "var ps=document.querySelectorAll('input[type=password]');var pass=null;for(var i=0;i<ps.length;i++){if(visible(ps[i])){pass=ps[i];break;}}if(!pass)return;" +
                "var form=pass.form||pass.closest('form');var scope=form||pass.parentElement;if(!form){for(var d=0;scope&&d<5;d++,scope=scope.parentElement){var inputs=scope.querySelectorAll('input');for(var j=0;j<inputs.length;j++){var tt=(inputs[j].type||'text').toLowerCase();if((tt==='text'||tt==='email'||tt==='tel'||tt==='number')&&visible(inputs[j])){form=scope;break;}}if(form)break;}}" +
                "function setv(el,v){if(!el)return;try{var proto=Object.getPrototypeOf(el);var desc=Object.getOwnPropertyDescriptor(proto,'value');if(desc&&desc.set)desc.set.call(el,v);else el.value=v;}catch(e){el.value=v;}try{el.dispatchEvent(new Event('input',{bubbles:true}));el.dispatchEvent(new Event('change',{bubbles:true}));}catch(e){}}" +
                "var user=null;if(scope){var ins=scope.querySelectorAll('input');for(var i=0;i<ins.length;i++){var e=ins[i];var t=(e.type||'text').toLowerCase();if((t==='text'||t==='email'||t==='tel'||t==='number'||t==='')&&e!==pass&&visible(e)){user=e;break;}}}" +
                "if(u)setv(user,u);setv(pass,p);try{pass.focus();}catch(e){}" +
                "var chip=document.getElementById('__jump_fill_chip');if(chip)chip.remove();" +
                "}catch(e){}})(" + HomePage.jsString(username == null ? "" : username) + "," + HomePage.jsString(password == null ? "" : password) + ");";
    }
}

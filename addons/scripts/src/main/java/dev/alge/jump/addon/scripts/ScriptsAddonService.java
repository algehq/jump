package dev.alge.jump.addon.scripts;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;

import dev.alge.jump.addon.IJumpAddonService;

/** Bound service exposing the native Userscripts UI and page script injection. */
public class ScriptsAddonService extends Service {
    public static final String HOST_PACKAGE = "dev.alge.jump";

    private static final String MANIFEST = "{\"schema\":1,\"id\":\"dev.alge.jump.addon.scripts\","
            + "\"name\":\"Userscripts\",\"type\":\"service\",\"version\":\"1.0.0\",\"versionCode\":1,"
            + "\"apiVersion\":2,\"minJumpVersion\":\"0.12.0\",\"permissions\":[\"page.scripts\"],"
            + "\"settings_entry\":\"Scripts\",\"settings_sub\":\"Manage user scripts\","
            + "\"ui_activity\":\".ScriptsActivity\","
            + "\"description\":\"Manage and run Tampermonkey-style user scripts on matching pages.\"}";

    private static String sUiToken;
    private static long sUiTokenTime;

    private volatile boolean running;

    static String createUiToken() {
        String token = java.util.UUID.randomUUID().toString().replace("-", "");
        sUiToken = token;
        sUiTokenTime = System.currentTimeMillis();
        return token;
    }

    static boolean consumeUiToken(String token) {
        if (token == null || sUiToken == null || !sUiToken.equals(token)) return false;
        if (System.currentTimeMillis() - sUiTokenTime > 60000L) return false;
        sUiToken = null;
        return true;
    }

    private final IJumpAddonService.Stub stub = new IJumpAddonService.Stub() {
        @Override
        public String getManifest() {
            return callerIsJump() ? MANIFEST : "";
        }

        @Override
        public void start() {
            if (callerIsJump()) running = true;
        }

        @Override
        public void stop() {
            if (callerIsJump()) running = false;
        }

        @Override
        public String getState() {
            return callerIsJump() ? "{\"running\":" + (running ? "true" : "false") + "}" : "{}";
        }

        @Override
        public String createUiToken() {
            return callerIsJump() ? ScriptsAddonService.createUiToken() : null;
        }

        @Override
        public String getPageScripts(String url) {
            if (!callerIsJump()) return "";
            if (url == null || (!url.startsWith("http://") && !url.startsWith("https://"))) return "";
            return ScriptInjector.buildPageScripts(new ScriptStore(ScriptsAddonService.this).load(), url);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        if (intent == null || !"dev.alge.jump.action.ADDON_SERVICE".equals(intent.getAction())) return null;
        return stub;
    }

    private boolean callerIsJump() {
        try {
            int uid = Binder.getCallingUid();
            String[] pkgs = getPackageManager().getPackagesForUid(uid);
            if (pkgs != null) {
                for (String pkg : pkgs) if (HOST_PACKAGE.equals(pkg)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}

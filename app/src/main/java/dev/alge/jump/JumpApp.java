package dev.alge.jump;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.webkit.WebView;

import java.io.File;
import java.util.UUID;

/** Application entry point: runtime secrets, directories, WebView data policies. */
public class JumpApp extends Application {
    public static final String VERSION = "0.3.1";
    private static String sSecret;

    public static synchronized String bridgeSecret(Context c) {
        if (sSecret == null) {
            SharedPreferences sp = c.getApplicationContext().getSharedPreferences("jump_rt", Context.MODE_PRIVATE);
            String s = sp.getString("bridge", null);
            if (s == null) {
                s = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
                sp.edit().putString("bridge", s).apply();
            }
            sSecret = s;
        }
        return sSecret;
    }

    public static synchronized void resetRuntime(Context c) {
        sSecret = null;
        c.getApplicationContext().getSharedPreferences("jump_rt", Context.MODE_PRIVATE).edit().clear().apply();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        File saved = new File(getFilesDir(), "saved");
        if (!saved.exists()) saved.mkdirs();
        Cookies.applyPolicy(this);
        WebView.setWebContentsDebuggingEnabled(Prefs.get(this).webDebug());
        // start the filter list a little before the first request needs it
        AdBlock.get(this);
    }
}

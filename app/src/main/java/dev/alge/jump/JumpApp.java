package dev.alge.jump;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import java.io.File;
import java.util.UUID;

/** Application entry point: runtime secrets, directories, WebView data policies. */
public class JumpApp extends Application {
    public static final String VERSION = "0.18.2";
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
        // Start the filter list a little before the first request needs it. WebView
        // provider initialization is deferred to BrowserTab.createWebView behind the
        // launch splash instead of blocking the first frame here.
        AdBlock.get(this);
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity a) {
                JumpToast.resumed(a);
            }

            @Override
            public void onActivityPaused(Activity a) {
                JumpToast.paused(a);
            }

            @Override
            public void onActivityCreated(Activity a, Bundle b) {
            }

            @Override
            public void onActivityStarted(Activity a) {
            }

            @Override
            public void onActivityStopped(Activity a) {
            }

            @Override
            public void onActivitySaveInstanceState(Activity a, Bundle b) {
            }

            @Override
            public void onActivityDestroyed(Activity a) {
            }
        });
    }
}

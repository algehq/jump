package dev.alge.jump;

import android.app.Service;
import android.content.Intent;
import android.os.Binder;
import android.os.IBinder;
import android.os.RemoteException;

import org.json.JSONObject;

import dev.alge.jump.addon.IJumpBrowserControl;

/** Exported AIDL service that lets authorized service add-ons control the browser. */
public class BrowserControlService extends Service {
    private final IJumpBrowserControl.Stub binder = new IJumpBrowserControl.Stub() {
        @Override
        public String execute(String command) throws RemoteException {
            String perm = AddonManager.PERM_BROWSER_CONTROL;
            try {
                String name = new JSONObject(command == null ? "" : command).optString("cmd", "");
                if (BrowserControl.isAutomationCommand(name)) perm = AddonManager.PERM_BROWSER_AUTOMATION;
            } catch (Throwable ignored) {
            }
            if (!callerAuthorized(perm)) {
                return "{\"ok\":false,\"error\":\"Not authorized\"}";
            }
            return BrowserControl.execute(command);
        }
    };

    @Override
    public IBinder onBind(Intent intent) {
        if (intent == null || !AddonManager.ACTION_BROWSER_CONTROL.equals(intent.getAction())) return null;
        // Caller authorization happens in execute(): onBind may run under the system's binder
        // identity, while AIDL calls carry the actual add-on uid.
        return binder;
    }

    private boolean callerAuthorized(String permission) {
        try {
            int uid = Binder.getCallingUid();
            String[] pkgs = getPackageManager().getPackagesForUid(uid);
            if (pkgs == null) return false;
            AddonManager mgr = AddonManager.get(this);
            for (String pkg : pkgs) {
                if (mgr.isServiceAddonAuthorized(pkg, permission)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}

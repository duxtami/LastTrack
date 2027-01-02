package org.osmlocal.plans;

import android.content.pm.PackageManager;
import android.os.Build;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

import org.json.JSONObject;

/** Qui a installé l'application : posée par un magasin (F-Droid…), elle ne propose pas de mise à jour. */
@CapacitorPlugin(name = "AppSource")
public class AppSourcePlugin extends Plugin {

    @PluginMethod
    @SuppressWarnings("deprecation")
    public void getInstaller(PluginCall call) {
        PackageManager packages = getContext().getPackageManager();
        String self = getContext().getPackageName();
        try {
            String installer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
                ? packages.getInstallSourceInfo(self).getInstallingPackageName()
                : packages.getInstallerPackageName(self);
            JSObject result = new JSObject();
            result.put("installer", installer == null ? JSONObject.NULL : installer);
            call.resolve(result);
        } catch (PackageManager.NameNotFoundException | IllegalArgumentException unknown) {
            call.reject("Origine inconnue");
        }
    }
}

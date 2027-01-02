package org.osmlocal.plans;

import androidx.activity.OnBackPressedCallback;
import androidx.lifecycle.Lifecycle;
import com.capacitorjs.plugins.app.AppPlugin;
import com.getcapacitor.JSObject;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

@CapacitorPlugin(name = "App")
public class EmbeddedAppPlugin extends AppPlugin {
    private OnBackPressedCallback backCallback;

    @Override
    public void load() {
        bridge.getApp().setStatusChangeListener(active -> {
            JSObject data = new JSObject();
            data.put("isActive", active);
            notifyListeners("appStateChange", data, false);
        });
        bridge.getApp().setAppRestoredListener(result ->
            notifyListeners("appRestoredResult", result.getWrappedResult(), true));
        backCallback = new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (bridge.getWebView().getParent() == null) {
                    returnToHost();
                } else {
                    bridge.getWebView().evaluateJavascript(
                        "typeof window.LastTrackGoBack==='function'?window.LastTrackGoBack():null",
                        result -> {
                            if (!isHostVisible() || "true".equals(result)) return;
                            if ("false".equals(result)) returnToHost();
                            else dispatchLegacyBack();
                        });
                }
            }
        };
        getActivity().getOnBackPressedDispatcher().addCallback(bridge.getFragment(), backCallback);
    }

    @Override
    @PluginMethod
    public void exitApp(PluginCall call) {
        call.resolve();
        getActivity().runOnUiThread(this::returnToHost);
    }

    private void returnToHost() {
        if (!isHostVisible()) return;
        if (backCallback != null) backCallback.setEnabled(false);
        getActivity().getOnBackPressedDispatcher().onBackPressed();
        if (backCallback != null && bridge.getFragment().isAdded()) backCallback.setEnabled(true);
    }

    private boolean isHostVisible() {
        return bridge.getFragment().isAdded() &&
            bridge.getFragment().getLifecycle().getCurrentState().isAtLeast(Lifecycle.State.RESUMED);
    }

    private void dispatchLegacyBack() {
        if (hasListeners("backButton")) {
            JSObject data = new JSObject();
            data.put("canGoBack", bridge.getWebView().canGoBack());
            notifyListeners("backButton", data, true);
            bridge.triggerJSEvent("backbutton", "document");
        } else if (bridge.getWebView().canGoBack()) {
            bridge.getWebView().goBack();
        } else {
            returnToHost();
        }
    }

    @Override
    protected void handleOnDestroy() {
        if (backCallback != null) {
            backCallback.remove();
            backCallback = null;
        }
        super.handleOnDestroy();
    }
}

package org.osmlocal.plans;

import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.widget.FrameLayout;
import com.capacitorjs.plugins.filesystem.FilesystemPlugin;
import com.getcapacitor.Bridge;
import com.getcapacitor.BridgeFragment;
import com.getcapacitor.BridgeWebViewClient;
import com.getcapacitor.WebViewListener;
import java.util.function.Consumer;
import org.json.JSONObject;

public class ExplorerFragment extends BridgeFragment {
    private String appearance = "{}";
    private String failure;
    private boolean pageLoaded;
    private boolean rendererGone;
    private Consumer<String> stateListener;

    public ExplorerFragment() {
        addPlugin(EmbeddedAppPlugin.class);
        addPlugin(FilesystemPlugin.class);
        addPlugin(AmbientLightPlugin.class);
        addPlugin(NowPlayingPlugin.class);
        addPlugin(DeviceStoragePlugin.class);
        addPlugin(WebSearchPlugin.class);
        addPlugin(SpeechPlugin.class);
        addPlugin(GetOffAlertPlugin.class);
        addPlugin(IncomingFilePlugin.class);
        addPlugin(AppSourcePlugin.class);
        addWebViewListener(new WebViewListener() {
            @Override
            public void onPageStarted(WebView webView) {
                pageLoaded = false;
            }

            @Override
            public void onPageLoaded(WebView webView) {
                pageLoaded = true;
                notifyState(null);
                applyAppearance();
            }

            @Override
            public boolean onRenderProcessGone(WebView webView, RenderProcessGoneDetail detail) {
                rendererGone = true;
                pageLoaded = false;
                ViewGroup parent = (ViewGroup) webView.getParent();
                if (parent != null) parent.removeView(webView);
                webView.destroy();
                notifyState("The map renderer stopped. Reload Explore or update Android System WebView.");
                return true;
            }
        });
    }

    public void setStateListener(Consumer<String> listener) {
        stateListener = listener;
        listener.accept(failure);
    }

    public void deliverIntent(Intent intent) {
        if (bridge != null && !rendererGone) bridge.onNewIntent(intent);
    }

    public void setAppearance(JSONObject appearance) {
        String updated = appearance.toString();
        if (!updated.equals(this.appearance)) {
            this.appearance = updated;
            applyAppearance();
        }
    }

    @Override
    public View onCreateView(LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        try {
            return super.onCreateView(inflater, container, savedInstanceState);
        } catch (RuntimeException unavailable) {
            notifyState("Explore needs an enabled Android System WebView. Update or enable it, then try again.");
            return new FrameLayout(requireContext());
        }
    }

    @Override
    public void onViewCreated(View view, Bundle savedInstanceState) {
        if (view.findViewById(com.getcapacitor.android.R.id.webview) != null) {
            super.onViewCreated(view, savedInstanceState);
        }
    }

    @Override
    protected void load(Bundle savedInstanceState) {
        try {
            super.load(savedInstanceState);
            android.webkit.WebSettings settings = bridge.getWebView().getSettings();
            settings.setUserAgentString(settings.getUserAgentString() +
                " LastTrack/0.5.0 (+https://github.com/duxtami/LastTrack)");
            bridge.setWebViewClient(new BridgeWebViewClient(bridge) {
                @Override
                public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                    super.onReceivedError(view, request, error);
                    if (request.isForMainFrame()) notifyState("Explore could not load its bundled map. Try reloading it.");
                }

                @Override
                public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                    super.onReceivedHttpError(view, request, response);
                    if (request.isForMainFrame()) notifyState("Explore could not open its bundled map. Try reloading it.");
                }
            });
        } catch (RuntimeException unavailable) {
            notifyState("Explore could not start. Update Android System WebView and try again.");
        }
    }

    private void notifyState(String message) {
        failure = message;
        if (stateListener != null) stateListener.accept(message);
    }

    private void applyAppearance() {
        if (bridge == null || rendererGone) return;
        WebView webView = bridge.getWebView();
        try {
            String surface = new JSONObject(appearance).optString("surface", "#101418");
            webView.setBackgroundColor(Color.parseColor(surface));
        } catch (Exception ignored) {
            webView.setBackgroundColor(Color.TRANSPARENT);
        }
        if (!pageLoaded) return;
        Uri current = Uri.parse(webView.getUrl() == null ? "" : webView.getUrl());
        if (!"https".equals(current.getScheme()) || !"localhost".equals(current.getHost())) return;
        webView.evaluateJavascript(
            "window.LastTrackAppearance=" + appearance +
            ";window.dispatchEvent(new Event('lasttrack:appearance'));", null);
    }

    @Override
    public void onStart() {
        super.onStart();
        if (bridge != null) bridge.onStart();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (bridge != null && !rendererGone) {
            bridge.getApp().fireStatusChange(true);
            bridge.onResume();
        }
    }

    @Override
    public void onPause() {
        if (bridge != null && !rendererGone) bridge.onPause();
        super.onPause();
    }

    @Override
    public void onStop() {
        if (bridge != null && !rendererGone) {
            bridge.getApp().fireStatusChange(false);
            bridge.onStop();
        }
        super.onStop();
    }

    @Override
    public void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (bridge != null && !rendererGone) bridge.saveInstanceState(outState);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (bridge != null && !rendererGone) bridge.onConfigurationChanged(newConfig);
    }

    @Override
    public void onDestroyView() {
        stateListener = null;
        pageLoaded = false;
        Bridge previous = bridge;
        bridge = null;
        if (previous != null) {
            previous.onDestroy();
            if (!rendererGone) previous.onDetachedFromWindow();
        }
        super.onDestroyView();
    }
}

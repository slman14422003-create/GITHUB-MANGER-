package com.ghmanager.app;

import android.annotation.SuppressLint;
import android.net.Uri;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.activity.OnBackPressedCallback;

/** The repository wiki in an in-app WebView: https only, JavaScript disabled. The wiki has no REST API. */
public class WikiActivity extends BaseRepoActivity {
    private WebView web;
    private String base;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_detail);
        bindHeader(getString(R.string.x_wiki), repo);
        base = "https://github.com/" + owner + "/" + repo + "/wiki";
        android.view.View sv = findViewById(R.id.detailScroll);
        ViewGroup parent = (ViewGroup) sv.getParent();
        int idx = parent.indexOfChild(sv);
        parent.removeView(sv);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(false);
        s.setGeolocationEnabled(false);
        s.setSavePassword(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                if (!"https".equalsIgnoreCase(u.getScheme())) return true;
                String host = u.getHost() == null ? "" : u.getHost();
                String path = u.getPath() == null ? "" : u.getPath();
                String prefix = "/" + owner + "/" + repo + "/wiki";
                if ("github.com".equalsIgnoreCase(host) && (path.equals(prefix) || path.startsWith(prefix + "/"))) {
                    return false;
                }
                openUrl(u.toString());
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                loading(false);
            }
        });
        parent.addView(web, idx, new android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        action(btnA1, R.drawable.ic_open, R.string.open_in_github, v -> openUrl(base));
        btnRefresh.setOnClickListener(v -> web.reload());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (web.canGoBack()) {
                    web.goBack();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
        loading(true);
        web.loadUrl(base);
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            if (web.getParent() instanceof ViewGroup) ((ViewGroup) web.getParent()).removeView(web);
            web.destroy();
        }
        super.onDestroy();
    }
}

package com.whatshub.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Isolated WhatsApp Web session activity.
 * Each subclass runs in its own OS process (:wa_slot_N) and calls
 * WebView.setDataDirectorySuffix("wa_slot_" + slot) for true cookie,
 * LocalStorage, IndexedDB, and cache isolation per account.
 */
public abstract class BaseSessionActivity extends Activity {

    private static final String WHATSAPP_WEB_URL = "https://web.whatsapp.com/";
    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final int REQ_FILE_CHOOSER = 2001;

    private WebView webView;
    private ProgressBar progressBar;
    private TextView titleView;
    private ValueCallback<Uri[]> filePathCallback;

    private String accountId;
    private String accountName;
    private String detectedName = "";
    private boolean isLinked = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    protected abstract int getSlotIndex();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Must be called BEFORE any WebView instance is created in this process
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                WebView.setDataDirectorySuffix("wa_slot_" + getSlotIndex());
            } catch (IllegalStateException ignored) {
                // Already set for this process
            }
        }
        super.onCreate(savedInstanceState);

        Intent intent = getIntent();
        accountId = intent.getStringExtra("account_id");
        accountName = intent.getStringExtra("account_name");
        if (accountName == null || accountName.trim().isEmpty()) {
            accountName = "Account " + (getSlotIndex() + 1);
        }
        boolean darkMode = intent.getBooleanExtra("dark_mode", true);
        boolean clearOnOpen = intent.getBooleanExtra("clear_on_open", false);

        if (clearOnOpen) {
            wipeIsolatedSessionAndExit();
            return;
        }

        ThemeColors colors = ThemeColors.of(darkMode);
        buildUi(colors);
        configureWebView();
        webView.loadUrl(WHATSAPP_WEB_URL);
        startLinkDetector();
    }

    private void buildUi(ThemeColors colors) {
        Window window = getWindow();
        window.setStatusBarColor(colors.subtle);
        window.setNavigationBarColor(colors.canvas);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.canvas);

        // Compact floating control bar
        LinearLayout topbar = new LinearLayout(this);
        topbar.setOrientation(LinearLayout.HORIZONTAL);
        topbar.setGravity(Gravity.CENTER_VERTICAL);
        topbar.setPadding(dp(8), dp(6), dp(8), dp(6));
        topbar.setBackgroundColor(colors.subtle);
        root.addView(topbar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ));

        TextView backBtn = makeChip("← Accounts", colors.canvas, colors.textPrimary, colors.border);
        backBtn.setOnClickListener(v -> returnResultAndFinish("update"));
        topbar.addView(backBtn);

        titleView = new TextView(this);
        titleView.setText(accountName);
        titleView.setTextColor(colors.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(dp(10), 0, dp(6), 0);
        titleView.setOnClickListener(v -> promptRename());
        topbar.addView(titleView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView reloadBtn = makeChip("↻", colors.canvas, colors.textSecondary, colors.border);
        reloadBtn.setOnClickListener(v -> {
            if (webView != null) webView.reload();
        });
        topbar.addView(reloadBtn);

        TextView logoutBtn = makeChip("Log Out", colors.statusRedSoft, colors.statusRed, Color.TRANSPARENT);
        LinearLayout.LayoutParams loLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        loLp.leftMargin = dp(6);
        logoutBtn.setOnClickListener(v -> confirmLogout());
        topbar.addView(logoutBtn, loLp);

        View div = new View(this);
        div.setBackgroundColor(colors.border);
        root.addView(div, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(android.content.res.ColorStateList.valueOf(colors.accentGreenDot));
        root.addView(progressBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3)
        ));

        webView = new WebView(this);
        root.addView(webView, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        setContentView(root);
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setUserAgentString(DESKTOP_USER_AGENT);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                progressBar.setVisibility(View.GONE);
                CookieManager.getInstance().flush();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (newProgress < 100) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(newProgress);
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                request.grant(request.getResources());
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (filePathCallback != null) filePathCallback.onReceiveValue(null);
                filePathCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE_CHOOSER);
                    return true;
                } catch (Exception e) {
                    filePathCallback = null;
                    return false;
                }
            }
        });
    }

    private void startLinkDetector() {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (webView == null || isFinishing()) return;
                String js = "(function(){try{"
                        + "var side=document.querySelector('#pane-side');"
                        + "var title=document.title||'';"
                        + "return (side?'LINKED':'QR')+'|||'+title;"
                        + "}catch(e){return 'QR|||';}})();";
                webView.evaluateJavascript(js, value -> {
                    if (value != null && value.contains("LINKED")) {
                        isLinked = true;
                        String clean = value.replace("\"", "");
                        String[] parts = clean.split("\\|\\|\\|");
                        if (parts.length > 1 && !parts[1].trim().isEmpty()) {
                            String t = parts[1].replaceAll("^\\(\\d+\\)\\s*", "").trim();
                            if (!t.isEmpty() && !t.equalsIgnoreCase("WhatsApp")
                                    && !t.equalsIgnoreCase("WhatsApp Web")) {
                                detectedName = t;
                            }
                        }
                    }
                });
                handler.postDelayed(this, 3500);
            }
        }, 3000);
    }

    private void promptRename() {
        final EditText input = new EditText(this);
        input.setText(accountName);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setPadding(dp(18), dp(14), dp(18), dp(14));
        new AlertDialog.Builder(this)
                .setTitle("Rename Account")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String next = input.getText().toString().trim();
                    if (!next.isEmpty()) {
                        accountName = next;
                        titleView.setText(next);
                    }
                })
                .show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Log Out This Account")
                .setMessage("Clear cookies, storage, and remove \"" + accountName + "\"?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log Out", (d, w) -> wipeIsolatedSessionAndExit())
                .show();
    }

    private void wipeIsolatedSessionAndExit() {
        try {
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
            WebStorage.getInstance().deleteAllData();
            if (webView != null) {
                webView.clearCache(true);
                webView.clearHistory();
                webView.loadUrl("about:blank");
            }
        } catch (Exception ignored) {
            // Best-effort cleanup
        }
        returnResultAndFinish("logout_delete");
    }

    private void returnResultAndFinish(String action) {
        Intent data = new Intent();
        data.putExtra("action", action);
        data.putExtra("account_id", accountId);
        data.putExtra("linked", isLinked);
        data.putExtra("custom_name", accountName);
        data.putExtra("detected_name", detectedName);
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_FILE_CHOOSER && filePathCallback != null) {
            Uri[] result = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            returnResultAndFinish("update");
        }
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        if (webView != null) {
            CookieManager.getInstance().flush();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private TextView makeChip(String text, int bg, int fg, int stroke) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(fg);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(10), dp(6), dp(10), dp(6));
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(6));
        if (stroke != Color.TRANSPARENT) d.setStroke(dp(1), stroke);
        tv.setBackground(d);
        return tv;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        ));
    }
}

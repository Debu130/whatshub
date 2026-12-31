package com.whatshub.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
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
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * Isolated WhatsApp Web session activity.
 * Includes smooth black-logo loading overlay, phone/tablet Fit-vs-Zoom toggle,
 * graceful offline retry UI, file uploads, and per-slot cookie/storage isolation.
 */
public abstract class BaseSessionActivity extends Activity {

    private static final String WHATSAPP_WEB_URL = "https://web.whatsapp.com/";
    private static final String DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36";
    private static final int REQ_FILE_CHOOSER = 2001;

    private ThemeColors colors;
    private WebView webView;
    private ProgressBar progressBar;
    private TextView titleView;
    private TextView zoomBtn;
    private LinearLayout loadingOverlay;
    private LinearLayout errorOverlay;
    private ValueCallback<Uri[]> filePathCallback;

    private String accountId;
    private String accountName;
    private String detectedName = "";
    private boolean isLinked = false;
    private boolean desktopZoomMode = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    protected abstract int getSlotIndex();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                WebView.setDataDirectorySuffix("wa_slot_" + getSlotIndex());
            } catch (IllegalStateException ignored) {
                // Already initialized for this process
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

        colors = ThemeColors.of(darkMode);
        buildUi();
        configureWebView();
        webView.loadUrl(WHATSAPP_WEB_URL);
        startLinkDetector();
    }

    private void buildUi() {
        Window window = getWindow();
        window.setStatusBarColor(colors.subtle);
        window.setNavigationBarColor(colors.canvas);
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility();
        if (colors.isDark) {
            flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        decor.setSystemUiVisibility(flags);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(colors.canvas);

        // Clean Top Bar
        LinearLayout topbar = new LinearLayout(this);
        topbar.setOrientation(LinearLayout.HORIZONTAL);
        topbar.setGravity(Gravity.CENTER_VERTICAL);
        topbar.setPadding(dp(8), dp(6), dp(8), dp(6));
        topbar.setBackgroundColor(colors.subtle);
        root.addView(topbar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ));

        TextView backBtn = makeChip("← Back", colors.canvas, colors.textPrimary, colors.border);
        backBtn.setOnClickListener(v -> returnResultAndFinish("update"));
        topbar.addView(backBtn);

        titleView = new TextView(this);
        titleView.setText(accountName);
        titleView.setTextColor(colors.textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        titleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setPadding(dp(10), 0, dp(6), 0);
        titleView.setOnClickListener(v -> promptRename());
        topbar.addView(titleView, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        zoomBtn = makeChip("Fit", colors.canvas, colors.textSecondary, colors.border);
        zoomBtn.setOnClickListener(v -> toggleZoomMode());
        topbar.addView(zoomBtn);

        TextView reloadBtn = makeChip("↻", colors.canvas, colors.textSecondary, colors.border);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        rLp.leftMargin = dp(5);
        reloadBtn.setOnClickListener(v -> reloadPage());
        topbar.addView(reloadBtn, rLp);

        TextView logoutBtn = makeChip("Out", colors.statusRedSoft, colors.statusRed, Color.TRANSPARENT);
        LinearLayout.LayoutParams loLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        loLp.leftMargin = dp(5);
        logoutBtn.setOnClickListener(v -> confirmLogout());
        topbar.addView(logoutBtn, loLp);

        View div = new View(this);
        div.setBackgroundColor(colors.border);
        root.addView(div, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgressTintList(ColorStateList.valueOf(colors.accentGreenDot));
        root.addView(progressBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(3)
        ));

        // WebView Stage with smooth Loading Overlay & Offline Error Overlay
        FrameLayout stage = new FrameLayout(this);
        root.addView(stage, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        webView = new WebView(this);
        webView.setBackgroundColor(colors.canvas);
        stage.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Loading overlay
        loadingOverlay = new LinearLayout(this);
        loadingOverlay.setOrientation(LinearLayout.VERTICAL);
        loadingOverlay.setGravity(Gravity.CENTER);
        loadingOverlay.setBackgroundColor(Color.BLACK);

        ImageView loadLogo = new ImageView(this);
        loadLogo.setImageResource(R.drawable.whatshub_logo_black);
        loadLogo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        loadingOverlay.addView(loadLogo, new LinearLayout.LayoutParams(dp(84), dp(84)));

        ProgressBar spinner = new ProgressBar(this);
        spinner.setIndeterminateTintList(ColorStateList.valueOf(colors.accentGreenDot));
        LinearLayout.LayoutParams spLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        spLp.topMargin = dp(18);
        loadingOverlay.addView(spinner, spLp);

        TextView loadText = new TextView(this);
        loadText.setText("Loading isolated WhatsApp Web session…");
        loadText.setTextColor(Color.parseColor("#8B949E"));
        loadText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        LinearLayout.LayoutParams ltLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ltLp.topMargin = dp(12);
        loadingOverlay.addView(loadText, ltLp);

        stage.addView(loadingOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Offline / Error retry overlay
        errorOverlay = new LinearLayout(this);
        errorOverlay.setOrientation(LinearLayout.VERTICAL);
        errorOverlay.setGravity(Gravity.CENTER);
        errorOverlay.setPadding(dp(28), dp(28), dp(28), dp(28));
        errorOverlay.setBackgroundColor(colors.canvas);
        errorOverlay.setVisibility(View.GONE);

        TextView errTitle = new TextView(this);
        errTitle.setText("Connection issue");
        errTitle.setTextColor(colors.textPrimary);
        errTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        errTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        errorOverlay.addView(errTitle);

        TextView errMsg = new TextView(this);
        errMsg.setText("Could not reach WhatsApp Web.\nCheck your internet connection and tap Retry.");
        errMsg.setTextColor(colors.textSecondary);
        errMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        errMsg.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams emLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        emLp.topMargin = dp(8);
        emLp.bottomMargin = dp(20);
        errorOverlay.addView(errMsg, emLp);

        TextView retryBtn = makeChip("Retry Connection", colors.accentGreen, Color.WHITE, Color.TRANSPARENT);
        retryBtn.setPadding(dp(20), dp(11), dp(20), dp(11));
        retryBtn.setOnClickListener(v -> reloadPage());
        errorOverlay.addView(retryBtn);

        stage.addView(errorOverlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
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
                hideLoadingOverlay();
                CookieManager.getInstance().flush();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    hideLoadingOverlay();
                    errorOverlay.setVisibility(View.VISIBLE);
                }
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
                if (newProgress >= 70) {
                    hideLoadingOverlay();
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

    private void hideLoadingOverlay() {
        if (loadingOverlay.getVisibility() == View.VISIBLE) {
            loadingOverlay.animate()
                    .alpha(0f)
                    .setDuration(260)
                    .withEndAction(() -> loadingOverlay.setVisibility(View.GONE))
                    .start();
        }
    }

    private void reloadPage() {
        errorOverlay.setVisibility(View.GONE);
        loadingOverlay.setAlpha(1f);
        loadingOverlay.setVisibility(View.VISIBLE);
        if (webView != null) {
            webView.loadUrl(WHATSAPP_WEB_URL);
        }
    }

    private void toggleZoomMode() {
        desktopZoomMode = !desktopZoomMode;
        if (webView != null) {
            WebSettings s = webView.getSettings();
            s.setLoadWithOverviewMode(!desktopZoomMode);
            webView.setInitialScale(desktopZoomMode ? 100 : 0);
            zoomBtn.setText(desktopZoomMode ? "100%" : "Fit");
        }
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
                handler.postDelayed(this, 3200);
            }
        }, 2800);
    }

    private void promptRename() {
        final EditText input = new EditText(this);
        input.setText(accountName);
        input.setSelection(input.getText().length());
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setPadding(dp(20), dp(14), dp(20), dp(14));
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
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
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
        tv.setGravity(Gravity.CENTER);
        tv.setMinimumHeight(dp(36));
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        GradientDrawable d = new GradientDrawable();
        d.setColor(bg);
        d.setCornerRadius(dp(7));
        if (stroke != Color.TRANSPARENT) d.setStroke(dp(1), stroke);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(7));
        Drawable ripple = new RippleDrawable(ColorStateList.valueOf(colors.ripple), d, mask);
        tv.setBackground(ripple);
        return tv;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        ));
    }
}

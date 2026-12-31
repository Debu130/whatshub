package com.whatshub.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.animation.PathInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Clean, smooth, phone & tablet responsive GitHub-style Home Screen.
 * Features centered tablet max-width, summary stats strip, crisp ripple feedback,
 * smooth entrance animations, safe overflow menu, swipe-left-to-delete, and FAB.
 */
public class MainActivity extends Activity {

    private static final int REQ_SESSION = 1001;

    private static final Class<?>[] SESSION_CLASSES = new Class<?>[]{
            SessionActivity0.class,
            SessionActivity1.class,
            SessionActivity2.class,
            SessionActivity3.class,
            SessionActivity4.class,
            SessionActivity5.class,
            SessionActivity6.class,
            SessionActivity7.class
    };

    private AccountStore store;
    private ThemeColors colors;
    private String searchQuery = "";
    private boolean animateRowsOnNextRender = true;

    private LinearLayout listContent;
    private FrameLayout fabContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AccountStore(this);
        rebuildUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (listContent != null) {
            animateRowsOnNextRender = false;
            renderAccounts();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_SESSION && resultCode == RESULT_OK && data != null) {
            String action = data.getStringExtra("action");
            String accountId = data.getStringExtra("account_id");
            if (accountId == null) return;

            if ("logout_delete".equals(action)) {
                store.deleteById(accountId);
                Toast.makeText(this, "Account logged out & session wiped", Toast.LENGTH_SHORT).show();
            } else {
                AccountModel acc = store.findById(accountId);
                if (acc != null) {
                    boolean linked = data.getBooleanExtra("linked", acc.linked);
                    String detectedName = data.getStringExtra("detected_name");
                    String customName = data.getStringExtra("custom_name");
                    acc.linked = linked;
                    acc.lastActiveMs = System.currentTimeMillis();
                    if (customName != null && !customName.trim().isEmpty()) {
                        acc.name = customName.trim();
                    } else if (detectedName != null && !detectedName.trim().isEmpty()
                            && !detectedName.equalsIgnoreCase("WhatsApp")) {
                        acc.name = detectedName.trim();
                    }
                    store.upsert(acc);
                }
            }
            animateRowsOnNextRender = false;
            renderAccounts();
        }
    }

    private boolean isTabletLayout() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float widthDp = dm.widthPixels / dm.density;
        return widthDp >= 640f;
    }

    private int getContentHorizontalPaddingPx() {
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float widthDp = dm.widthPixels / dm.density;
        if (widthDp >= 760f) {
            float extra = (widthDp - 720f) / 2f;
            return dp(Math.round(Math.max(24f, extra)));
        }
        return isTabletLayout() ? dp(24) : dp(16);
    }

    private void rebuildUi() {
        colors = ThemeColors.of(store.isDarkMode());
        applySystemBars();

        FrameLayout outer = new FrameLayout(this);
        outer.setBackgroundColor(colors.canvas);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        outer.addView(root, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Crisp Sticky GitHub-style Header Bar
        LinearLayout headerWrap = new LinearLayout(this);
        headerWrap.setOrientation(LinearLayout.HORIZONTAL);
        headerWrap.setGravity(Gravity.CENTER_VERTICAL);
        headerWrap.setBackgroundColor(colors.subtle);
        int sidePad = getContentHorizontalPaddingPx();
        headerWrap.setPadding(sidePad, dp(10), sidePad, dp(10));
        root.addView(headerWrap, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(62)
        ));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.whatshub_logo_black);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setBackground(roundRect(Color.BLACK, dp(9), colors.border, dp(1)));
        logo.setPadding(dp(2), dp(2), dp(2), dp(2));
        headerWrap.addView(logo, new LinearLayout.LayoutParams(dp(36), dp(36)));

        LinearLayout brandCol = new LinearLayout(this);
        brandCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bcLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bcLp.leftMargin = dp(11);
        headerWrap.addView(brandCol, bcLp);

        TextView brand = new TextView(this);
        brand.setText("WhatsHub");
        brand.setTextColor(colors.textPrimary);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        brand.setLetterSpacing(-0.02f);
        brandCol.addView(brand);

        TextView brandSub = new TextView(this);
        brandSub.setText("Multi-Session Manager");
        brandSub.setTextColor(colors.textMuted);
        brandSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        brandCol.addView(brandSub);

        // Theme toggle button with ripple and 44dp touch target
        TextView themeBtn = makeTouchIconButton(colors.isDark ? "☀" : "☾", colors.textSecondary);
        themeBtn.setContentDescription("Toggle Dark or Light Mode");
        themeBtn.setOnClickListener(v -> {
            store.setDarkMode(!store.isDarkMode());
            animateRowsOnNextRender = false;
            rebuildUi();
        });
        headerWrap.addView(themeBtn);

        // Crisp header "+ Add" button
        TextView addBtn = new TextView(this);
        addBtn.setText("+ Add");
        addBtn.setTextColor(Color.WHITE);
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        addBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        addBtn.setGravity(Gravity.CENTER);
        addBtn.setMinimumHeight(dp(40));
        addBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        addBtn.setBackground(ripple(roundRect(colors.accentGreen, dp(8), Color.TRANSPARENT, 0), dp(8)));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)
        );
        addLp.leftMargin = dp(6);
        addBtn.setOnClickListener(v -> promptAddAccount());
        headerWrap.addView(addBtn, addLp);

        View divider = new View(this);
        divider.setBackgroundColor(colors.border);
        root.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ));

        // Scrollable Responsive Body
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_ALWAYS);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        listContent = new LinearLayout(this);
        listContent.setOrientation(LinearLayout.VERTICAL);
        listContent.setPadding(sidePad, dp(20), sidePad, dp(96));
        scroll.addView(listContent, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT
        ));

        // Thumb-friendly Floating Action Button (shown when accounts exist)
        fabContainer = new FrameLayout(this);
        FrameLayout.LayoutParams fabWrapLp = new FrameLayout.LayoutParams(
                dp(58), dp(58), Gravity.BOTTOM | Gravity.END
        );
        fabWrapLp.rightMargin = isTabletLayout() ? dp(32) : dp(20);
        fabWrapLp.bottomMargin = isTabletLayout() ? dp(30) : dp(22);

        TextView fab = new TextView(this);
        fab.setText("+");
        fab.setTextColor(Color.WHITE);
        fab.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        fab.setGravity(Gravity.CENTER);
        fab.setElevation(dp(6));
        fab.setContentDescription("Add new WhatsApp account");
        fab.setBackground(ripple(circle(colors.accentGreen), dp(29)));
        fab.setOnClickListener(v -> promptAddAccount());
        fabContainer.addView(fab, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));
        outer.addView(fabContainer, fabWrapLp);

        setContentView(outer);
        renderAccounts();
    }

    private void applySystemBars() {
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
    }

    private void renderAccounts() {
        listContent.removeAllViews();
        List<AccountModel> all = store.loadAll();
        int linkedCount = 0;
        for (AccountModel a : all) {
            if (a.linked) linkedCount++;
        }
        int freeSlots = Math.max(0, AccountStore.MAX_SLOTS - all.size());

        // Compact Summary Stats Strip (great for both phones and tablets)
        LinearLayout statsRow = new LinearLayout(this);
        statsRow.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams srLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        srLp.bottomMargin = dp(18);
        statsRow.addView(buildStatCard("Linked", String.valueOf(linkedCount), colors.accentGreenDot, false));
        statsRow.addView(buildStatCard("Total", String.valueOf(all.size()), colors.accentBlue, true));
        statsRow.addView(buildStatCard("Free Slots", String.valueOf(freeSlots), colors.textSecondary, true));
        listContent.addView(statsRow, srLp);

        // Empty State: prominent centered "+" card
        if (all.isEmpty()) {
            fabContainer.setVisibility(View.GONE);

            LinearLayout emptyBox = new LinearLayout(this);
            emptyBox.setOrientation(LinearLayout.VERTICAL);
            emptyBox.setGravity(Gravity.CENTER_HORIZONTAL);
            emptyBox.setPadding(dp(24), dp(48), dp(24), dp(48));
            emptyBox.setBackground(roundRect(colors.subtle, dp(12), colors.border, dp(1)));

            TextView plusCircle = new TextView(this);
            plusCircle.setText("+");
            plusCircle.setTextColor(Color.WHITE);
            plusCircle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 38);
            plusCircle.setGravity(Gravity.CENTER);
            plusCircle.setElevation(dp(4));
            plusCircle.setBackground(ripple(circle(colors.accentGreen), dp(39)));
            LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(dp(78), dp(78));
            pcLp.bottomMargin = dp(18);
            plusCircle.setOnClickListener(v -> promptAddAccount());
            emptyBox.addView(plusCircle, pcLp);

            TextView emptyTitle = new TextView(this);
            emptyTitle.setText("Add your first WhatsApp account");
            emptyTitle.setTextColor(colors.textPrimary);
            emptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            emptyTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            emptyTitle.setGravity(Gravity.CENTER);
            emptyBox.addView(emptyTitle);

            TextView emptySub = new TextView(this);
            emptySub.setText("Tap the + button to open a live WhatsApp Web QR code.\nRun up to "
                    + AccountStore.MAX_SLOTS
                    + " completely isolated accounts on this phone or tablet — free & persistent.");
            emptySub.setTextColor(colors.textSecondary);
            emptySub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            emptySub.setGravity(Gravity.CENTER);
            emptySub.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams esLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            esLp.topMargin = dp(8);
            esLp.bottomMargin = dp(20);
            emptyBox.addView(emptySub, esLp);

            TextView ctaBtn = new TextView(this);
            ctaBtn.setText("Link via QR Code");
            ctaBtn.setTextColor(Color.WHITE);
            ctaBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            ctaBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            ctaBtn.setGravity(Gravity.CENTER);
            ctaBtn.setPadding(dp(22), dp(12), dp(22), dp(12));
            ctaBtn.setBackground(ripple(roundRect(colors.accentGreen, dp(8), Color.TRANSPARENT, 0), dp(8)));
            ctaBtn.setOnClickListener(v -> promptAddAccount());
            emptyBox.addView(ctaBtn);

            listContent.addView(emptyBox, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ));

            addFooterTips();
            animateRowsOnNextRender = false;
            return;
        }

        fabContainer.setVisibility(View.VISIBLE);

        // Clean Filter Search Box
        EditText searchInput = new EditText(this);
        searchInput.setHint("Search linked accounts…");
        searchInput.setHintTextColor(colors.textMuted);
        searchInput.setTextColor(colors.textPrimary);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(14), dp(11), dp(14), dp(11));
        searchInput.setBackground(roundRect(colors.subtle, dp(8), colors.border, dp(1)));
        searchInput.setText(searchQuery);
        searchInput.setSelection(searchQuery.length());
        LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        sLp.bottomMargin = dp(12);
        listContent.addView(searchInput, sLp);

        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        List<AccountModel> filtered = new ArrayList<>();
        for (AccountModel a : all) {
            if (q.isEmpty()
                    || a.getDisplayName().toLowerCase(Locale.ROOT).contains(q)
                    || (a.label != null && a.label.toLowerCase(Locale.ROOT).contains(q))
                    || (a.phone != null && a.phone.toLowerCase(Locale.ROOT).contains(q))) {
                filtered.add(a);
            }
        }

        // GitHub-style repo container box
        LinearLayout repoBox = new LinearLayout(this);
        repoBox.setOrientation(LinearLayout.VERTICAL);
        repoBox.setBackground(roundRect(colors.canvas, dp(10), colors.border, dp(1)));
        listContent.addView(repoBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        LinearLayout repoHeader = new LinearLayout(this);
        repoHeader.setOrientation(LinearLayout.HORIZONTAL);
        repoHeader.setGravity(Gravity.CENTER_VERTICAL);
        repoHeader.setPadding(dp(14), dp(11), dp(14), dp(11));
        repoHeader.setBackground(topRoundedRect(colors.subtle, dp(10)));

        TextView rhTitle = new TextView(this);
        rhTitle.setText("Connected Accounts");
        rhTitle.setTextColor(colors.textPrimary);
        rhTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        rhTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        repoHeader.addView(rhTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView rhMeta = new TextView(this);
        rhMeta.setText(all.size() + "/" + AccountStore.MAX_SLOTS + " slots");
        rhMeta.setTextColor(colors.textSecondary);
        rhMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        repoHeader.addView(rhMeta);
        repoBox.addView(repoHeader);

        View topDiv = new View(this);
        topDiv.setBackgroundColor(colors.border);
        repoBox.addView(topDiv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ));

        PathInterpolator easeOut = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        for (int i = 0; i < filtered.size(); i++) {
            final AccountModel acc = filtered.get(i);
            View rowView = buildAccountSwipeRow(acc);
            if (animateRowsOnNextRender) {
                rowView.setAlpha(0f);
                rowView.setTranslationY(dp(10));
                rowView.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setStartDelay(i * 45L)
                        .setDuration(260)
                        .setInterpolator(easeOut)
                        .start();
            }
            repoBox.addView(rowView);
            if (i < filtered.size() - 1) {
                View rowDiv = new View(this);
                rowDiv.setBackgroundColor(colors.borderMuted);
                repoBox.addView(rowDiv, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
                ));
            }
        }

        if (filtered.isEmpty()) {
            TextView none = new TextView(this);
            none.setText("No accounts match \"" + searchQuery + "\"");
            none.setTextColor(colors.textSecondary);
            none.setGravity(Gravity.CENTER);
            none.setPadding(dp(16), dp(26), dp(16), dp(26));
            repoBox.addView(none);
        }

        // Persistent "+" bar directly below saved accounts
        LinearLayout addBar = new LinearLayout(this);
        addBar.setOrientation(LinearLayout.HORIZONTAL);
        addBar.setGravity(Gravity.CENTER);
        addBar.setPadding(dp(14), dp(15), dp(14), dp(15));
        GradientDrawable dashed = new GradientDrawable();
        dashed.setColor(colors.subtle);
        dashed.setCornerRadius(dp(10));
        dashed.setStroke(dp(1), colors.border, dp(6), dp(4));
        addBar.setBackground(ripple(dashed, dp(10)));
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        abLp.topMargin = dp(14);

        TextView smallPlus = new TextView(this);
        smallPlus.setText("+");
        smallPlus.setTextColor(Color.WHITE);
        smallPlus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        smallPlus.setGravity(Gravity.CENTER);
        smallPlus.setBackground(circle(colors.accentGreen));
        addBar.addView(smallPlus, new LinearLayout.LayoutParams(dp(28), dp(28)));

        TextView addBarLabel = new TextView(this);
        addBarLabel.setText(freeSlots == 0
                ? "All " + AccountStore.MAX_SLOTS + " isolated slots in use"
                : "Add another WhatsApp account");
        addBarLabel.setTextColor(colors.textPrimary);
        addBarLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        addBarLabel.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams ablLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        ablLp.leftMargin = dp(10);
        addBar.addView(addBarLabel, ablLp);
        addBar.setOnClickListener(v -> promptAddAccount());
        listContent.addView(addBar, abLp);

        addFooterTips();
        animateRowsOnNextRender = false;

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String next = s.toString();
                if (!next.equals(searchQuery)) {
                    searchQuery = next;
                    animateRowsOnNextRender = false;
                    renderAccounts();
                }
            }
        });
    }

    private View buildStatCard(String label, String value, int valueColor, boolean addLeftMargin) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(11), dp(12), dp(11));
        card.setBackground(roundRect(colors.subtle, dp(9), colors.border, dp(1)));

        TextView valTv = new TextView(this);
        valTv.setText(value);
        valTv.setTextColor(valueColor);
        valTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        valTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        card.addView(valTv);

        TextView lblTv = new TextView(this);
        lblTv.setText(label);
        lblTv.setTextColor(colors.textSecondary);
        lblTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        card.addView(lblTv);

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (addLeftMargin) lp.leftMargin = dp(10);
        card.setLayoutParams(lp);
        return card;
    }

    private View buildAccountSwipeRow(final AccountModel acc) {
        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setBackgroundColor(colors.statusRed);

        TextView deleteHint = new TextView(this);
        deleteHint.setText("Log out & wipe");
        deleteHint.setTextColor(Color.WHITE);
        deleteHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        deleteHint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        deleteHint.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        deleteHint.setPadding(0, 0, dp(22), 0);
        wrapper.addView(deleteHint, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(68));
        row.setPadding(dp(14), dp(12), dp(8), dp(12));
        row.setBackground(ripple(new GradientDrawable() {{
            setColor(colors.canvas);
        }}, 0));

        // Avatar with subtle status ring dot overlay
        FrameLayout avatarWrap = new FrameLayout(this);
        TextView avatar = new TextView(this);
        avatar.setText(getInitials(acc.getDisplayName()));
        avatar.setTextColor(colors.textPrimary);
        avatar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        avatar.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(roundRect(colors.subtle, dp(99), colors.border, dp(1)));
        avatarWrap.addView(avatar, new FrameLayout.LayoutParams(dp(42), dp(42), Gravity.CENTER));

        View statusDot = new View(this);
        GradientDrawable dotBg = circle(acc.linked ? colors.accentGreenDot : colors.statusAmber);
        dotBg.setStroke(dp(2), colors.canvas);
        statusDot.setBackground(dotBg);
        avatarWrap.addView(statusDot, new FrameLayout.LayoutParams(dp(13), dp(13), Gravity.BOTTOM | Gravity.END));
        row.addView(avatarWrap, new LinearLayout.LayoutParams(dp(44), dp(44)));

        // Account Metadata
        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        metaLp.leftMargin = dp(13);
        metaLp.rightMargin = dp(8);
        row.addView(meta, metaLp);

        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(titleLine);

        TextView nameTv = new TextView(this);
        nameTv.setText(acc.getDisplayName());
        nameTv.setTextColor(colors.accentBlue);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        titleLine.addView(nameTv);

        // Status pill badge
        TextView badge = new TextView(this);
        badge.setText(acc.linked ? "Active" : "Link QR");
        badge.setTextColor(acc.linked ? colors.accentGreenDot : colors.statusAmber);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        badge.setPadding(dp(7), dp(2), dp(7), dp(2));
        badge.setBackground(roundRect(
                acc.linked ? colors.accentGreenSoft : colors.statusAmberSoft,
                dp(99), Color.TRANSPARENT, 0
        ));
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        bLp.leftMargin = dp(8);
        titleLine.addView(badge, bLp);

        CharSequence relTime = DateUtils.getRelativeTimeSpanString(
                acc.lastActiveMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
        );
        String sub = "Slot " + (acc.slot + 1) + " · Last active " + relTime;
        TextView subTv = new TextView(this);
        subTv.setText(sub);
        subTv.setTextColor(colors.textSecondary);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(3);
        meta.addView(subTv, subLp);

        // Safe overflow menu button (prevents accidental deletes)
        TextView menuBtn = makeTouchIconButton("⋮", colors.textSecondary);
        menuBtn.setContentDescription("Account options");
        menuBtn.setOnClickListener(v -> showAccountMenu(v, acc));
        row.addView(menuBtn);

        // Tap + Swipe-left-to-delete gesture handling
        final float[] downX = {0};
        final float[] downY = {0};
        final boolean[] swiping = {false};
        row.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    downX[0] = event.getRawX();
                    downY[0] = event.getRawY();
                    swiping[0] = false;
                    return false;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - downX[0];
                    float dy = event.getRawY() - downY[0];
                    if (!swiping[0] && Math.abs(dx) > dp(16) && Math.abs(dx) > Math.abs(dy) * 1.4f) {
                        swiping[0] = true;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (swiping[0] && dx < 0) {
                        v.setTranslationX(Math.max(dx, -dp(140)));
                        return true;
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    if (swiping[0]) {
                        float tx = v.getTranslationX();
                        v.animate().translationX(0f).setDuration(200).start();
                        if (tx <= -dp(92)) {
                            confirmDelete(acc);
                        }
                        swiping[0] = false;
                        return true;
                    }
                    break;
                }
            }
            return false;
        });

        row.setOnClickListener(v -> openSession(acc));

        wrapper.addView(row, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ));
        return wrapper;
    }

    private void showAccountMenu(View anchor, final AccountModel acc) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(0, 1, 0, acc.linked ? "Open Chats" : "Open QR Code");
        menu.getMenu().add(0, 2, 1, "Rename Account");
        menu.getMenu().add(0, 3, 2, "Log Out & Wipe Session");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1:
                    openSession(acc);
                    return true;
                case 2:
                    promptRename(acc);
                    return true;
                case 3:
                    confirmDelete(acc);
                    return true;
                default:
                    return false;
            }
        });
        menu.show();
    }

    private void promptRename(final AccountModel acc) {
        final EditText input = new EditText(this);
        input.setText(acc.getDisplayName());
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
                        acc.name = next;
                        acc.label = next;
                        store.upsert(acc);
                        animateRowsOnNextRender = false;
                        renderAccounts();
                    }
                })
                .show();
    }

    private void promptAddAccount() {
        final int freeSlot = store.findNextFreeSlot();
        if (freeSlot < 0) {
            Toast.makeText(this, "All " + AccountStore.MAX_SLOTS
                    + " isolated slots are in use. Log out one account to add another.", Toast.LENGTH_LONG).show();
            return;
        }

        final EditText input = new EditText(this);
        input.setHint("e.g., Personal, Work, Support");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setPadding(dp(20), dp(14), dp(20), dp(14));

        new AlertDialog.Builder(this)
                .setTitle("Link WhatsApp Account")
                .setMessage("Choose a label for Slot " + (freeSlot + 1)
                        + " (opens an isolated WhatsApp Web QR session):")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Open QR Code", (d, w) -> {
                    String entered = input.getText().toString().trim();
                    String name = entered.isEmpty() ? "Account " + (freeSlot + 1) : entered;
                    long now = System.currentTimeMillis();
                    AccountModel acc = new AccountModel(
                            "wa-" + UUID.randomUUID().toString().substring(0, 8),
                            freeSlot,
                            name,
                            entered,
                            "",
                            false,
                            now,
                            now
                    );
                    store.upsert(acc);
                    animateRowsOnNextRender = false;
                    renderAccounts();
                    openSession(acc);
                })
                .show();
    }

    private void openSession(AccountModel acc) {
        int slot = Math.max(0, Math.min(acc.slot, SESSION_CLASSES.length - 1));
        Intent intent = new Intent(this, SESSION_CLASSES[slot]);
        intent.putExtra("account_id", acc.id);
        intent.putExtra("account_name", acc.getDisplayName());
        intent.putExtra("slot", slot);
        intent.putExtra("dark_mode", store.isDarkMode());
        intent.putExtra("clear_on_open", false);
        startActivityForResult(intent, REQ_SESSION);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }

    private void confirmDelete(final AccountModel acc) {
        new AlertDialog.Builder(this)
                .setTitle("Log Out & Remove Account")
                .setMessage("Log out \"" + acc.getDisplayName()
                        + "\" and permanently wipe its isolated session data from this device?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log Out & Delete", (d, w) -> {
                    int slot = Math.max(0, Math.min(acc.slot, SESSION_CLASSES.length - 1));
                    Intent intent = new Intent(this, SESSION_CLASSES[slot]);
                    intent.putExtra("account_id", acc.id);
                    intent.putExtra("account_name", acc.getDisplayName());
                    intent.putExtra("slot", slot);
                    intent.putExtra("dark_mode", store.isDarkMode());
                    intent.putExtra("clear_on_open", true);
                    startActivityForResult(intent, REQ_SESSION);
                })
                .show();
    }

    private void addFooterTips() {
        TextView foot = new TextView(this);
        foot.setText("Tip: Tap an account to open chats · Swipe left or tap ⋮ for options");
        foot.setTextColor(colors.textMuted);
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(20);
        listContent.addView(foot, lp);

        TextView footSub = new TextView(this);
        footSub.setText("WhatsHub v1.1.0 · Isolated OS processes · 100% Free & Open-Source");
        footSub.setTextColor(colors.textMuted);
        footSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        footSub.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp2.topMargin = dp(4);
        listContent.addView(footSub, lp2);
    }

    private TextView makeTouchIconButton(String glyph, int color) {
        TextView btn = new TextView(this);
        btn.setText(glyph);
        btn.setTextColor(color);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(ripple(roundRect(Color.TRANSPARENT, dp(22), Color.TRANSPARENT, 0), dp(22)));
        btn.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(44)));
        return btn;
    }

    private Drawable ripple(Drawable content, int radiusPx) {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(radiusPx);
        return new RippleDrawable(ColorStateList.valueOf(colors.ripple), content, mask);
    }

    private String getInitials(String name) {
        String clean = name == null ? "WA" : name.trim();
        String[] parts = clean.split("\\s+");
        if (parts.length >= 2 && !parts[0].isEmpty() && !parts[1].isEmpty()) {
            return ("" + parts[0].charAt(0) + parts[1].charAt(0)).toUpperCase(Locale.ROOT);
        }
        return clean.length() >= 2
                ? clean.substring(0, 2).toUpperCase(Locale.ROOT)
                : clean.toUpperCase(Locale.ROOT);
    }

    private GradientDrawable roundRect(int fill, int radiusPx, int stroke, int strokeW) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(radiusPx);
        if (strokeW > 0) d.setStroke(strokeW, stroke);
        return d;
    }

    private GradientDrawable topRoundedRect(int fill, int radiusPx) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadii(new float[]{radiusPx, radiusPx, radiusPx, radiusPx, 0, 0, 0, 0});
        return d;
    }

    private GradientDrawable circle(int fill) {
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(fill);
        return d;
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        ));
    }
}

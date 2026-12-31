package com.whatshub.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * GitHub-style Multi-Session WhatsApp Home Screen.
 * Displays stacked repository-style account bars with crisp borders, status dots,
 * search filtering, swipe-left-to-delete, Dark/Light mode toggle, and persistent "+" CTA.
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

    private LinearLayout rootLayout;
    private LinearLayout listContent;
    private TextView headerCountPill;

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
            renderAccounts();
        }
    }

    private void rebuildUi() {
        colors = ThemeColors.of(store.isDarkMode());
        applySystemBars();

        rootLayout = new LinearLayout(this);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(colors.canvas);

        // Sticky GitHub-style Header Bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(12), dp(12), dp(12));
        header.setBackgroundColor(colors.subtle);
        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(60)
        );
        rootLayout.addView(header, headerLp);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.whatshub_logo_black);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setBackground(roundRect(Color.BLACK, dp(7), colors.border, dp(1)));
        logo.setPadding(dp(2), dp(2), dp(2), dp(2));
        header.addView(logo, new LinearLayout.LayoutParams(dp(32), dp(32)));

        TextView brand = new TextView(this);
        brand.setText("WhatsHub");
        brand.setTextColor(colors.textPrimary);
        brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        brand.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        brandLp.leftMargin = dp(10);
        header.addView(brand, brandLp);

        View spacer = new View(this);
        header.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

        // Theme toggle button
        TextView themeBtn = makeIconButton(colors.isDark ? "☀" : "☾");
        themeBtn.setContentDescription("Toggle theme");
        themeBtn.setOnClickListener(v -> {
            store.setDarkMode(!store.isDarkMode());
            rebuildUi();
        });
        header.addView(themeBtn);

        // Header "+ Add" button
        TextView addBtn = new TextView(this);
        addBtn.setText("+ Add");
        addBtn.setTextColor(Color.WHITE);
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        addBtn.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        addBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        addBtn.setBackground(roundRect(colors.accentGreen, dp(6), Color.TRANSPARENT, 0));
        LinearLayout.LayoutParams addLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        addLp.leftMargin = dp(8);
        addBtn.setOnClickListener(v -> promptAddAccount());
        header.addView(addBtn, addLp);

        // Crisp header bottom divider
        View divider = new View(this);
        divider.setBackgroundColor(colors.border);
        rootLayout.addView(divider, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ));

        // Scrollable Body
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        rootLayout.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        listContent = new LinearLayout(this);
        listContent.setOrientation(LinearLayout.VERTICAL);
        listContent.setPadding(dp(16), dp(20), dp(16), dp(36));
        scroll.addView(listContent, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT
        ));

        setContentView(rootLayout);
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

        // Toolbar row: "Accounts" + count pill
        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        tbLp.bottomMargin = dp(14);
        listContent.addView(toolbar, tbLp);

        TextView heading = new TextView(this);
        heading.setText("Accounts");
        heading.setTextColor(colors.textPrimary);
        heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        toolbar.addView(heading);

        headerCountPill = new TextView(this);
        headerCountPill.setText(linkedCount + "/" + all.size() + " linked");
        headerCountPill.setTextColor(colors.textSecondary);
        headerCountPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        headerCountPill.setPadding(dp(9), dp(3), dp(9), dp(3));
        headerCountPill.setBackground(roundRect(colors.subtle, dp(99), colors.border, dp(1)));
        LinearLayout.LayoutParams pillLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        pillLp.leftMargin = dp(10);
        toolbar.addView(headerCountPill, pillLp);

        // Empty State: prominent centered "+" button
        if (all.isEmpty()) {
            LinearLayout emptyBox = new LinearLayout(this);
            emptyBox.setOrientation(LinearLayout.VERTICAL);
            emptyBox.setGravity(Gravity.CENTER_HORIZONTAL);
            emptyBox.setPadding(dp(24), dp(52), dp(24), dp(52));
            emptyBox.setBackground(roundRect(colors.subtle, dp(8), colors.border, dp(1)));

            TextView plusCircle = new TextView(this);
            plusCircle.setText("+");
            plusCircle.setTextColor(Color.WHITE);
            plusCircle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 36);
            plusCircle.setGravity(Gravity.CENTER);
            plusCircle.setBackground(circle(colors.accentGreen));
            LinearLayout.LayoutParams pcLp = new LinearLayout.LayoutParams(dp(74), dp(74));
            pcLp.bottomMargin = dp(18);
            plusCircle.setOnClickListener(v -> promptAddAccount());
            emptyBox.addView(plusCircle, pcLp);

            TextView emptyTitle = new TextView(this);
            emptyTitle.setText("Link your first WhatsApp account");
            emptyTitle.setTextColor(colors.textPrimary);
            emptyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
            emptyTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            emptyTitle.setGravity(Gravity.CENTER);
            emptyBox.addView(emptyTitle);

            TextView emptySub = new TextView(this);
            emptySub.setText("Tap the + button to scan a QR code and run up to " + AccountStore.MAX_SLOTS
                    + " isolated WhatsApp Web accounts right on your phone — 100% free & persistent.");
            emptySub.setTextColor(colors.textSecondary);
            emptySub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            emptySub.setGravity(Gravity.CENTER);
            emptySub.setLineSpacing(dp(3), 1f);
            LinearLayout.LayoutParams esLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            esLp.topMargin = dp(8);
            emptyBox.addView(emptySub, esLp);

            listContent.addView(emptyBox, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ));

            addFooterNote();
            return;
        }

        // Filter search box when accounts exist
        EditText searchInput = new EditText(this);
        searchInput.setHint("Filter accounts…");
        searchInput.setHintTextColor(colors.textMuted);
        searchInput.setTextColor(colors.textPrimary);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(12), dp(9), dp(12), dp(9));
        searchInput.setBackground(roundRect(colors.subtle, dp(6), colors.border, dp(1)));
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
        repoBox.setBackground(roundRect(colors.canvas, dp(8), colors.border, dp(1)));
        listContent.addView(repoBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        // Container header
        LinearLayout repoHeader = new LinearLayout(this);
        repoHeader.setOrientation(LinearLayout.HORIZONTAL);
        repoHeader.setGravity(Gravity.CENTER_VERTICAL);
        repoHeader.setPadding(dp(14), dp(10), dp(14), dp(10));
        repoHeader.setBackground(topRoundedRect(colors.subtle, dp(8)));
        TextView rhText = new TextView(this);
        rhText.setText("Connected Sessions · " + all.size() + " of " + AccountStore.MAX_SLOTS + " slots");
        rhText.setTextColor(colors.textSecondary);
        rhText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        rhText.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        repoHeader.addView(rhText);
        repoBox.addView(repoHeader, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ));

        View topDiv = new View(this);
        topDiv.setBackgroundColor(colors.border);
        repoBox.addView(topDiv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
        ));

        for (int i = 0; i < filtered.size(); i++) {
            final AccountModel acc = filtered.get(i);
            repoBox.addView(buildAccountSwipeRow(acc));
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
            none.setPadding(dp(16), dp(24), dp(16), dp(24));
            repoBox.addView(none);
        }

        // Always show prominent "+" bar directly below saved accounts
        LinearLayout addBar = new LinearLayout(this);
        addBar.setOrientation(LinearLayout.HORIZONTAL);
        addBar.setGravity(Gravity.CENTER);
        addBar.setPadding(dp(14), dp(14), dp(14), dp(14));
        GradientDrawable dashed = new GradientDrawable();
        dashed.setColor(colors.subtle);
        dashed.setCornerRadius(dp(8));
        dashed.setStroke(dp(1), colors.border, dp(6), dp(4));
        addBar.setBackground(dashed);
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
        addBarLabel.setText(all.size() >= AccountStore.MAX_SLOTS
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

        addFooterNote();

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                String next = s.toString();
                if (!next.equals(searchQuery)) {
                    searchQuery = next;
                    renderAccounts();
                }
            }
        });
    }

    private View buildAccountSwipeRow(final AccountModel acc) {
        FrameLayout wrapper = new FrameLayout(this);
        wrapper.setBackgroundColor(colors.statusRed);

        // Red swipe-reveal background
        TextView deleteHint = new TextView(this);
        deleteHint.setText("Log out  🗑");
        deleteHint.setTextColor(Color.WHITE);
        deleteHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        deleteHint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        deleteHint.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
        deleteHint.setPadding(0, 0, dp(20), 0);
        wrapper.addView(deleteHint, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
        ));

        // Foreground GitHub-style horizontal bar
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(13), dp(10), dp(13));
        row.setBackgroundColor(colors.canvas);

        // Status indicator dot
        View dot = new View(this);
        dot.setBackground(circle(acc.linked ? colors.accentGreenDot : colors.statusAmber));
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(dp(9), dp(9));
        dotLp.rightMargin = dp(10);
        row.addView(dot, dotLp);

        // Monogram avatar
        TextView avatar = new TextView(this);
        avatar.setText(getInitials(acc.getDisplayName()));
        avatar.setTextColor(colors.textPrimary);
        avatar.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        avatar.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        avatar.setGravity(Gravity.CENTER);
        avatar.setBackground(roundRect(colors.subtle, dp(99), colors.border, dp(1)));
        row.addView(avatar, new LinearLayout.LayoutParams(dp(36), dp(36)));

        // Text metadata
        LinearLayout meta = new LinearLayout(this);
        meta.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams metaLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        metaLp.leftMargin = dp(12);
        metaLp.rightMargin = dp(8);
        row.addView(meta, metaLp);

        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        meta.addView(titleLine);

        TextView nameTv = new TextView(this);
        nameTv.setText(acc.getDisplayName());
        nameTv.setTextColor(colors.accentBlue);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        nameTv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        nameTv.setSingleLine(true);
        nameTv.setEllipsize(TextUtils.TruncateAt.END);
        titleLine.addView(nameTv);

        if (acc.label != null && !acc.label.trim().isEmpty() && !acc.label.equals(acc.name)) {
            TextView tag = new TextView(this);
            tag.setText(acc.label);
            tag.setTextColor(colors.textSecondary);
            tag.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            tag.setPadding(dp(6), dp(1), dp(6), dp(1));
            tag.setBackground(roundRect(colors.subtle, dp(99), colors.border, dp(1)));
            LinearLayout.LayoutParams tagLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            tagLp.leftMargin = dp(7);
            titleLine.addView(tag, tagLp);
        }

        CharSequence relTime = DateUtils.getRelativeTimeSpanString(
                acc.lastActiveMs, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
        );
        String sub = (acc.linked ? "Active" : "Tap to link QR")
                + " · " + relTime
                + " · Slot " + (acc.slot + 1);
        TextView subTv = new TextView(this);
        subTv.setText(sub);
        subTv.setTextColor(acc.linked ? colors.textSecondary : colors.statusAmber);
        subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        subTv.setSingleLine(true);
        subTv.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(2);
        meta.addView(subTv, subLp);

        // Delete/Logout button
        TextView delBtn = makeIconButton("✕");
        delBtn.setTextColor(colors.textSecondary);
        delBtn.setContentDescription("Log out and remove account");
        delBtn.setOnClickListener(v -> confirmDelete(acc));
        row.addView(delBtn);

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
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = event.getRawX() - downX[0];
                    float dy = event.getRawY() - downY[0];
                    if (!swiping[0] && Math.abs(dx) > dp(12) && Math.abs(dx) > Math.abs(dy)) {
                        swiping[0] = true;
                        v.getParent().requestDisallowInterceptTouchEvent(true);
                    }
                    if (swiping[0] && dx < 0) {
                        v.setTranslationX(Math.max(dx, -dp(130)));
                        return true;
                    }
                    break;
                }
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL: {
                    float tx = v.getTranslationX();
                    v.animate().translationX(0f).setDuration(180).start();
                    if (swiping[0]) {
                        if (tx <= -dp(84)) {
                            confirmDelete(acc);
                        }
                        swiping[0] = false;
                        return true;
                    }
                    if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                        openSession(acc);
                    }
                    return true;
                }
            }
            return false;
        });

        wrapper.addView(row, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ));
        return wrapper;
    }

    private void promptAddAccount() {
        final int freeSlot = store.findNextFreeSlot();
        if (freeSlot < 0) {
            Toast.makeText(this, "Maximum of " + AccountStore.MAX_SLOTS
                    + " accounts reached. Log out one to add another.", Toast.LENGTH_LONG).show();
            return;
        }

        final EditText input = new EditText(this);
        input.setHint("e.g., Personal, Work, Support");
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setPadding(dp(18), dp(14), dp(18), dp(14));

        new AlertDialog.Builder(this)
                .setTitle("Link WhatsApp Account")
                .setMessage("Enter a name for this account (opens an isolated WhatsApp Web QR code session):")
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
    }

    private void confirmDelete(final AccountModel acc) {
        new AlertDialog.Builder(this)
                .setTitle("Log Out & Remove Account")
                .setMessage("Remove \"" + acc.getDisplayName() + "\" and wipe its isolated session data from this device?")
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

    private void addFooterNote() {
        TextView foot = new TextView(this);
        foot.setText("Isolated local WebView processes · Zero servers · 100% open-source");
        foot.setTextColor(colors.textMuted);
        foot.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        foot.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        );
        lp.topMargin = dp(20);
        listContent.addView(foot, lp);
    }

    private TextView makeIconButton(String glyph) {
        TextView btn = new TextView(this);
        btn.setText(glyph);
        btn.setTextColor(colors.textSecondary);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        btn.setGravity(Gravity.CENTER);
        btn.setBackground(roundRect(Color.TRANSPARENT, dp(6), Color.TRANSPARENT, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
        btn.setLayoutParams(lp);
        return btn;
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

package com.whatshub.app;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Smooth animated splash intro featuring the black WhatsHub logo with soft radial
 * emerald glow, dual pulsing rings, crisp typography, and progress sweep.
 */
public class SplashActivity extends Activity {

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        root.addView(center, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        ));

        // Logo container with subtle radial glow & pulsing rings
        int boxPx = dp(176);
        FrameLayout logoFrame = new FrameLayout(this);
        LinearLayout.LayoutParams logoFrameLp = new LinearLayout.LayoutParams(boxPx, boxPx);
        logoFrameLp.bottomMargin = dp(20);
        center.addView(logoFrame, logoFrameLp);

        View glow = new View(this);
        GradientDrawable glowBg = new GradientDrawable();
        glowBg.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glowBg.setGradientRadius(dp(90));
        glowBg.setColors(new int[]{Color.parseColor("#332DA44E"), Color.parseColor("#00000000")});
        glow.setBackground(glowBg);
        glow.setAlpha(0f);
        logoFrame.addView(glow, new FrameLayout.LayoutParams(dp(176), dp(176), Gravity.CENTER));

        View outerRing = createRingView(Color.parseColor("#3FB950"), 1.5f);
        logoFrame.addView(outerRing, new FrameLayout.LayoutParams(dp(152), dp(152), Gravity.CENTER));

        View innerRing = createRingView(Color.parseColor("#2DA44E"), 1.5f);
        logoFrame.addView(innerRing, new FrameLayout.LayoutParams(dp(134), dp(134), Gravity.CENTER));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.whatshub_logo_black);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setAlpha(0f);
        logo.setScaleX(0.72f);
        logo.setScaleY(0.72f);
        logoFrame.addView(logo, new FrameLayout.LayoutParams(dp(124), dp(124), Gravity.CENTER));

        // App Title
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(Color.parseColor("#E6EDF3"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(-0.025f);
        title.setAlpha(0f);
        title.setTranslationY(dp(14));
        center.addView(title);

        // Tagline
        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.app_tagline);
        subtitle.setTextColor(Color.parseColor("#8B949E"));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        subtitle.setAlpha(0f);
        subtitle.setTranslationY(dp(10));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(6);
        subLp.bottomMargin = dp(26);
        center.addView(subtitle, subLp);

        // Smooth progress bar track
        int trackW = dp(158);
        int trackH = dp(4);
        FrameLayout track = new FrameLayout(this);
        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(Color.parseColor("#21262D"));
        trackBg.setCornerRadius(trackH);
        track.setBackground(trackBg);
        track.setAlpha(0f);
        center.addView(track, new LinearLayout.LayoutParams(trackW, trackH));

        View bar = new View(this);
        GradientDrawable barBg = new GradientDrawable();
        barBg.setColor(Color.parseColor("#3FB950"));
        barBg.setCornerRadius(trackH);
        bar.setBackground(barBg);
        track.addView(bar, new FrameLayout.LayoutParams(0, trackH));

        // Subtle footer badge
        TextView footer = new TextView(this);
        footer.setText("v1.1 · Open Source");
        footer.setTextColor(Color.parseColor("#484F58"));
        footer.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        footer.setAlpha(0f);
        FrameLayout.LayoutParams footLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL
        );
        footLp.bottomMargin = dp(32);
        root.addView(footer, footLp);

        setContentView(root);

        // Animate entrance
        AnimatorSet logoSet = new AnimatorSet();
        logoSet.playTogether(
                ObjectAnimator.ofFloat(logo, View.ALPHA, 0f, 1f).setDuration(460),
                ObjectAnimator.ofFloat(logo, View.SCALE_X, 0.72f, 1f).setDuration(640),
                ObjectAnimator.ofFloat(logo, View.SCALE_Y, 0.72f, 1f).setDuration(640)
        );
        logoSet.setInterpolator(new OvershootInterpolator(1.18f));
        logoSet.start();

        glow.animate().alpha(1f).setStartDelay(180).setDuration(650).start();
        startPulse(outerRing, 120);
        startPulse(innerRing, 600);

        PathInterpolator easeOut = new PathInterpolator(0.22f, 1f, 0.36f, 1f);
        title.animate().alpha(1f).translationY(0f).setStartDelay(180).setDuration(460).setInterpolator(easeOut).start();
        subtitle.animate().alpha(1f).translationY(0f).setStartDelay(300).setDuration(440).setInterpolator(easeOut).start();
        track.animate().alpha(1f).setStartDelay(360).setDuration(280).start();
        footer.animate().alpha(1f).setStartDelay(420).setDuration(400).start();

        ValueAnimator progress = ValueAnimator.ofInt(0, trackW);
        progress.setStartDelay(380);
        progress.setDuration(1050);
        progress.setInterpolator(new DecelerateInterpolator(1.6f));
        progress.addUpdateListener(anim -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
            lp.width = (int) anim.getAnimatedValue();
            bar.setLayoutParams(lp);
        });
        progress.start();

        handler.postDelayed(() -> {
            Intent intent = new Intent(SplashActivity.this, MainActivity.class);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, 1580);
    }

    private View createRingView(int strokeColor, float strokeDp) {
        View v = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Color.TRANSPARENT);
        d.setStroke(Math.max(1, Math.round(strokeDp * getResources().getDisplayMetrics().density)), strokeColor);
        v.setBackground(d);
        v.setAlpha(0f);
        return v;
    }

    private void startPulse(View view, long delayMs) {
        ObjectAnimator sx = ObjectAnimator.ofFloat(view, View.SCALE_X, 0.86f, 1.24f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.86f, 1.24f);
        ObjectAnimator al = ObjectAnimator.ofFloat(view, View.ALPHA, 0.48f, 0f);
        sx.setRepeatCount(ValueAnimator.INFINITE);
        sy.setRepeatCount(ValueAnimator.INFINITE);
        al.setRepeatCount(ValueAnimator.INFINITE);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(sx, sy, al);
        set.setDuration(1450);
        set.setStartDelay(delayMs);
        set.start();
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        ));
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}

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
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Animated intro splash screen featuring the black WhatsHub logo with pulsing rings,
 * smooth scale/fade entrance, and green progress sweep before launching MainActivity.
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
        FrameLayout.LayoutParams centerLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
        );
        root.addView(center, centerLp);

        // Logo container with pulsing outer rings
        int boxPx = dp(164);
        FrameLayout logoFrame = new FrameLayout(this);
        LinearLayout.LayoutParams logoFrameLp = new LinearLayout.LayoutParams(boxPx, boxPx);
        logoFrameLp.bottomMargin = dp(20);
        center.addView(logoFrame, logoFrameLp);

        View outerRing = createRingView(Color.parseColor("#3FB950"), 2);
        FrameLayout.LayoutParams outerLp = new FrameLayout.LayoutParams(dp(152), dp(152), Gravity.CENTER);
        logoFrame.addView(outerRing, outerLp);

        View innerRing = createRingView(Color.parseColor("#2DA44E"), 2);
        FrameLayout.LayoutParams innerLp = new FrameLayout.LayoutParams(dp(136), dp(136), Gravity.CENTER);
        logoFrame.addView(innerRing, innerLp);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.whatshub_logo_black);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setAlpha(0f);
        logo.setScaleX(0.68f);
        logo.setScaleY(0.68f);
        FrameLayout.LayoutParams logoLp = new FrameLayout.LayoutParams(dp(124), dp(124), Gravity.CENTER);
        logoFrame.addView(logo, logoLp);

        // App Title
        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(Color.parseColor("#E6EDF3"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(-0.02f);
        title.setAlpha(0f);
        title.setTranslationY(dp(14));
        center.addView(title);

        // Tagline
        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.app_tagline);
        subtitle.setTextColor(Color.parseColor("#8B949E"));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        subtitle.setAlpha(0f);
        subtitle.setTranslationY(dp(10));
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = dp(6);
        subLp.bottomMargin = dp(28);
        center.addView(subtitle, subLp);

        // Progress bar track
        int trackW = dp(156);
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

        setContentView(root);

        // Animate logo pop-in
        AnimatorSet logoSet = new AnimatorSet();
        logoSet.playTogether(
                ObjectAnimator.ofFloat(logo, View.ALPHA, 0f, 1f).setDuration(500),
                ObjectAnimator.ofFloat(logo, View.SCALE_X, 0.68f, 1f).setDuration(680),
                ObjectAnimator.ofFloat(logo, View.SCALE_Y, 0.68f, 1f).setDuration(680)
        );
        logoSet.setInterpolator(new OvershootInterpolator(1.25f));
        logoSet.start();

        // Pulse rings
        startPulse(outerRing, 0);
        startPulse(innerRing, 480);

        // Fade up title + subtitle + progress sweep
        title.animate().alpha(1f).translationY(0f).setStartDelay(220).setDuration(440).start();
        subtitle.animate().alpha(1f).translationY(0f).setStartDelay(360).setDuration(440).start();
        track.animate().alpha(1f).setStartDelay(420).setDuration(300).start();

        ValueAnimator progress = ValueAnimator.ofInt(0, trackW);
        progress.setStartDelay(440);
        progress.setDuration(1150);
        progress.setInterpolator(new AccelerateDecelerateInterpolator());
        progress.addUpdateListener(anim -> {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
            lp.width = (int) anim.getAnimatedValue();
            bar.setLayoutParams(lp);
        });
        progress.start();

        // Navigate smoothly to Home Screen
        handler.postDelayed(() -> {
            Intent intent = new Intent(SplashActivity.this, MainActivity.class);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, 1750);
    }

    private View createRingView(int strokeColor, int strokeDp) {
        View v = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(Color.TRANSPARENT);
        d.setStroke(dp(strokeDp), strokeColor);
        v.setBackground(d);
        v.setAlpha(0f);
        return v;
    }

    private void startPulse(View view, long delayMs) {
        ObjectAnimator sx = ObjectAnimator.ofFloat(view, View.SCALE_X, 0.85f, 1.24f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(view, View.SCALE_Y, 0.85f, 1.24f);
        ObjectAnimator al = ObjectAnimator.ofFloat(view, View.ALPHA, 0.52f, 0f);
        sx.setRepeatCount(ValueAnimator.INFINITE);
        sy.setRepeatCount(ValueAnimator.INFINITE);
        al.setRepeatCount(ValueAnimator.INFINITE);
        AnimatorSet set = new AnimatorSet();
        set.playTogether(sx, sy, al);
        set.setDuration(1400);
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

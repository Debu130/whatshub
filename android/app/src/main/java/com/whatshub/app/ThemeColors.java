package com.whatshub.app;

import android.graphics.Color;

/**
 * GitHub-inspired Dark and Light design tokens shared across all Android views.
 */
public class ThemeColors {
    public final int canvas;
    public final int subtle;
    public final int hover;
    public final int border;
    public final int borderMuted;
    public final int textPrimary;
    public final int textSecondary;
    public final int textMuted;
    public final int accentBlue;
    public final int accentGreen;
    public final int accentGreenDot;
    public final int accentGreenSoft;
    public final int statusAmber;
    public final int statusRed;
    public final int statusRedSoft;
    public final boolean isDark;

    private ThemeColors(boolean isDark) {
        this.isDark = isDark;
        if (isDark) {
            canvas = Color.parseColor("#0D1117");
            subtle = Color.parseColor("#161B22");
            hover = Color.parseColor("#1F242C");
            border = Color.parseColor("#30363D");
            borderMuted = Color.parseColor("#21262D");
            textPrimary = Color.parseColor("#E6EDF3");
            textSecondary = Color.parseColor("#8B949E");
            textMuted = Color.parseColor("#6E7681");
            accentBlue = Color.parseColor("#58A6FF");
            accentGreen = Color.parseColor("#238636");
            accentGreenDot = Color.parseColor("#3FB950");
            accentGreenSoft = Color.parseColor("#1A2DA44E");
            statusAmber = Color.parseColor("#D29922");
            statusRed = Color.parseColor("#F85149");
            statusRedSoft = Color.parseColor("#28F85149");
        } else {
            canvas = Color.parseColor("#FFFFFF");
            subtle = Color.parseColor("#F6F8FA");
            hover = Color.parseColor("#F3F4F6");
            border = Color.parseColor("#D0D7DE");
            borderMuted = Color.parseColor("#E5E9ED");
            textPrimary = Color.parseColor("#1F2328");
            textSecondary = Color.parseColor("#59636E");
            textMuted = Color.parseColor("#818B98");
            accentBlue = Color.parseColor("#0969DA");
            accentGreen = Color.parseColor("#1F883D");
            accentGreenDot = Color.parseColor("#1A7F37");
            accentGreenSoft = Color.parseColor("#1A1A7F37");
            statusAmber = Color.parseColor("#9A6700");
            statusRed = Color.parseColor("#CF222E");
            statusRedSoft = Color.parseColor("#1ACF222E");
        }
    }

    public static ThemeColors of(boolean isDark) {
        return new ThemeColors(isDark);
    }
}

package com.snitunnel.app;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;

/** Palette + light/dark resolution used by every phone screen. */
final class Theme {
    static final String[] PALETTES = {"SNI", "Aurora", "Ember", "Graphite", "Orchid", "Paper", "Matcha"};
    private static final int[] DARK_ACCENTS = {
            0xff79cec5, 0xff6aa9ff, 0xffff8a5b, 0xffaab6c2, 0xffc08cff, 0xff5fbfa8, 0xff8ccb6a
    };
    private static final int[] LIGHT_ACCENTS = {
            0xff147d75, 0xff2a5fa8, 0xffa84520, 0xff4a5966, 0xff7138ad, 0xff2f7d6c, 0xff3f7a2e
    };

    final boolean dark;
    final int bg, panel, card, elevated, border, text, muted, accent, accentSoft, onAccent;
    final int positive, warning, danger, track, thumb;

    private Theme(boolean dark, int accent, int panel, int bg, int text, int muted, int border) {
        this.dark = dark;
        this.bg = bg;
        this.panel = panel;
        this.card = panel;
        this.elevated = dark ? lighten(panel, 0x0a) : lighten(panel, 0x04);
        this.border = border;
        this.text = text;
        this.muted = muted;
        this.accent = accent;
        this.accentSoft = dark ? withAlpha(accent, 0x33) : withAlpha(accent, 0x18);
        this.onAccent = dark ? 0xff0c121a : 0xffffffff;
        this.positive = dark ? 0xff6fd39b : 0xff227a4b;
        this.warning = dark ? 0xfff0b266 : 0xff9a5a06;
        this.danger = dark ? 0xfff07a7a : 0xffa32626;
        this.track = dark ? 0xff2c3c48 : 0xffd3dee6;
        this.thumb = accent;
    }

    /** Palette swatch color shown in the Themes list. */
    static int preview(String palette) {
        int index = Math.max(0, java.util.Arrays.asList(PALETTES).indexOf(palette));
        return DARK_ACCENTS[index];
    }

    static Theme current(Context context, AppSettings settings) {
        String choice = settings.theme();
        boolean dark = AppSettings.THEME_SYSTEM.equals(choice)
                ? (context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                != Configuration.UI_MODE_NIGHT_NO
                : AppSettings.THEME_DARK.equals(choice);
        int index = Math.max(0, java.util.Arrays.asList(PALETTES).indexOf(settings.palette()));
        int accent = dark ? DARK_ACCENTS[index] : LIGHT_ACCENTS[index];
        if (dark) {
            int panel = 0xff151f29;
            if ("Paper".equals(settings.palette())) panel = 0xff142420;
            if ("Ember".equals(settings.palette())) panel = 0xff1e1a18;
            if ("Orchid".equals(settings.palette())) panel = 0xff1b1624;
            return new Theme(true, accent, panel, 0xff0c121a, 0xffe9f0f6, 0xff9aafbe, 0xff2b3948);
        }
        return new Theme(false, accent, 0xffffffff, 0xfff3f6f9, 0xff16232d, 0xff5e7181, 0xffd3dee6);
    }

    private static int withAlpha(int color, int alpha) {
        return (alpha << 24) | (color & 0xffffff);
    }
    private static int lighten(int color, int amount) {
        int r = Math.min(255, Color.red(color) + amount);
        int g = Math.min(255, Color.green(color) + amount);
        int b = Math.min(255, Color.blue(color) + amount);
        return Color.rgb(r, g, b);
    }
}

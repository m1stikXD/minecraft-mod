package com.novavisuals;

import java.util.Properties;

/** Тема: акцентный цвет меню и HUD и прозрачность панелей. */
public final class Theme {
    public static final String[] NAMES = {"Фиолетовый", "Розовый", "Красный", "Оранжевый", "Жёлтый",
            "Зелёный", "Бирюзовый", "Голубой", "Синий", "Белый"};
    public static final int[] COLORS = {0xB070FF, 0xF472B6, 0xEF4444, 0xF59E0B, 0xFACC15,
            0x22C55E, 0x14B8A6, 0x38BDF8, 0x3B82F6, 0xF5F5F5};
    public static final String[] ALPHA_NAMES = {"100%", "75%", "50%", "30%"};
    private static final int[] ALPHAS = {0xFF, 0xC0, 0x80, 0x4D};

    public static int colorIndex = 0;
    public static int alphaIndex = 1;

    public static int accent() {
        return 0xFF000000 | COLORS[colorIndex];
    }

    /** Фон панелей HUD с учётом прозрачности. */
    public static int panel() {
        return (ALPHAS[alphaIndex] << 24) | 0x101018;
    }

    public static void setColor(int i) {
        colorIndex = Math.max(0, Math.min(COLORS.length - 1, i));
    }

    public static void cycleAlpha(int d) {
        alphaIndex = Math.floorMod(alphaIndex + d, ALPHAS.length);
    }

    public static void load(Properties p) {
        try {
            setColor(Integer.parseInt(p.getProperty("THEME_COLOR", "0")));
            alphaIndex = Math.max(0, Math.min(ALPHAS.length - 1, Integer.parseInt(p.getProperty("THEME_ALPHA", "1"))));
        } catch (NumberFormatException ignored) {
        }
        ItemLabels.load(p);
        Emotes.load(p);
        Status.load(p);
    }

    public static void save(Properties p) {
        ItemLabels.save(p);
        Emotes.save(p);
        Status.save(p);
        p.setProperty("THEME_COLOR", String.valueOf(colorIndex));
        p.setProperty("THEME_ALPHA", String.valueOf(alphaIndex));
    }
}

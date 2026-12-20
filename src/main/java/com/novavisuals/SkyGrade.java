package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Выбранный цвет неба: окрашивает туман у горизонта и верх экрана мягким градиентом (HUD не затрагивается). */
public final class SkyGrade {
    public static final String[] NAMES = {"Фиолетовый", "Розовый", "Красный", "Оранжевый", "Жёлтый",
            "Зелёный", "Бирюзовый", "Голубой", "Синий", "Белый"};
    public static final int[] COLORS = {0x8B5CF6, 0xF472B6, 0xEF4444, 0xF59E0B, 0xFACC15,
            0x22C55E, 0x14B8A6, 0x38BDF8, 0x3B82F6, 0xF5F5F5};
    public static int colorIndex = 0;

    public static void setIndex(int i) {
        colorIndex = Math.max(0, Math.min(COLORS.length - 1, i));
    }

    /** Цвет тумана (r, g, b от 0 до 1) или null, если функция выключена. */
    public static float[] fog() {
        if (!Feature.SKY_COLOR.enabled) return null;
        int c = COLORS[colorIndex];
        return new float[]{((c >> 16) & 255) / 255f, ((c >> 8) & 255) / 255f, (c & 255) / 255f};
    }

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (!Feature.SKY_COLOR.enabled || mc.level == null || mc.options.hideGui) return;
        int rgb = COLORS[colorIndex];
        int w = g.guiWidth(), h = g.guiHeight();
        int top = (0x55 << 24) | rgb, mid = (0x22 << 24) | rgb, bottom = (0x10 << 24) | rgb;
        g.fillGradient(0, 0, w, h / 2, top, mid);
        g.fillGradient(0, h / 2, w, h, mid, bottom);
    }
}

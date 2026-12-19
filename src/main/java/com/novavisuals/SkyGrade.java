package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** Цветокоррекция «как в GTA»: градиент поверх мира, HUD остаётся чистым. */
public final class SkyGrade {
    /** Цвет тумана у горизонта для текущего пресета или null. */
    public static float[] fog() {
        if (Feature.SKY_SUNSET.enabled) return new float[]{1.00f, 0.55f, 0.35f};
        if (Feature.SKY_DAY.enabled) return new float[]{0.50f, 0.75f, 1.00f};
        if (Feature.SKY_NEON.enabled) return new float[]{0.70f, 0.20f, 0.90f};
        return null;
    }

    public static void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.options.hideGui) return;
        int w = g.guiWidth(), h = g.guiHeight();
        int top, mid, bottom;
        if (Feature.SKY_SUNSET.enabled) {
            top = 0x66FF8A3D; mid = 0x2AFF5A7A; bottom = 0x38401A6B;
        } else if (Feature.SKY_DAY.enabled) {
            top = 0x4430A8FF; mid = 0x167FD8FF; bottom = 0x1AFFD9A0;
        } else if (Feature.SKY_NEON.enabled) {
            top = 0x558A2BE2; mid = 0x33FF2BD6; bottom = 0x3300E5FF;
        } else {
            return;
        }
        g.fillGradient(0, 0, w, h / 2, top, mid);
        g.fillGradient(0, h / 2, w, h, mid, bottom);
    }
}

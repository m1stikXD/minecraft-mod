package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.EntityHitResult;

/** Свой прицел. Рисуется вместо стандартного, когда включён «Свой прицел». */
public final class Crosshair {
    private static boolean firstPerson() {
        return Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    public static boolean replaces() {
        return Feature.CROSS_CUSTOM.enabled || (Feature.CROSS_THIRD.enabled && !firstPerson());
    }

    public static void draw(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || (!firstPerson() && !Feature.CROSS_THIRD.enabled)) return;
        int cx = w / 2, cy = h / 2;
        int color = Theme.accent();
        if (Feature.CROSS_TARGET.enabled && mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity) color = 0xFFFF4040;
        int gap = 3;
        if (Feature.CROSS_DYNAMIC.enabled) {
            double speed = mc.player.getDeltaMovement().horizontalDistance();
            gap += Math.min(6, (int) (speed * 14)) + (mc.player.onGround() ? 0 : 3);
        }
        int len = 5;
        if (Feature.CROSS_DOT.enabled) {
            if (Feature.CROSS_OUTLINE.enabled) g.fill(cx - 2, cy - 2, cx + 2, cy + 2, 0xCC000000);
            g.fill(cx - 1, cy - 1, cx + 1, cy + 1, color);
        } else {
            line(g, cx - gap - len, cy - 1, cx - gap, cy + 1, color);
            line(g, cx + gap, cy - 1, cx + gap + len, cy + 1, color);
            line(g, cx - 1, cy - gap - len, cx + 1, cy - gap, color);
            line(g, cx - 1, cy + gap, cx + 1, cy + gap + len, color);
        }
        if (Feature.CROSS_COOLDOWN.enabled) {
            float k = Math.max(0f, Math.min(1f, mc.player.getAttackStrengthScale(0f)));
            if (k < 1f) {
                int y = cy + gap + len + 6;
                g.fill(cx - 9, y - 1, cx + 9, y + 2, 0xAA000000);
                g.fill(cx - 8, y, cx - 8 + (int) (16 * k), y + 1, color);
            }
        }
    }

    private static void line(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        if (Feature.CROSS_OUTLINE.enabled) g.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, 0xCC000000);
        g.fill(x1, y1, x2, y2, color);
    }
}

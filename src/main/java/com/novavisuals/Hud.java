package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;

public final class Hud {
    private static final int PANEL = 0x90101018;
    private static final int ACCENT = 0xFFB070FF;
    private static final EquipmentSlot[] ARMOR = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    public static void render(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        int y = 4;
        if (Feature.INFO_HUD.enabled) {
            String text = "FPS " + mc.getFps() + "  XYZ " + mc.player.getBlockX() + " "
                    + mc.player.getBlockY() + " " + mc.player.getBlockZ();
            panel(g, 4, y, mc.font.width(text) + 10, 15);
            g.drawString(mc.font, text, 10, y + 4, 0xFFFFFFFF);
            y += 19;
        }

        if (Feature.EFFECTS_HUD.enabled) {
            for (MobEffectInstance effect : mc.player.getActiveEffects()) {
                int seconds = effect.getDuration() / 20;
                String time = effect.isInfiniteDuration() ? "∞"
                        : String.format("%d:%02d", seconds / 60, seconds % 60);
                String text = effect.getEffect().value().getDisplayName().getString()
                        + " " + (effect.getAmplifier() + 1) + "  " + time;
                panel(g, 4, y, mc.font.width(text) + 10, 15);
                g.drawString(mc.font, text, 10, y + 4, 0xFFFFFFFF);
                y += 17;
            }
        }

        if (Feature.HOTBAR_TARGET.enabled && mc.hitResult instanceof EntityHitResult th
                && th.getEntity() instanceof LivingEntity victim && !victim.isInvisible()) {
            String text = victim.getName().getString() + "  "
                    + String.format("%.1f", victim.getHealth()) + " HP";
            int w = mc.font.width(text) + 10;
            int x = width / 2 - w / 2;
            int by = height - 62;
            panel(g, x, by, w, 15);
            g.drawString(mc.font, text, x + 6, by + 4, 0xFFFFFFFF);
        }

        if (Feature.ARMOR_HUD.enabled) {
            int armorY = height - 90;
            for (EquipmentSlot slot : ARMOR) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                if (stack.isEmpty()) continue;
                panel(g, 4, armorY, 52, 18);
                g.renderItem(stack, 8, armorY + 1);
                if (stack.isDamageableItem()) {
                    int left = 100 * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
                    g.drawString(mc.font, left + "%", 28, armorY + 5, 0xFF000000 | stack.getBarColor());
                }
                armorY += 20;
            }
        }

        if (Feature.TARGET_HUD.enabled && mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity target && !target.isInvisible()) {
            int x = width / 2 + 12;
            int ty = height / 2 + 12;
            float ratio = Math.max(0, Math.min(1, target.getHealth() / target.getMaxHealth()));
            panel(g, x, ty, 120, 32);
            g.drawString(mc.font, mc.font.plainSubstrByWidth(target.getName().getString(), 108), x + 6, ty + 5, 0xFFFFFFFF);
            g.drawString(mc.font, String.format("%.1f HP", target.getHealth()), x + 6, ty + 16, 0xFFBBBBBB);
            g.fill(x + 6, ty + 27, x + 114, ty + 29, 0xFF333340);
            g.fill(x + 6, ty + 27, x + 6 + (int) (108 * ratio), ty + 29, ACCENT);
        }
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + 2, y + h, ACCENT);
    }
}

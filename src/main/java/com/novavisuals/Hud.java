package com.novavisuals;

import com.novavisuals.HudLayout.Elem;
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

    private static String infoText(Minecraft mc) {
        return "FPS " + mc.getFps() + "  XYZ " + mc.player.getBlockX() + " "
                + mc.player.getBlockY() + " " + mc.player.getBlockZ();
    }

    private static String effectText(MobEffectInstance effect) {
        int seconds = effect.getDuration() / 20;
        String time = effect.isInfiniteDuration() ? "∞" : String.format("%d:%02d", seconds / 60, seconds % 60);
        return effect.getEffect().value().getDisplayName().getString()
                + " " + (effect.getAmplifier() + 1) + "  " + time;
    }

    private static String watermarkText(Minecraft mc) {
        String server = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Одиночная игра";
        int ping = 0;
        if (mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = info.getLatency();
        }
        return "NOVA  |  " + mc.player.getName().getString() + "  |  " + server
                + (mc.getCurrentServer() != null ? "  |  " + ping + " мс" : "") + "  |  " + mc.getFps() + " FPS";
    }

    /** Стандартное положение и размер элемента: {x, y, w, h}. Нужно и для рисования, и для редактора. */
    public static int[] box(Elem e, Minecraft mc, int width, int height) {
        var font = mc.font;
        switch (e) {
            case INFO:
                return new int[]{4, 4, font.width(infoText(mc)) + 10, 15};
            case EFFECTS: {
                int n = 0, w = 100;
                for (MobEffectInstance eff : mc.player.getActiveEffects()) {
                    n++;
                    w = Math.max(w, font.width(effectText(eff)) + 10);
                }
                return new int[]{4, 23, w, Math.max(15, n * 17 - 2)};
            }
            case TARGET_NAME:
                return new int[]{width / 2 - 45, height - 62, 100, 15};
            case ARMOR: {
                int n = 0;
                for (EquipmentSlot s : ARMOR) if (!mc.player.getItemBySlot(s).isEmpty()) n++;
                return new int[]{4, height - 90, 52, Math.max(18, n * 20 - 2)};
            }
            case TARGET:
                return new int[]{width / 2 + 12, height / 2 + 12, 120, 32};
            default: {
                int w = font.width(watermarkText(mc)) + 14;
                return new int[]{width / 2 - 90, 4, w, 16};
            }
        }
    }

    public static void render(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;

        if (Feature.WATERMARK.enabled) {
            int[] b = box(Elem.WATERMARK, mc, width, height);
            HudLayout.begin(g, Elem.WATERMARK, b[0], b[1]);
            MenuScreen.roundRect(g, b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, 6, 0xAAB070FF);
            MenuScreen.roundRect(g, b[0], b[1], b[2], b[3], 5, 0xE0101018);
            g.drawString(mc.font, watermarkText(mc), b[0] + 7, b[1] + 4, 0xFFFFFFFF);
            HudLayout.end(g);
        }

        if (Feature.INFO_HUD.enabled) {
            int[] b = box(Elem.INFO, mc, width, height);
            HudLayout.begin(g, Elem.INFO, b[0], b[1]);
            panel(g, b[0], b[1], b[2], b[3]);
            g.drawString(mc.font, infoText(mc), b[0] + 6, b[1] + 4, 0xFFFFFFFF);
            HudLayout.end(g);
        }

        if (Feature.EFFECTS_HUD.enabled) {
            int[] b = box(Elem.EFFECTS, mc, width, height);
            HudLayout.begin(g, Elem.EFFECTS, b[0], b[1]);
            int y = b[1];
            for (MobEffectInstance effect : mc.player.getActiveEffects()) {
                String text = effectText(effect);
                panel(g, b[0], y, mc.font.width(text) + 10, 15);
                g.drawString(mc.font, text, b[0] + 6, y + 4, 0xFFFFFFFF);
                y += 17;
            }
            HudLayout.end(g);
        }

        if (Feature.HOTBAR_TARGET.enabled && mc.hitResult instanceof EntityHitResult th
                && th.getEntity() instanceof LivingEntity victim && !victim.isInvisible()) {
            String text = victim.getName().getString() + "  "
                    + String.format("%.1f", victim.getHealth()) + " HP";
            int[] b = box(Elem.TARGET_NAME, mc, width, height);
            HudLayout.begin(g, Elem.TARGET_NAME, b[0], b[1]);
            panel(g, b[0], b[1], mc.font.width(text) + 10, 15);
            g.drawString(mc.font, text, b[0] + 6, b[1] + 4, 0xFFFFFFFF);
            HudLayout.end(g);
        }

        if (Feature.ARMOR_HUD.enabled) {
            int[] b = box(Elem.ARMOR, mc, width, height);
            HudLayout.begin(g, Elem.ARMOR, b[0], b[1]);
            int armorY = b[1];
            for (EquipmentSlot slot : ARMOR) {
                ItemStack stack = mc.player.getItemBySlot(slot);
                if (stack.isEmpty()) continue;
                panel(g, b[0], armorY, 52, 18);
                g.renderItem(stack, b[0] + 4, armorY + 1);
                if (stack.isDamageableItem()) {
                    int left = 100 * (stack.getMaxDamage() - stack.getDamageValue()) / stack.getMaxDamage();
                    g.drawString(mc.font, left + "%", b[0] + 24, armorY + 5, 0xFF000000 | stack.getBarColor());
                }
                armorY += 20;
            }
            HudLayout.end(g);
        }

        if (Feature.TARGET_HUD.enabled && mc.hitResult instanceof EntityHitResult hit
                && hit.getEntity() instanceof LivingEntity target && !target.isInvisible()) {
            int[] b = box(Elem.TARGET, mc, width, height);
            HudLayout.begin(g, Elem.TARGET, b[0], b[1]);
            int x = b[0], ty = b[1];
            float ratio = Math.max(0, Math.min(1, target.getHealth() / target.getMaxHealth()));
            panel(g, x, ty, 120, 32);
            g.drawString(mc.font, mc.font.plainSubstrByWidth(target.getName().getString(), 108), x + 6, ty + 5, 0xFFFFFFFF);
            g.drawString(mc.font, String.format("%.1f HP", target.getHealth()), x + 6, ty + 16, 0xFFBBBBBB);
            g.fill(x + 6, ty + 27, x + 114, ty + 29, 0xFF333340);
            g.fill(x + 6, ty + 27, x + 6 + (int) (108 * ratio), ty + 29, ACCENT);
            HudLayout.end(g);
        }
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, PANEL);
        g.fill(x, y, x + 2, y + h, ACCENT);
    }
}

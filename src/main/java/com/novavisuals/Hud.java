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

    private static final java.time.format.DateTimeFormatter CLOCK = java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss");

    public static java.util.List<String> statsLines(Minecraft mc) {
        java.util.List<String> l = new java.util.ArrayList<>();
        if (mc.player == null) return l;
        if (Feature.INFO_CLOCK.enabled) l.add("Время " + java.time.LocalTime.now().format(CLOCK));
        if (Feature.INFO_DIRECTION.enabled) {
            String d = switch (mc.player.getDirection()) {
                case NORTH -> "Север";
                case SOUTH -> "Юг";
                case WEST -> "Запад";
                case EAST -> "Восток";
                default -> "";
            };
            l.add("Смотришь: " + d);
        }
        if (Feature.FRIENDS_HUD.enabled && !Status.quiet()) {
            var fr = Friends.onlineFriendsColored(mc);
            if (!fr.isEmpty()) l.add("Друзья (" + fr.size() + "): " + String.join(", ", fr.subList(0, Math.min(5, fr.size()))) + (fr.size() > 5 ? "…" : ""));
        }
        if (Feature.INFO_MUSIC.enabled && !Status.quiet()) {
            if (MusicPlayer.playing && !MusicPlayer.paused && !MusicPlayer.current().isEmpty()) l.add("Играет: " + MusicPlayer.current());
            else if (Spotify.connected && Spotify.isPlaying && !Spotify.title.isEmpty()) l.add("Spotify: " + Spotify.title);
        }
        double reach = mc.player.entityInteractionRange();
        if (Feature.INFO_REACH.enabled) l.add(String.format("Дальность атаки: %.1f", reach));
        if (Feature.INFO_TARGET_DIST.enabled) {
            double d = targetDistance(mc);
            if (d >= 0) l.add(String.format("До цели: %s%.1f", d <= reach ? "§a" : "§c", d));
        }
        if (Feature.INFO_TOTEMS.enabled || Feature.INFO_POTIONS.enabled) {
            int totems = 0, potions = 0, splash = 0;
            var inv = mc.player.getInventory();
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING)) totems += st.getCount();
                else if (st.is(net.minecraft.world.item.Items.POTION)) potions += st.getCount();
                else if (st.is(net.minecraft.world.item.Items.SPLASH_POTION)) splash += st.getCount();
            }
            if (Feature.INFO_TOTEMS.enabled) l.add("Тотемы: " + totems);
            if (Feature.INFO_POTIONS.enabled) l.add("Зелья: " + potions + " / взрывные: " + splash);
        }
        return l;
    }

    /** Расстояние от глаз до ближайшего существа на линии взгляда (до 12 блоков, без стен между) или -1. */
    private static double targetDistance(Minecraft mc) {
        var p = mc.player;
        var eye = p.getEyePosition();
        var end = eye.add(p.getViewVector(1.0f).scale(12));
        double wall = mc.level.clip(new net.minecraft.world.level.ClipContext(eye, end,
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, p))
                .getLocation().distanceTo(eye);
        double best = Double.MAX_VALUE;
        for (var e : mc.level.entitiesForRendering()) {
            if (e == p || !(e instanceof net.minecraft.world.entity.LivingEntity) || e.isSpectator()) continue;
            var hit = e.getBoundingBox().inflate(e.getPickRadius() + 0.05).clip(eye, end);
            if (hit.isPresent()) best = Math.min(best, hit.get().distanceTo(eye));
        }
        return best <= wall + 0.01 && best < Double.MAX_VALUE ? best : -1;
    }

    private static String watermarkText(Minecraft mc) {
        String server = mc.getCurrentServer() != null ? mc.getCurrentServer().ip : "Одиночная игра";
        int ping = 0;
        if (mc.getConnection() != null) {
            var info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = info.getLatency();
        }
        return Status.current.code + "●§r  NOVA  |  " + mc.player.getName().getString() + "  |  " + server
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
            case STATS: {
                int w = 60;
                var lines = statsLines(mc);
                for (String t : lines) w = Math.max(w, font.width(t) + 12);
                return new int[]{4, height / 2 - 20, w, Math.max(14, lines.size() * 11 + 4)};
            }
            default: {
                int w = font.width(watermarkText(mc)) + 14;
                return new int[]{width / 2 - 90, 4, w, 16};
            }
        }
    }

    public static void render(GuiGraphics g, int width, int height) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui) return;
        if (Status.current == Status.INVISIBLE) return; // невидимка: весь HUD мода спрятан

        Friends.tick(mc);
        if (Feature.ITEM_LABELS.enabled) ItemLabels.render(g, width, height);
        Trajectory.render(g, width, height);
        StorageLabels.render(g, width, height);

        if (Feature.WATERMARK.enabled) {
            int[] b = box(Elem.WATERMARK, mc, width, height);
            HudLayout.begin(g, Elem.WATERMARK, b[0], b[1]);
            MenuScreen.roundRect(g, b[0] - 1, b[1] - 1, b[2] + 2, b[3] + 2, 6, 0xAAB070FF);
            MenuScreen.roundRect(g, b[0], b[1], b[2], b[3], 5, 0xE0101018);
            g.drawString(mc.font, watermarkText(mc), b[0] + 7, b[1] + 4, 0xFFFFFFFF);
            HudLayout.end(g);
        }

        var stats = statsLines(mc);
        if (!stats.isEmpty()) {
            int[] b = box(Elem.STATS, mc, width, height);
            HudLayout.begin(g, Elem.STATS, b[0], b[1]);
            panel(g, b[0], b[1], b[2], b[3]);
            int ly = b[1] + 4;
            for (String t : stats) {
                g.drawString(mc.font, t, b[0] + 7, ly, 0xFFFFFFFF);
                ly += 11;
            }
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
            g.fill(x + 6, ty + 27, x + 6 + (int) (108 * ratio), ty + 29, Theme.accent());
            HudLayout.end(g);
        }
    }

    private static void panel(GuiGraphics g, int x, int y, int w, int h) {
        g.fill(x, y, x + w, y + h, Theme.panel());
        g.fill(x, y, x + 2, y + h, Theme.accent());
    }
}

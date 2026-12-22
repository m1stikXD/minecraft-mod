package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Траектория броска: пока предмет в руке, показывает линию полёта и точку падения. Считается по физике игры, только визуально. */
public final class Trajectory {
    private record Shot(double speed, double gravity, float pitchOffset) {
    }

    private static Shot shotFor(Minecraft mc, ItemStack s) {
        if (s.isEmpty()) return null;
        if (s.is(Items.ENDER_PEARL) || s.is(Items.SNOWBALL) || s.is(Items.EGG)) return new Shot(1.5, 0.03, 0);
        if (s.is(Items.TRIDENT)) return new Shot(2.5, 0.05, 0);
        if (s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION)) return new Shot(0.5, 0.05, -20);
        if (s.is(Items.EXPERIENCE_BOTTLE)) return new Shot(0.7, 0.07, -20);
        if (s.is(Items.BOW)) {
            if (!mc.player.isUsingItem() || mc.player.getUseItem() != s) return null;
            float f = mc.player.getTicksUsingItem() / 20.0f;
            f = (f * f + f * 2.0f) / 3.0f;
            if (f < 0.1f) return null;
            return new Shot(3.0 * Math.min(1.0f, f), 0.05, 0);
        }
        if (s.is(Items.CROSSBOW) && CrossbowItem.isCharged(s)) return new Shot(3.15, 0.05, 0);
        return null;
    }

    public static void render(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (!Feature.TRAJECTORY.enabled || mc.player == null || mc.level == null || mc.options.hideGui
                || !mc.options.getCameraType().isFirstPerson() || mc.screen != null) return;
        Shot shot = shotFor(mc, mc.player.getItemInHand(InteractionHand.MAIN_HAND));
        if (shot == null) shot = shotFor(mc, mc.player.getItemInHand(InteractionHand.OFF_HAND));
        if (shot == null) return;

        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = mc.player.getEyePosition(pt);
        Vec3 f = mc.player.getViewVector(pt).normalize();
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-6) return;
        right = right.normalize();
        Vec3 up = right.cross(f);
        double scale = (h / 2.0) / Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);

        double yaw = Math.toRadians(mc.player.getYRot()), pitch = Math.toRadians(mc.player.getXRot());
        double pitchOff = Math.toRadians(mc.player.getXRot() + shot.pitchOffset());
        Vec3 dir = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitchOff), Math.cos(yaw) * Math.cos(pitch)).normalize();
        Vec3 dm = mc.player.getDeltaMovement();
        Vec3 vel = dir.scale(shot.speed()).add(dm.x, mc.player.onGround() ? 0 : dm.y, dm.z);
        Vec3 pos = eye.subtract(0, 0.1, 0);

        int accent = Theme.accent() & 0xFFFFFF;
        Vec3 end = null;
        for (int i = 0; i < 160; i++) {
            Vec3 next = pos.add(vel);
            var hit = mc.level.clip(new ClipContext(pos, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
            boolean stop = hit.getType() != HitResult.Type.MISS;
            Vec3 to = stop ? hit.getLocation() : next;
            for (int k = 0; k < 3; k++) {
                Vec3 p = pos.lerp(to, k / 3.0);
                if (i == 0 && k == 0) continue;
                int alpha = Math.max(70, 255 - i * 3);
                dot(g, p.subtract(eye), f, right, up, scale, w, h, (alpha << 24) | accent, 1);
            }
            if (stop) {
                end = to;
                break;
            }
            pos = next;
            vel = vel.scale(0.99).add(0, -shot.gravity(), 0);
        }
        if (end != null) {
            Vec3 p = end.subtract(eye);
            dot(g, p, f, right, up, scale, w, h, 0xFFFFFFFF, 3);
            dot(g, p, f, right, up, scale, w, h, 0xFF000000 | accent, 2);
            double depth = p.dot(f);
            if (depth > 0.3) {
                int sx = (int) (w / 2.0 + p.dot(right) / depth * scale), sy = (int) (h / 2.0 - p.dot(up) / depth * scale);
                String d = String.format("%.1f м", end.distanceTo(eye));
                g.drawString(mc.font, d, sx + 7, sy - 4, 0xFFFFFFFF);
            }
        }
    }

    private static void dot(GuiGraphics g, Vec3 p, Vec3 f, Vec3 right, Vec3 up, double scale, int w, int h, int color, int r) {
        double depth = p.dot(f);
        if (depth < 0.3) return;
        int sx = (int) Math.round(w / 2.0 + p.dot(right) / depth * scale);
        int sy = (int) Math.round(h / 2.0 - p.dot(up) / depth * scale);
        if (sx < -10 || sx > w + 10 || sy < -10 || sy > h + 10) return;
        g.fill(sx - r + 1, sy - r + 1, sx + r, sy + r, color);
    }
}

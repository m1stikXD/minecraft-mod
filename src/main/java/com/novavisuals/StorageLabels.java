package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Подписи над сундуками и шалкерами в зоне прямой видимости. Через стены не показываются. */
public final class StorageLabels {
    private record Tag(Vec3 pos, String name, double dist) {
    }

    private static List<Tag> visible = new ArrayList<>();
    private static int ticks;

    /** Раз в 4 такта пересчитывает, какие хранилища видно напрямую. */
    public static void tick(Minecraft mc) {
        if (!Feature.STORAGE_LABELS.enabled || mc.player == null || mc.level == null) {
            visible = new ArrayList<>();
            return;
        }
        if (++ticks % 4 != 0) return;
        Vec3 eye = mc.player.getEyePosition();
        List<Tag> out = new ArrayList<>();
        ChunkPos cp = mc.player.chunkPosition();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                var chunk = mc.level.getChunkSource().getChunkNow(cp.x + dx, cp.z + dz);
                if (chunk == null) continue;
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (!(be instanceof ChestBlockEntity || be instanceof EnderChestBlockEntity
                            || be instanceof ShulkerBoxBlockEntity)) continue;
                    var st = be.getBlockState();
                    if (st.hasProperty(ChestBlock.TYPE) && st.getValue(ChestBlock.TYPE) == ChestType.LEFT) continue;
                    BlockPos pos = be.getBlockPos();
                    Vec3 center = Vec3.atCenterOf(pos);
                    double d = eye.distanceTo(center);
                    if (d > 24 || !seen(mc, eye, pos, center)) continue;
                    out.add(new Tag(center.add(0, 0.75, 0), st.getBlock().getName().getString(), d));
                }
            }
        }
        out.sort((a, b) -> Double.compare(b.dist(), a.dist()));
        visible = out;
    }

    private static boolean seen(Minecraft mc, Vec3 eye, BlockPos pos, Vec3 center) {
        Vec3[] points = {center, center.add(0, 0.35, 0), center.add(0.3, 0, 0.3), center.add(-0.3, 0, -0.3)};
        for (Vec3 p : points) {
            BlockHitResult r = mc.level.clip(new ClipContext(eye, p, ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, mc.player));
            if (r.getBlockPos().equals(pos)) return true;
        }
        return false;
    }

    public static void render(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (!Feature.STORAGE_LABELS.enabled || visible.isEmpty() || mc.player == null || mc.options.hideGui
                || !mc.options.getCameraType().isFirstPerson()) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = mc.player.getEyePosition(pt);
        Vec3 f = mc.player.getViewVector(pt).normalize();
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-6) return;
        right = right.normalize();
        Vec3 up = right.cross(f);
        double scale = (h / 2.0) / Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);
        var font = mc.font;
        int col = ItemLabels.storageColor();
        for (Tag t : visible) {
            Vec3 p = t.pos().subtract(eye);
            double depth = p.dot(f);
            if (depth < 0.3) continue;
            double sx = w / 2.0 + p.dot(right) / depth * scale;
            double sy = h / 2.0 - p.dot(up) / depth * scale;
            if (sx < -100 || sx > w + 100 || sy < -50 || sy > h + 50) continue;
            String name = t.name();
            String dist = String.format("%.0f м", t.dist());
            int bw = font.width(name) + font.width(dist) + 26, bh = 18;
            float k = (float) Math.max(0.65, Math.min(1.0, 1.15 - t.dist() / 40.0));
            g.pose().pushMatrix();
            g.pose().translate((float) sx, (float) sy);
            g.pose().scale(k, k);
            int x = -bw / 2, y = -bh;
            MenuScreen.roundRect(g, x - 1, y - 1, bw + 2, bh + 2, 7, 0xFF2C2C3C);
            MenuScreen.roundRect(g, x, y, bw, bh, 6, 0xF0101016);
            g.fill(x + 3, y + 4, x + 5, y + bh - 4, col);
            g.drawString(font, name, x + 9, y + 5, col);
            g.drawString(font, dist, x + bw - 7 - font.width(dist), y + 5, 0xFFB8BEDC);
            g.pose().popMatrix();
        }
    }
}

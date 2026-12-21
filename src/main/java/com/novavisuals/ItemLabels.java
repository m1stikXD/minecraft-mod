package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/** Подписи над выброшенными предметами: название и зачарования в стиле меню мода. Только предметы в зоне прямой видимости. */
public final class ItemLabels {
    /** 0 — цвет редкости, дальше цвета палитры темы. */
    public static int colorIndex = 0;

    public static String colorName() {
        return colorIndex == 0 ? "По редкости" : Theme.NAMES[colorIndex - 1];
    }

    public static void cycle(int d) {
        colorIndex = Math.floorMod(colorIndex + d, Theme.COLORS.length + 1);
    }

    public static void load(Properties p) {
        try {
            colorIndex = Math.max(0, Math.min(Theme.COLORS.length, Integer.parseInt(p.getProperty("ITEM_LABEL_COLOR", "0"))));
        } catch (NumberFormatException ignored) {
        }
    }

    public static void save(Properties p) {
        p.setProperty("ITEM_LABEL_COLOR", String.valueOf(colorIndex));
    }

    /** Цвет подписей хранилищ: выбранный цвет или акцент темы, если выбрано «По редкости». */
    public static int storageColor() {
        return colorIndex == 0 ? Theme.accent() : 0xFF000000 | Theme.COLORS[colorIndex - 1];
    }

    private static int titleColor(ItemStack st) {
        if (colorIndex > 0) return 0xFF000000 | Theme.COLORS[colorIndex - 1];
        Integer c = st.getRarity().color().getColor();
        return 0xFF000000 | (c == null ? 0xFFFFFF : c);
    }

    private static List<String> enchants(ItemStack st) {
        List<String> out = new ArrayList<>();
        add(out, st.getEnchantments());
        ItemEnchantments stored = st.get(DataComponents.STORED_ENCHANTMENTS);
        if (stored != null) add(out, stored);
        return out;
    }

    private static void add(List<String> out, ItemEnchantments e) {
        for (var entry : e.entrySet()) {
            out.add(Enchantment.getFullname(entry.getKey(), entry.getIntValue()).getString());
        }
    }

    private record Tag(ItemEntity e, double dist) {
    }

    public static void render(GuiGraphics g, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 eye = mc.player.getEyePosition(pt);
        Vec3 f = mc.player.getViewVector(pt).normalize();
        Vec3 right = f.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1e-6) return;
        right = right.normalize();
        Vec3 up = right.cross(f);
        double scale = (h / 2.0) / Math.tan(Math.toRadians(mc.options.fov().get()) / 2.0);

        List<Tag> tags = new ArrayList<>();
        for (Entity en : mc.level.entitiesForRendering()) {
            if (!(en instanceof ItemEntity ie) || ie.getItem().isEmpty()) continue;
            double d = mc.player.distanceTo(ie);
            if (d > 16 || !mc.player.hasLineOfSight(ie)) continue;
            tags.add(new Tag(ie, d));
        }
        tags.sort(Comparator.comparingDouble(Tag::dist).reversed()); // дальние первыми, ближние поверх
        if (tags.size() > 10) tags = tags.subList(tags.size() - 10, tags.size());

        var font = mc.font;
        for (Tag t : tags) {
            ItemEntity ie = t.e();
            Vec3 p = ie.getPosition(pt).add(0, ie.getBbHeight() + 0.45, 0).subtract(eye);
            double depth = p.dot(f);
            if (depth < 0.3) continue;
            double sx = w / 2.0 + p.dot(right) / depth * scale;
            double sy = h / 2.0 - p.dot(up) / depth * scale;
            if (sx < -100 || sx > w + 100 || sy < -50 || sy > h + 50) continue;

            ItemStack st = ie.getItem();
            String name = st.getHoverName().getString() + (st.getCount() > 1 ? "  x" + st.getCount() : "");
            List<String> ench = enchants(st);
            int tw = font.width(name);
            for (String s : ench) tw = Math.max(tw, font.width(s));
            int bw = tw + 14, bh = 8 + 12 + ench.size() * 10;
            float k = (float) Math.max(0.65, Math.min(1.0, 1.15 - t.dist() / 30.0));

            g.pose().pushMatrix();
            g.pose().translate((float) sx, (float) sy);
            g.pose().scale(k, k);
            int x = -bw / 2, y = -bh;
            int col = titleColor(st);
            MenuScreen.roundRect(g, x - 1, y - 1, bw + 2, bh + 2, 7, 0xFF2C2C3C);
            MenuScreen.roundRect(g, x, y, bw, bh, 6, 0xF0101016);
            g.fill(x + 3, y + 5, x + 5, y + bh - 5, col);
            g.drawString(font, name, x + 9, y + 5, col);
            int ly = y + 17;
            for (String s : ench) {
                g.drawString(font, s, x + 9, ly, 0xFFB8BEDC);
                ly += 10;
            }
            g.pose().popMatrix();
        }
    }
}

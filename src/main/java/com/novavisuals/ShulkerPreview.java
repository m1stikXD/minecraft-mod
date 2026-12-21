package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.ShulkerBoxBlock;

/** При наведении на шалкер в окне с ячейками рисует сетку 9 на 3 с его содержимым. */
public final class ShulkerPreview {
    public static void render(GuiGraphics g, Screen screen, int mx, int my) {
        if (!Feature.SHULKER_PREVIEW.enabled || !(screen instanceof AbstractContainerScreen<?> sc)) return;
        Slot slot = ((com.novavisuals.mixin.ContainerScreenAccessor) sc).novavisuals$hoveredSlot();
        if (slot == null || !slot.hasItem()) return;
        ItemStack st = slot.getItem();
        if (!(st.getItem() instanceof BlockItem bi) || !(bi.getBlock() instanceof ShulkerBoxBlock)) return;

        NonNullList<ItemStack> items = NonNullList.withSize(27, ItemStack.EMPTY);
        ItemContainerContents contents = st.get(DataComponents.CONTAINER);
        if (contents != null) contents.copyInto(items);

        Minecraft mc = Minecraft.getInstance();
        var font = mc.font;
        int cell = 18, pw = 9 * cell + 14, ph = 3 * cell + 24;
        int x = mx - pw - 12, y = my - ph / 2;
        if (x < 4) x = Math.min(mx + 12, screen.width - pw - 4);
        y = Math.max(4, Math.min(screen.height - ph - 4, y));
        int accent = Theme.accent();

        g.pose().pushMatrix();
        MenuScreen.roundRect(g, x - 1, y - 1, pw + 2, ph + 2, 8, 0xFF2C2C3C);
        MenuScreen.roundRect(g, x, y, pw, ph, 7, 0xF2121218);
        g.drawString(font, st.getHoverName().getString(), x + 7, y + 6, accent);
        boolean empty = true;
        for (ItemStack it : items) if (!it.isEmpty()) empty = false;
        if (empty) {
            String t = "Пусто";
            g.drawString(font, t, x + pw - 7 - font.width(t), y + 6, 0xFF8A8A9C);
        }
        for (int i = 0; i < 27; i++) {
            int cx = x + 7 + (i % 9) * cell, cy = y + 20 + (i / 9) * cell;
            g.fill(cx, cy, cx + cell - 1, cy + cell - 1, 0xFF1B1B26);
        }
        for (int i = 0; i < 27; i++) {
            ItemStack it = items.get(i);
            if (it.isEmpty()) continue;
            int cx = x + 7 + (i % 9) * cell, cy = y + 20 + (i / 9) * cell;
            g.renderItem(it, cx + 1, cy + 1);
            g.renderItemDecorations(font, it, cx + 1, cy + 1);
        }
        g.pose().popMatrix();
    }
}

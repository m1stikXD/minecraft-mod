package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Меню в стиле «жидкого стекла»: размытый фон, матовая панель, переключатели как на iOS. */
public class MenuScreen extends Screen {
    private static final int ROW_H = 22, HEADER_H = 42, PAD = 10, COL_W = 210;

    public MenuScreen() {
        super(Component.literal("Nova Visuals"));
    }

    @Override
    protected void init() {
        Feature[] all = Feature.values();
        int maxRows = Math.max(1, (height - 30 - HEADER_H - PAD) / ROW_H);
        int cols = (int) Math.ceil(all.length / (double) maxRows);
        int rows = (int) Math.ceil(all.length / (double) cols);

        int pw = cols * COL_W + (cols + 1) * PAD;
        int ph = HEADER_H + rows * ROW_H + PAD;
        int px = (width - pw) / 2;
        int py = Math.max(8, (height - ph) / 2);

        addRenderableWidget(new GlassPanel(px, py, pw, ph));
        for (int i = 0; i < all.length; i++) {
            int col = i / rows, row = i % rows;
            addRenderableWidget(new Toggle(px + PAD + col * (COL_W + PAD), py + HEADER_H + row * ROW_H,
                    COL_W, ROW_H - 2, all[i]));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- рисование ----

    /** Скруглённый прямоугольник из горизонтальных полос. */
    static void roundRect(GuiGraphics g, int x, int y, int w, int h, int r, int color) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double dy = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(Math.max(0, r * r - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    private static final class GlassPanel extends AbstractWidget {
        GlassPanel(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty());
            this.active = false;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            var font = net.minecraft.client.Minecraft.getInstance().font;
            roundRect(g, x - 2, y - 1, w + 4, h + 6, 16, 0x26000000);   // тень
            roundRect(g, x, y, w, h, 14, 0x66FFFFFF);                    // светлая кромка
            roundRect(g, x + 1, y + 1, w - 2, h - 2, 13, 0x8A141826);    // матовое стекло
            g.fillGradient(x + 8, y + 2, x + w - 8, y + h / 2, 0x30FFFFFF, 0x00FFFFFF); // блик сверху
            g.drawCenteredString(font, "Nova Visuals", x + w / 2, y + 12, 0xFFFFFFFF);
            g.drawCenteredString(font, "Клик по строке — включить / выключить", x + w / 2, y + 25, 0x99FFFFFF);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class Toggle extends AbstractWidget {
        private final Feature feature;

        Toggle(int x, int y, int w, int h, Feature feature) {
            super(x, y, w, h, Component.literal(feature.title));
            this.feature = feature;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            var font = net.minecraft.client.Minecraft.getInstance().font;
            roundRect(g, x, y, w, h, 8, isHoveredOrFocused() ? 0x34FFFFFF : 0x14FFFFFF);
            g.drawString(font, feature.title, x + 10, y + (h - 8) / 2, 0xFFFFFFFF);

            int tw = 28, th = 14, tx = x + w - tw - 8, ty = y + (h - th) / 2;
            roundRect(g, tx, ty, tw, th, 7, feature.enabled ? 0xFF34C759 : 0x66FFFFFF);
            int knob = th - 4;
            int kx = feature.enabled ? tx + tw - knob - 2 : tx + 2;
            roundRect(g, kx, ty + 2, knob, knob, knob / 2, 0xFFFFFFFF);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            feature.enabled = !feature.enabled;
            Config.save();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }
}

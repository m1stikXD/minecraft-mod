package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Тёмное меню с вкладками слева и карточками модулей справа. */
public class MenuScreen extends Screen {
    private static final int ACCENT = 0xFFB070FF;
    private static final int SIDEBAR_W = 92;
    private static Feature.Category selected = Feature.Category.HUD;
    private boolean needRebuild;

    public MenuScreen() {
        super(Component.literal("Nova Visuals"));
    }

    @Override
    protected void init() {
        int pw = Math.min(390, width - 20), ph = Math.min(250, height - 20);
        int px = (width - pw) / 2, py = (height - ph) / 2;

        addRenderableWidget(new Panel(px, py, pw, ph));

        int ty = py + 46;
        for (Feature.Category c : Feature.Category.values()) {
            addRenderableWidget(new Tab(px + 8, ty, SIDEBAR_W - 16, 22, c, () -> needRebuild = true));
            ty += 25;
        }

        int gap = 6, cx = px + SIDEBAR_W + 10, cw = pw - SIDEBAR_W - 20;
        int cardW = (cw - gap) / 2, cardH = 30;
        int i = 0;
        for (Feature f : Feature.values()) {
            if (f.category != selected) continue;
            int col = i % 2, row = i / 2;
            addRenderableWidget(new Card(cx + col * (cardW + gap), py + 34 + row * (cardH + gap), cardW, cardH, f));
            i++;
        }
    }

    @Override
    public void tick() {
        if (needRebuild) {
            needRebuild = false;
            rebuildWidgets();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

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

    private static final class Panel extends AbstractWidget {
        Panel(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty());
            this.active = false;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            roundRect(g, x - 1, y - 1, w + 2, h + 2, 10, 0xFF2C2C3C);     // рамка
            roundRect(g, x, y, w, h, 9, 0xF2121218);                       // фон
            roundRect(g, x, y, SIDEBAR_W, h, 9, 0xFF0C0C11);               // боковая панель
            g.fill(x + SIDEBAR_W - 9, y, x + SIDEBAR_W, y + h, 0xFF0C0C11);
            g.fill(x + SIDEBAR_W, y + 8, x + SIDEBAR_W + 1, y + h - 8, 0xFF22222E);

            g.drawString(font, "NOVA", x + 14, y + 14, ACCENT);
            g.drawString(font, "visuals", x + 14, y + 26, 0xFF777788);
            g.drawString(font, "RShift - меню", x + 10, y + h - 16, 0xFF55556A);

            g.drawString(font, selected.title, x + SIDEBAR_W + 12, y + 14, 0xFFFFFFFF);
            g.fill(x + SIDEBAR_W + 12, y + 26, x + SIDEBAR_W + 12 + font.width(selected.title), y + 27, ACCENT);
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class Tab extends AbstractWidget {
        private final Feature.Category category;
        private final Runnable onSelect;

        Tab(int x, int y, int w, int h, Feature.Category category, Runnable onSelect) {
            super(x, y, w, h, Component.literal(category.title));
            this.category = category;
            this.onSelect = onSelect;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            boolean on = category == selected;
            if (on) {
                roundRect(g, getX(), getY(), getWidth(), getHeight(), 6, 0x33B070FF);
                g.fill(getX(), getY() + 5, getX() + 2, getY() + getHeight() - 5, ACCENT);
            } else if (isHoveredOrFocused()) {
                roundRect(g, getX(), getY(), getWidth(), getHeight(), 6, 0x14FFFFFF);
            }
            g.drawString(font, category.title, getX() + 10, getY() + (getHeight() - 8) / 2,
                    on ? 0xFFFFFFFF : 0xFF8A8A9C);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            selected = category;
            onSelect.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class Card extends AbstractWidget {
        private final Feature feature;

        Card(int x, int y, int w, int h, Feature feature) {
            super(x, y, w, h, Component.literal(feature.title));
            this.feature = feature;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            if (feature.enabled) roundRect(g, x - 1, y - 1, w + 2, h + 2, 7, 0x88B070FF);
            roundRect(g, x, y, w, h, 6, isHoveredOrFocused() ? 0xFF262634 : 0xFF1B1B26);
            g.drawString(font, font.plainSubstrByWidth(feature.title, w - 46), x + 8, y + (h - 8) / 2,
                    feature.enabled ? 0xFFFFFFFF : 0xFF8A8A9C);

            int tw = 24, th = 12, tx = x + w - tw - 8, ty = y + (h - th) / 2;
            roundRect(g, tx, ty, tw, th, 6, feature.enabled ? ACCENT : 0xFF33333F);
            int k = th - 4;
            roundRect(g, feature.enabled ? tx + tw - k - 2 : tx + 2, ty + 2, k, k, k / 2, 0xFFFFFFFF);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            feature.enabled = !feature.enabled;
            if (feature.enabled && feature.category == Feature.Category.SKY) {
                for (Feature other : Feature.values()) {
                    if (other != feature && other.category == Feature.Category.SKY) other.enabled = false;
                }
            }
            Config.save();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }
}

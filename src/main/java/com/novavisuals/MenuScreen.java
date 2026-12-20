package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.function.IntConsumer;
import java.util.function.Supplier;

/** Тёмное меню с вкладками слева и карточками модулей справа. */
public class MenuScreen extends Screen {
    private static final int ACCENT = 0xFFB070FF;
    private static final int SIDEBAR_W = 92;
    private static Feature.Category selected = Feature.Category.HUD;
    private boolean needRebuild;
    private final long openedAt = System.currentTimeMillis();
    private static int scroll;          // прокрутка области карточек
    private static Feature.Category scrollFor;
    private int maxScroll;
    // область, за пределы которой карточки не выходят
    static int clipX1, clipY1, clipX2, clipY2;

    public MenuScreen() {
        super(Component.literal("Nova Visuals"));
    }

    @Override
    protected void init() {
        int pw = Math.min(390, width - 20), ph = Math.min(250, height - 20);
        int px = (width - pw) / 2, py = (height - ph) / 2;

        addRenderableWidget(new Panel(px, py, pw, ph));

        int ty = py + 46;
        int tabs = Feature.Category.values().length;
        int step = Math.max(14, Math.min(25, (ph - 46 - 24) / tabs));
        for (Feature.Category c : Feature.Category.values()) {
            addRenderableWidget(new Tab(px + 8, ty, SIDEBAR_W - 16, step - 3, c, () -> {
                scroll = 0;
                needRebuild = true;
            }));
            ty += step;
        }

        int gap = 6, cx = px + SIDEBAR_W + 10, cw = pw - SIDEBAR_W - 20;
        int cardW = (cw - gap) / 2, cardH = 30;

        // сколько места нужно карточкам и сколько есть
        int need;
        if (selected == Feature.Category.SOUNDS) {
            need = 122 + cardH + 8 + 22;
        } else {
            int n = 0;
            for (Feature f : Feature.values()) if (f.category == selected) n++;
            need = (n + 1) / 2 * (cardH + gap) - gap;
            if (selected == Feature.Category.HUD) need += gap + 22;
            if (selected == Feature.Category.SKY) need = Math.max(need, 96 - 34 + 18);
        }
        int view = ph - 34 - 10;
        maxScroll = Math.max(0, need - view);
        if (scrollFor != selected) {
            scroll = 0;
            scrollFor = selected;
        }
        scroll = Math.max(0, Math.min(maxScroll, scroll));
        clipX1 = cx - 2;
        clipX2 = cx + cw + 2;
        clipY1 = py + 32;
        clipY2 = py + ph - 8;
        int off = scroll;
        if (selected == Feature.Category.SOUNDS) {
            int y0 = py + 34 - off;
            for (int col = 0; col < 2; col++) {
                final boolean crit = col == 1;
                int x = cx + col * (cardW + gap);
                addRenderableWidget(new Card(x, y0, cardW, cardH, crit ? Feature.CRIT_SOUND : Feature.HIT_SOUND));
                int sy = y0 + cardH + 8;
                addRenderableWidget(new Selector(x, sy, cardW, 22, "Звук",
                        () -> SoundSettings.soundName(crit), d -> SoundSettings.cycleSound(crit, d),
                        "Выбор звука. Левая кнопка мыши листает вперёд, правая назад. При смене звучит пример."));
                addRenderableWidget(new Selector(x, sy + 26, cardW, 22, "Громкость",
                        () -> SoundSettings.volumeName(crit), d -> SoundSettings.cycleVolume(crit, d),
                        "Громкость звука. Левая кнопка увеличивает, правая уменьшает."));
                addRenderableWidget(new Selector(x, sy + 52, cardW, 22, "Тон",
                        () -> SoundSettings.pitchName(crit), d -> SoundSettings.cyclePitch(crit, d),
                        "Высота тона. Больше значение, тоньше и выше звук. Левая кнопка повышает, правая понижает."));
            }
            addRenderableWidget(new Card(cx, y0 + 122, cardW * 2 + gap, cardH, Feature.MUTE_VANILLA_HITS));
            int ay = y0 + 122 + cardH + 8;
            addRenderableWidget(new Action(cx, ay, cardW, 22, "Папка со звуками",
                    "Открывает папку для своих звуков. Положи туда файлы .ogg, затем нажми «Применить звуки».",
                    () -> net.minecraft.util.Util.getPlatform().openPath(CustomSounds.folder())));
            addRenderableWidget(new Action(cx + cardW + gap, ay, cardW, 22, "Применить звуки",
                    "Подключает файлы из папки: создаёт ресурспак NovaSounds, включает его и перезагружает ресурсы. Свои звуки появятся в списке звуков со звёздочкой.",
                    MenuScreen::applySounds));
            return;
        }
        int i = 0;
        for (Feature f : Feature.values()) {
            if (f.category != selected) continue;
            int col = i % 2, row = i / 2;
            addRenderableWidget(new Card(cx + col * (cardW + gap), py + 34 - off + row * (cardH + gap), cardW, cardH, f));
            i++;
        }
        if (selected == Feature.Category.HUD) {
            int rows = (i + 1) / 2;
            addRenderableWidget(new Action(cx, py + 34 - off + rows * (cardH + gap), cardW * 2 + gap, 22,
                    "Редактор HUD",
                    "Открывает редактор: перетаскивай элементы HUD мышью, колёсиком меняй размер, правой кнопкой сбрасывай.",
                    () -> minecraft.setScreen(new HudEditor(this))));
        }
        if (selected == Feature.Category.SKY) {
            for (int k = 0; k < SkyGrade.COLORS.length; k++) {
                addRenderableWidget(new Swatch(cx + k * 24, py + 96 - off, k));
            }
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
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (maxScroll > 0) {
            int old = scroll;
            scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(sy) * 18));
            if (scroll != old) rebuildWidgets();
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        float t = Feature.MENU_ANIM.enabled ? Math.min(1f, (System.currentTimeMillis() - openedAt) / 200f) : 1f;
        float ease = 1f - (1f - t) * (1f - t) * (1f - t);
        float sc = 0.9f + 0.1f * ease;
        g.pose().pushMatrix();
        g.pose().translate(width / 2f, height / 2f);
        g.pose().scale(sc, sc);
        g.pose().translate(-width / 2f, -height / 2f);
        super.render(g, mx, my, delta);
        if (maxScroll > 0) { // полоса прокрутки
            int trackH = clipY2 - clipY1;
            int barH = Math.max(16, trackH * trackH / (trackH + maxScroll));
            int barY = clipY1 + (trackH - barH) * scroll / maxScroll;
            g.fill(clipX2 + 1, clipY1, clipX2 + 3, clipY2, 0xFF1B1B26);
            g.fill(clipX2 + 1, barY, clipX2 + 3, barY + barH, ACCENT);
        }
        g.pose().popMatrix();
        String title = null, desc = null;
        for (var child : children()) {
            if (child instanceof Card c && c.isMouseOver(mx, my)) {
                title = c.feature.title;
                desc = c.feature.desc;
                break;
            }
            if (child instanceof Selector sel && sel.isMouseOver(mx, my)) {
                title = sel.label;
                desc = sel.tip;
                break;
            }
            if (child instanceof Action ac && ac.isMouseOver(mx, my)) {
                title = ac.label;
                desc = ac.tip;
                break;
            }
            if (child instanceof Swatch sw && sw.isMouseOver(mx, my)) {
                title = SkyGrade.NAMES[sw.index];
                desc = "Нажми, чтобы выбрать этот цвет неба и тумана.";
                break;
            }
        }
        if (title == null) return;
        var lines = font.split(Component.literal(desc), 180);
        int w = font.width(title);
        for (var line : lines) w = Math.max(w, font.width(line));
        w += 16;
        int h = 14 + 12 + lines.size() * 10;
        int x = mx + 12, y = my + 12;
        if (x + w > width - 4) x = mx - w - 8;
        if (y + h > height - 4) y = height - h - 4;
        roundRect(g, x - 1, y - 1, w + 2, h + 2, 7, 0xFF3A3A50);
        roundRect(g, x, y, w, h, 6, 0xF0101016);
        g.drawString(font, title, x + 8, y + 7, ACCENT);
        int ly = y + 21;
        for (var line : lines) {
            g.drawString(font, line, x + 8, ly, 0xFFD0D0DC);
            ly += 10;
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static void applySounds() {
        Minecraft mc = Minecraft.getInstance();
        new Thread(() -> {
            try {
                int n = CustomSounds.apply();
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(Component.literal(
                            "§a[Nova] звуков подключено: " + n + ". Листай звук в списке, свои помечены ★."), false);
                });
            } catch (Exception e) {
                mc.execute(() -> {
                    if (mc.player != null) mc.player.displayClientMessage(
                            Component.literal("§c[Nova] не удалось применить звуки: " + e.getMessage()), false);
                });
            }
        }, "nova-sounds").start();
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

    /** Виджет, который рисуется и кликается только внутри области контента (не вылезает за рамки меню). */
    private abstract static class ClipWidget extends AbstractWidget {
        ClipWidget(int x, int y, int w, int h, Component msg) {
            super(x, y, w, h, msg);
        }

        private boolean inside(double mx, double my) {
            return mx >= clipX1 && mx < clipX2 && my >= clipY1 && my < clipY2;
        }

        protected abstract void draw(GuiGraphics g, int mx, int my, float delta);

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float delta) {
            if (getY() + getHeight() < clipY1 || getY() > clipY2) return;
            g.enableScissor(clipX1, clipY1, clipX2, clipY2);
            draw(g, mx, my, delta);
            g.disableScissor();
        }

        @Override
        public boolean isMouseOver(double mx, double my) {
            return inside(mx, my) && super.isMouseOver(mx, my);
        }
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
            if (selected == Feature.Category.SKY) {
                g.drawString(font, "Цвет неба и тумана", x + SIDEBAR_W + 12, y + 80, 0xFF8A8A9C);
            }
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

    private static final class Card extends ClipWidget {
        final Feature feature;

        Card(int x, int y, int w, int h, Feature feature) {
            super(x, y, w, h, Component.literal(feature.title));
            this.feature = feature;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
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
            if (feature.enabled && feature == Feature.ALWAYS_DAY) Feature.ALWAYS_NIGHT.enabled = false;
            if (feature.enabled && feature == Feature.ALWAYS_NIGHT) Feature.ALWAYS_DAY.enabled = false;
            Config.save();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class Swatch extends ClipWidget {
        final int index;

        Swatch(int x, int y, int index) {
            super(x, y, 18, 18, Component.literal(SkyGrade.NAMES[index]));
            this.index = index;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
            boolean on = SkyGrade.colorIndex == index;
            if (on || isHoveredOrFocused()) {
                roundRect(g, getX() - 2, getY() - 2, 22, 22, 6, on ? 0xFFFFFFFF : 0x88FFFFFF);
            }
            roundRect(g, getX(), getY(), 18, 18, 5, 0xFF000000 | SkyGrade.COLORS[index]);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            SkyGrade.setIndex(index);
            Feature.SKY_COLOR.enabled = true;
            Config.save();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class Selector extends ClipWidget {
        final String label, tip;
        private final Supplier<String> value;
        private final IntConsumer action;

        Selector(int x, int y, int w, int h, String label, Supplier<String> value, IntConsumer action, String tip) {
            super(x, y, w, h, Component.literal(label));
            this.label = label;
            this.value = value;
            this.action = action;
            this.tip = tip;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            roundRect(g, getX(), getY(), getWidth(), getHeight(), 6, isHoveredOrFocused() ? 0xFF262634 : 0xFF1B1B26);
            g.drawString(font, label, getX() + 8, getY() + (getHeight() - 8) / 2, 0xFF8A8A9C);
            String v = value.get();
            g.drawString(font, v, getX() + getWidth() - 8 - font.width(v), getY() + (getHeight() - 8) / 2, ACCENT);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            action.accept(event.button() == 1 ? -1 : 1);
            Config.save();
        }

        @Override
        public boolean isValidClickButton(net.minecraft.client.input.MouseButtonInfo info) {
            return info.button() == 0 || info.button() == 1;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class Action extends ClipWidget {
        final String label, tip;
        private final Runnable run;

        Action(int x, int y, int w, int h, String label, String tip, Runnable run) {
            super(x, y, w, h, Component.literal(label));
            this.label = label;
            this.tip = tip;
            this.run = run;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            roundRect(g, getX(), getY(), getWidth(), getHeight(), 6, isHoveredOrFocused() ? 0xFF3A2C5A : 0xFF2A2040);
            g.drawCenteredString(font, label, getX() + getWidth() / 2, getY() + (getHeight() - 8) / 2, 0xFFFFFFFF);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            run.run();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }
}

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
    private static int ACCENT = 0xFFB070FF;
    private static BindRow listening;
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
        ACCENT = Theme.accent();
        int pw = Math.min(390, width - 20), ph = Math.min(340, height - 16);
        int px = (width - pw) / 2, py = (height - ph) / 2;

        addRenderableWidget(new Panel(px, py, pw, ph));

        int ty = py + 46;
        int tabs = Feature.Category.values().length;
        int step = Math.max(12, Math.min(25, (ph - 46 - 22) / tabs));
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
        } else if (selected == Feature.Category.MODEL) {
            need = 4 * (cardH + gap) - gap;
        } else if (selected == Feature.Category.EMOTES) {
            need = 56 + (Emotes.Emote.values().length + Emotes.customs().size() + 1) / 2 * 28;
        } else if (selected == Feature.Category.PROFILES) {
            need = 106;
        } else if (selected == Feature.Category.BINDS) {
            need = 9 * 28;
        } else if (selected == Feature.Category.THEME) {
            need = 80;
        } else {
            int n = 0;
            for (Feature f : Feature.values()) if (f.category == selected) n++;
            need = (n + 1) / 2 * (cardH + gap) - gap;
            if (selected == Feature.Category.HUD || selected == Feature.Category.EFFECTS) need += gap + 22;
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
        int y0 = py + 34 - off;
        if (selected == Feature.Category.MODEL) {
            buildModel(cx, y0, cardW, cardH, gap);
            return;
        }
        if (selected == Feature.Category.EMOTES) {
            buildEmotes(cx, y0, cardW, gap);
            return;
        }
        if (selected == Feature.Category.PROFILES) {
            buildProfiles(cx, y0, cardW, gap);
            return;
        }
        if (selected == Feature.Category.BINDS) {
            buildBinds(cx, y0, cardW * 2 + gap);
            return;
        }
        if (selected == Feature.Category.THEME) {
            buildTheme(cx, y0, cardW, gap);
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
        if (selected == Feature.Category.EFFECTS) {
            int rows = (i + 1) / 2;
            addRenderableWidget(new Selector(cx, py + 34 - off + rows * (cardH + gap), cardW * 2 + gap, 22,
                    "Цвет подписей", ItemLabels::colorName, ItemLabels::cycle,
                    "Цвет подписей над предметами и над сундуками с шалкерами. «По редкости»: у предметов цвет как в игре (обычные белые, редкие жёлтые, эпические фиолетовые), у хранилищ цвет темы. Левая кнопка листает вперёд, правая назад."));
        }
        if (selected == Feature.Category.SKY) {
            for (int k = 0; k < SkyGrade.COLORS.length; k++) {
                addRenderableWidget(new Swatch(cx + k * 24, py + 96 - off, k));
            }
        }
    }


    // ---------- вкладки с особой раскладкой ----------

    private void buildModel(int cx, int y0, int cardW, int cardH, int gap) {
        var o = minecraft.options;
        Object[][] parts = {
                {"Плащ", net.minecraft.world.entity.player.PlayerModelPart.CAPE},
                {"Куртка", net.minecraft.world.entity.player.PlayerModelPart.JACKET},
                {"Левый рукав", net.minecraft.world.entity.player.PlayerModelPart.LEFT_SLEEVE},
                {"Правый рукав", net.minecraft.world.entity.player.PlayerModelPart.RIGHT_SLEEVE},
                {"Левая штанина", net.minecraft.world.entity.player.PlayerModelPart.LEFT_PANTS_LEG},
                {"Правая штанина", net.minecraft.world.entity.player.PlayerModelPart.RIGHT_PANTS_LEG},
                {"Шапка (слой головы)", net.minecraft.world.entity.player.PlayerModelPart.HAT},
        };
        int i = 0;
        for (Object[] p : parts) {
            var part = (net.minecraft.world.entity.player.PlayerModelPart) p[1];
            addRenderableWidget(new Toggle(cx + (i % 2) * (cardW + gap), y0 + (i / 2) * (cardH + gap), cardW, cardH,
                    (String) p[0], "Слой скина «" + p[0] + "». Это обычная настройка «Модель игрока» из игры: другие игроки видят то, что ты тут выберешь.",
                    () -> o.isModelPartEnabled(part), v -> o.setModelPart(part, v)));
            i++;
        }
        addRenderableWidget(new Toggle(cx + (i % 2) * (cardW + gap), y0 + (i / 2) * (cardH + gap), cardW, cardH,
                "Левая рука ведущая", "Меняет ведущую руку, как в настройках игры: предметы и удары будут из левой руки.",
                () -> o.mainHand().get() == net.minecraft.world.entity.HumanoidArm.LEFT,
                v -> o.mainHand().set(v ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT)));
    }

    private void buildEmotes(int cx, int y0, int cardW, int gap) {
        addRenderableWidget(new Selector(cx, y0, cardW * 2 + gap, 22, "Эмоция на клавише",
                Emotes::selectedTitle, Emotes::cycle,
                "Какая эмоция запускается клавишей «Эмоция» (назначается во вкладке «Клавиши»). Левая кнопка листает вперёд, правая назад. ★ — твои эмоции из редактора."));
        addRenderableWidget(new Action(cx, y0 + 28, cardW * 2 + gap, 22, "Редактор эмоций",
                "Создай свою эмоцию: выбери часть тела, покрути углы, добавь несколько кадров, и модель плавно перейдёт между ними. Сохраняется в config/novavisuals/emotes.",
                () -> minecraft.setScreen(new EmoteEditor(this))));
        java.util.List<Runnable> plays = new java.util.ArrayList<>();
        java.util.List<String> titles = new java.util.ArrayList<>();
        for (Emotes.Emote e : Emotes.Emote.values()) {
            titles.add(e.title);
            plays.add(() -> Emotes.play(e));
        }
        for (CustomEmote c : Emotes.customs()) {
            titles.add("★ " + c.name);
            plays.add(() -> Emotes.playCustom(c));
        }
        for (int k = 0; k < titles.size(); k++) {
            Runnable r = plays.get(k);
            String t = titles.get(k);
            addRenderableWidget(new Action(cx + (k % 2) * (cardW + gap), y0 + 56 + (k / 2) * 28, cardW, 22, t,
                    "Запускает эмоцию «" + t + "» на несколько секунд. Работает и при движении, видна только тебе и ни на что не влияет.",
                    () -> {
                        r.run();
                        Config.save();
                    }));
        }
    }

    private void buildProfiles(int cx, int y0, int cardW, int gap) {
        int full = cardW * 2 + gap;
        addRenderableWidget(new Selector(cx, y0, full, 22, "Профиль", Profiles::selectedName, Profiles::cycleSelected,
                "Выбор сохранённого профиля. Левая кнопка листает вперёд, правая назад. В профиль входят все переключатели, HUD, звуки, небо и тема."));
        addRenderableWidget(new Action(cx, y0 + 28, cardW, 22, "Загрузить",
                "Применяет выбранный профиль ко всем настройкам мода.", () -> {
            String n = Profiles.selectedName();
            if (Profiles.names().contains(n) && Profiles.load(n)) {
                Profiles.say(minecraft, "§a[Nova] профиль загружен: " + n);
                rebuildWidgets();
            }
        }));
        addRenderableWidget(new Action(cx + cardW + gap, y0 + 28, cardW, 22, "Сохранить в выбранный",
                "Записывает текущие настройки поверх выбранного профиля.", () -> {
            String n = Profiles.selectedName();
            if (Profiles.names().contains(n) && Profiles.save(n))
                Profiles.say(minecraft, "§a[Nova] профиль сохранён: " + n);
        }));
        addRenderableWidget(new Action(cx, y0 + 54, cardW, 22, "Создать новый",
                "Сохраняет текущие настройки как новый профиль. Название «Профиль N» можно изменить, переименовав файл в папке профилей.", () -> {
            String n = Profiles.uniqueName();
            if (Profiles.save(n)) {
                Profiles.say(minecraft, "§a[Nova] создан профиль: " + n);
                Profiles.cycleSelected(1000);
            }
        }));
        addRenderableWidget(new Action(cx + cardW + gap, y0 + 54, cardW, 22, "Удалить",
                "Удаляет выбранный профиль. Текущие настройки не меняются.", () -> {
            String n = Profiles.selectedName();
            if (Profiles.names().contains(n) && Profiles.delete(n))
                Profiles.say(minecraft, "§e[Nova] профиль удалён: " + n);
        }));
        addRenderableWidget(new Action(cx, y0 + 80, full, 22, "Открыть папку профилей",
                "Профили лежат в обычных файлах .properties. Их можно копировать, переименовывать и отправлять друзьям: положи файл в эту папку.",
                () -> net.minecraft.util.Util.getPlatform().openPath(Profiles.dir())));
    }

    private void buildBinds(int cx, int y0, int full) {
        String[] labels = {"Открыть меню", "Зум", "Редактор HUD", "Следующий профиль", "Фиксация камеры", "Эмоция", "Свободный обзор", "Оверлей (Shift + клавиша)"};
        String[] tips = {"Клавиша открытия этого меню.", "Пока клавиша зажата, камера приближается.",
                "Открывает редактор HUD без захода в меню. По умолчанию не назначена.",
                "Переключает на следующий сохранённый профиль настроек. По умолчанию не назначена.",
                "Замораживает камеру: мышь не поворачивает обзор, пока не нажмёшь ещё раз.",
                "Запускает выбранную эмоцию (выбор во вкладке «Эмоции»). Эффект идёт за тобой при движении и виден только тебе.",
                "Пока клавиша зажата (по умолчанию Alt), камера крутится вокруг персонажа, а он смотрит прежним курсом.",
                "Оверлей с музыкой и сервисами поверх игры, как в Steam. Открывается при зажатом Shift."};
        var all = Binds.all();
        for (int k = 0; k < all.size() && k < labels.length; k++) {
            addRenderableWidget(new BindRow(cx, y0 + k * 28, full, 22, labels[k], tips[k], all.get(k)));
        }
        addRenderableWidget(new Action(cx, y0 + all.size() * 28, full, 22, "Сбросить клавиши мода",
                "Возвращает стандартные клавиши мода.", () -> {
            for (var m : Binds.all()) m.setKey(m.getDefaultKey());
            net.minecraft.client.KeyMapping.resetMapping();
            minecraft.options.save();
        }));
    }

    private void buildTheme(int cx, int y0, int cardW, int gap) {
        for (int k = 0; k < Theme.COLORS.length; k++) {
            addRenderableWidget(new ThemeSwatch(cx + k * 24, y0 + 14, k));
        }
        addRenderableWidget(new Selector(cx, y0 + 52, cardW * 2 + gap, 22, "Прозрачность панелей HUD",
                () -> Theme.ALPHA_NAMES[Theme.alphaIndex], d -> Theme.cycleAlpha(d),
                "Насколько прозрачны фоны плашек HUD. Левая кнопка делает прозрачнее, правая плотнее."));
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (listening != null) {
            if (event.key() != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
                listening.mapping.setKey(com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(event.key()));
                net.minecraft.client.KeyMapping.resetMapping();
                minecraft.options.save();
            }
            listening = null;
            return true;
        }
        return super.keyPressed(event);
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
            if (child instanceof Toggle tg && tg.isMouseOver(mx, my)) {
                title = tg.label;
                desc = tg.tip;
                break;
            }
            if (child instanceof BindRow br && br.isMouseOver(mx, my)) {
                title = br.label;
                desc = br.tip;
                break;
            }
            if (child instanceof ThemeSwatch ts && ts.isMouseOver(mx, my)) {
                title = Theme.NAMES[ts.index];
                desc = "Нажми, чтобы сделать этот цвет акцентом меню и HUD.";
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
            if (selected == Feature.Category.THEME) {
                g.drawString(font, "Акцентный цвет меню и HUD", x + SIDEBAR_W + 12, y + 36, 0xFF8A8A9C);
            }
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

    private static final class Toggle extends ClipWidget {
        final String label, tip;
        private final java.util.function.BooleanSupplier get;
        private final java.util.function.Consumer<Boolean> set;

        Toggle(int x, int y, int w, int h, String label, String tip, java.util.function.BooleanSupplier get,
               java.util.function.Consumer<Boolean> set) {
            super(x, y, w, h, Component.literal(label));
            this.label = label;
            this.tip = tip;
            this.get = get;
            this.set = set;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            boolean on = get.getAsBoolean();
            int x = getX(), y = getY(), w = getWidth(), h = getHeight();
            if (on) roundRect(g, x - 1, y - 1, w + 2, h + 2, 7, 0x88B070FF);
            roundRect(g, x, y, w, h, 6, isHoveredOrFocused() ? 0xFF262634 : 0xFF1B1B26);
            g.drawString(font, font.plainSubstrByWidth(label, w - 46), x + 8, y + (h - 8) / 2, on ? 0xFFFFFFFF : 0xFF8A8A9C);
            int tw = 24, th = 12, tx = x + w - tw - 8, ty = y + (h - th) / 2;
            roundRect(g, tx, ty, tw, th, 6, on ? ACCENT : 0xFF33333F);
            int k = th - 4;
            roundRect(g, on ? tx + tw - k - 2 : tx + 2, ty + 2, k, k, k / 2, 0xFFFFFFFF);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            set.accept(!get.getAsBoolean());
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class BindRow extends ClipWidget {
        final String label, tip;
        final net.minecraft.client.KeyMapping mapping;

        BindRow(int x, int y, int w, int h, String label, String tip, net.minecraft.client.KeyMapping mapping) {
            super(x, y, w, h, Component.literal(label));
            this.label = label;
            this.tip = tip;
            this.mapping = mapping;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
            var font = Minecraft.getInstance().font;
            roundRect(g, getX(), getY(), getWidth(), getHeight(), 6, isHoveredOrFocused() ? 0xFF262634 : 0xFF1B1B26);
            g.drawString(font, label, getX() + 8, getY() + (getHeight() - 8) / 2, 0xFF8A8A9C);
            String v = listening == this ? "нажми клавишу..." : mapping.getTranslatedKeyMessage().getString();
            g.drawString(font, v, getX() + getWidth() - 8 - font.width(v), getY() + (getHeight() - 8) / 2,
                    listening == this ? 0xFFFFFFFF : ACCENT);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            listening = this;
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }

    private static final class ThemeSwatch extends ClipWidget {
        final int index;

        ThemeSwatch(int x, int y, int index) {
            super(x, y, 18, 18, Component.literal(Theme.NAMES[index]));
            this.index = index;
        }

        @Override
        protected void draw(GuiGraphics g, int mx, int my, float delta) {
            boolean on = Theme.colorIndex == index;
            if (on || isHoveredOrFocused()) {
                roundRect(g, getX() - 2, getY() - 2, 22, 22, 6, on ? 0xFFFFFFFF : 0x88FFFFFF);
            }
            roundRect(g, getX(), getY(), 18, 18, 5, 0xFF000000 | Theme.COLORS[index]);
        }

        @Override
        public void onClick(MouseButtonEvent event, boolean doubleClick) {
            Theme.setColor(index);
            ACCENT = Theme.accent();
            Config.save();
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput out) {
        }
    }
}

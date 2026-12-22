package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Редактор эмоций. Слева панель: часть тела, три ползунка поворота, кадры, скорость, повторы.
 * Выбранный кадр сразу показывается на твоей модели (камера переключается на вид спереди).
 */
public class EmoteEditor extends Screen {
    private static final int PX = 8, PY = 8, PW = 204;
    private final Screen parent;
    private List<CustomEmote> list;
    private int cur;
    private CustomEmote e;
    private int frame, part;
    private int dragSlider = -1; // 0..2 углы, 3 скорость, 4 повторы
    private String status = "";
    private int mainPh = 200;
    private net.minecraft.client.gui.components.EditBox nameBox;
    private boolean loading;

    private record Btn(int x, int y, int w, int h, String label, Runnable run) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Btn> btns = new ArrayList<>();

    public EmoteEditor(Screen parent) {
        super(Component.literal("Редактор эмоций"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        list = new ArrayList<>(Emotes.customs());
        if (list.isEmpty()) {
            list.add(new CustomEmote("Эмоция 1"));
        }
        cur = Math.max(0, Math.min(cur, list.size() - 1));
        e = list.get(cur);
        frame = Math.min(frame, e.frames.size() - 1);
        Emotes.thirdPerson(true);
        nameBox = new net.minecraft.client.gui.components.EditBox(font, PX + 36, PY + 24, PW - 72, 18, Component.literal("Название"));
        nameBox.setMaxLength(24);
        nameBox.setValue(e.name);
        nameBox.setResponder(s -> {
            if (!loading && !s.isBlank()) e.name = s;
        });
        addRenderableWidget(nameBox);
        updatePreview();
    }

    private void updatePreview() {
        float[] f = e.frames.get(frame), r = new float[18];
        for (int i = 0; i < 18; i++) r[i] = (float) Math.toRadians(f[i]);
        Emotes.setPreview(r);
    }

    private void load(int i) {
        cur = Math.floorMod(i, list.size());
        e = list.get(cur);
        frame = 0;
        loading = true;
        nameBox.setValue(e.name);
        loading = false;
        updatePreview();
    }

    private int sliderY(int i) {
        return PY + 110 + i * 22;
    }

    private void layout() {
        btns.clear();
        int x = PX + 8, w = PW - 16;
        btns.add(new Btn(x, PY + 26, 24, 16, "<", () -> load(cur - 1)));
        btns.add(new Btn(x + w - 24, PY + 26, 24, 16, ">", () -> load(cur + 1)));
        btns.add(new Btn(x, PY + 46, w / 2 - 2, 16, "Новая", () -> {
            list.add(new CustomEmote("Эмоция " + (list.size() + 1)));
            load(list.size() - 1);
        }));
        btns.add(new Btn(x + w / 2 + 2, PY + 46, w / 2 - 2, 16, "Удалить", () -> {
            e.delete();
            list.remove(cur);
            if (list.isEmpty()) list.add(new CustomEmote("Эмоция 1"));
            load(Math.min(cur, list.size() - 1));
            Emotes.reloadCustoms();
        }));
        int bw = (w - 10) / 3;
        for (int i = 0; i < 6; i++) {
            int k = i;
            btns.add(new Btn(x + (i % 3) * (bw + 5), PY + 68 + (i / 3) * 18, bw, 16, shortPart(i), () -> part = k));
        }
        int fy = sliderY(3) + 26;
        btns.add(new Btn(x, fy, 24, 16, "<", () -> {
            frame = Math.floorMod(frame - 1, e.frames.size());
            updatePreview();
        }));
        btns.add(new Btn(x + w - 24, fy, 24, 16, ">", () -> {
            frame = Math.floorMod(frame + 1, e.frames.size());
            updatePreview();
        }));
        btns.add(new Btn(x, fy + 20, w / 2 - 2, 16, "+ Кадр", () -> {
            if (e.frames.size() < 32) {
                e.frames.add(frame + 1, e.frames.get(frame).clone());
                frame++;
                updatePreview();
            }
        }));
        btns.add(new Btn(x + w / 2 + 2, fy + 20, w / 2 - 2, 16, "− Кадр", () -> {
            if (e.frames.size() > 1) {
                e.frames.remove(frame);
                frame = Math.min(frame, e.frames.size() - 1);
                updatePreview();
            }
        }));
        int by = fy + 44;
        btns.add(new Btn(x, by, w / 2 - 2, 18, "Играть", () -> {
            Emotes.setPreview(null);
            Emotes.playCustom(e);
            status = "Играет…";
        }));
        btns.add(new Btn(x + w / 2 + 2, by, w / 2 - 2, 18, "Сбросить кадр", () -> {
            java.util.Arrays.fill(e.frames.get(frame), 0f);
            updatePreview();
        }));
        btns.add(new Btn(x, by + 22, w / 2 - 2, 18, "Сохранить", () -> {
            e.save();
            Emotes.reloadCustoms();
            status = "Сохранено";
        }));
        btns.add(new Btn(x + w / 2 + 2, by + 22, w / 2 - 2, 18, "Готово", this::onClose));
        mainPh = by + 48 - PY;
        int tx = PX + PW + 8, tw = 124, ty = PY + 26;
        btns.add(new Btn(tx + 8, ty, tw - 16, 18, "Копия", () -> {
            CustomEmote c = e.copy();
            c.name = e.name + " копия";
            list.add(cur + 1, c);
            load(cur + 1);
            status = "Копия создана (не забудь сохранить)";
        }));
        btns.add(new Btn(tx + 8, ty + 22, tw - 16, 18, "Зеркало", () -> {
            e.mirror();
            updatePreview();
            status = "Лево и право поменялись местами";
        }));
        btns.add(new Btn(tx + 8, ty + 44, tw - 16, 18, "Копировать код", () -> {
            minecraft.keyboardHandler.setClipboard(e.encode());
            status = "Код скопирован — отправь его другу";
        }));
        btns.add(new Btn(tx + 8, ty + 66, tw - 16, 18, "Вставить код", () -> {
            CustomEmote c = CustomEmote.decode(minecraft.keyboardHandler.getClipboard());
            if (c == null) {
                status = "В буфере нет кода эмоции";
            } else {
                list.add(cur + 1, c);
                load(cur + 1);
                status = "Эмоция импортирована (не забудь сохранить)";
            }
        }));
    }

    private static String shortPart(int i) {
        return switch (i) {
            case 0 -> "Голова";
            case 1 -> "Тело";
            case 2 -> "Пр. рука";
            case 3 -> "Лев. рука";
            case 4 -> "Пр. нога";
            default -> "Лев. нога";
        };
    }

    private static final String[] AXES = {"Наклон (X)", "Поворот (Y)", "Крен (Z)"};

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        if (!Emotes.previewing() && !Emotes.playingCustom()) {
            updatePreview(); // проигрывание закончилось — снова показываем выбранный кадр
            Emotes.thirdPerson(true);
            status = "";
        }
        layout();
        int accent = Theme.accent();
        int ph = mainPh;
        MenuScreen.roundRect(g, PX, PY, PW, ph, 8, 0xE0101018);
        g.drawString(font, "Редактор эмоций", PX + 8, PY + 8, 0xFFFFFFFF);
        g.drawString(font, (cur + 1) + "/" + list.size(), PX + PW - 8 - font.width((cur + 1) + "/" + list.size()), PY + 8, 0xFFB0B0C0);
        int tx = PX + PW + 8;
        MenuScreen.roundRect(g, tx, PY, 124, 118, 8, 0xE0101018);
        g.drawString(font, "Инструменты", tx + 8, PY + 8, 0xFFFFFFFF);
        for (Btn b : btns) {
            boolean sel = b.label().equals(shortPart(part)) && isPartBtn(b);
            boolean hov = b.hit(mx, my);
            MenuScreen.roundRect(g, b.x(), b.y(), b.w(), b.h(), 5, sel ? accent : hov ? 0xFF3A2C5A : 0xFF2A2040);
            g.drawCenteredString(font, b.label(), b.x() + b.w() / 2, b.y() + (b.h() - 8) / 2, 0xFFFFFFFF);
        }
        g.drawString(font, CustomEmote.PARTS[part], PX + 8, PY + 98, accent);
        float[] f = e.frames.get(frame);
        for (int a = 0; a < 3; a++) slider(g, a, AXES[a], f[part * 3 + a], -180, 180, mx, my);
        slider(g, 3, "Скорость: " + e.speed + " тик/кадр", e.speed, 2, 40, mx, my);
        slider(g, 4, "Повторов: " + e.repeat, e.repeat, 1, 10, mx, my);
        int fy = sliderY(3) + 26;
        g.drawCenteredString(font, "Кадр " + (frame + 1) + "/" + e.frames.size(), PX + PW / 2, fy + 4, 0xFFFFFFFF);
        super.render(g, mx, my, delta); // поле названия
        if (!status.isEmpty()) g.drawCenteredString(font, status, PX + PW / 2, PY + ph + 4, 0xFFB0B0C0);
        String hint = "ПКМ по ползунку: сбросить   Колёсико над ползунком: точная подстройка   Esc: готово";
        int w = font.width(hint) + 16;
        MenuScreen.roundRect(g, width / 2 - w / 2, height - 24, w, 16, 6, 0xC0101018);
        g.drawString(font, hint, width / 2 - w / 2 + 8, height - 20, 0xFFB0B0C0);
    }

    private boolean isPartBtn(Btn b) {
        return b.y() >= PY + 68 && b.y() < PY + 68 + 40;
    }

    private void slider(GuiGraphics g, int i, String label, float v, float min, float max, int mx, int my) {
        int x = PX + 8, w = PW - 16, y = sliderY(i);
        String txt = i < 3 ? label + ": " + Math.round(v) + "°" : label;
        g.drawString(font, txt, x, y - 1, 0xFFD0D0DC);
        int ty = y + 10;
        g.fill(x, ty, x + w, ty + 4, 0xFF2A2040);
        int kx = x + Math.round((v - min) / (max - min) * w);
        g.fill(x, ty, kx, ty + 4, Theme.accent());
        g.fill(kx - 2, ty - 3, kx + 2, ty + 7, 0xFFFFFFFF);
    }

    private int sliderAt(double mx, double my) {
        int x = PX + 8, w = PW - 16;
        for (int i = 0; i < 5; i++) {
            int y = sliderY(i);
            if (mx >= x - 3 && mx <= x + w + 3 && my >= y - 2 && my <= y + 18) return i;
        }
        return -1;
    }

    private void setSlider(int i, double mx) {
        int x = PX + 8, w = PW - 16;
        float t = (float) Math.max(0, Math.min(1, (mx - x) / w));
        if (i < 3) {
            e.frames.get(frame)[part * 3 + i] = Math.round(-180 + t * 360);
            updatePreview();
        } else if (i == 3) {
            e.speed = Math.round(2 + t * 38);
        } else {
            e.repeat = Math.round(1 + t * 9);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        int s = sliderAt(mx, my);
        if (s >= 0) {
            nameBox.setFocused(false);
            if (event.button() == 1) {
                if (s < 3) {
                    e.frames.get(frame)[part * 3 + s] = 0;
                    updatePreview();
                }
            } else {
                dragSlider = s;
                setSlider(s, mx);
            }
            return true;
        }
        if (event.button() == 0) {
            for (Btn b : new ArrayList<>(btns)) {
                if (b.hit(mx, my)) {
                    nameBox.setFocused(false);
                    b.run().run();
                    if (!"Играть".equals(b.label())) {
                        status = "";
                        if (!Emotes.previewing()) updatePreview();
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragSlider >= 0) {
            setSlider(dragSlider, event.x());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragSlider = -1;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int s = sliderAt(mx, my);
        if (s < 0) return super.mouseScrolled(mx, my, sx, sy);
        int d = (int) Math.signum(sy);
        if (s < 3) {
            float[] f = e.frames.get(frame);
            f[part * 3 + s] = Math.max(-180, Math.min(180, f[part * 3 + s] + d * 5));
            updatePreview();
        } else if (s == 3) {
            e.speed = Math.max(2, Math.min(40, e.speed + d));
        } else {
            e.repeat = Math.max(1, Math.min(10, e.repeat + d));
        }
        return true;
    }

    @Override
    public void onClose() {
        for (CustomEmote c : list) if (!c.isBlank()) c.save();
        Emotes.setPreview(null);
        Emotes.thirdPerson(false);
        Emotes.reloadCustoms();
        minecraft.setScreen(parent);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        // без размытия, чтобы модель была видна
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

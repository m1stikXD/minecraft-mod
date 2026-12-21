package com.novavisuals;

import com.novavisuals.HudLayout.Elem;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** Редактор HUD: элементы перетаскиваются мышью, колёсико меняет размер, правая кнопка сбрасывает элемент. */
public class HudEditor extends Screen {
    private final Screen parent;
    private Elem dragging;

    public HudEditor(Screen parent) {
        super(Component.literal("Редактор HUD"));
        this.parent = parent;
    }

    private boolean shown(Elem e) {
        return switch (e) {
            case INFO -> Feature.INFO_HUD.enabled;
            case EFFECTS -> Feature.EFFECTS_HUD.enabled;
            case TARGET_NAME -> Feature.HOTBAR_TARGET.enabled;
            case ARMOR -> Feature.ARMOR_HUD.enabled;
            case TARGET -> Feature.TARGET_HUD.enabled;
            case WATERMARK -> Feature.WATERMARK.enabled;
            case STATS -> Hud.statsLines(minecraft).size() > 0;
        };
    }

    /** Экранный прямоугольник элемента: {x, y, w, h}. */
    private int[] rect(Elem e) {
        int[] b = Hud.box(e, minecraft, width, height);
        int i = e.ordinal();
        return new int[]{Math.round(b[0] + HudLayout.DX[i]), Math.round(b[1] + HudLayout.DY[i]),
                Math.round(b[2] * HudLayout.S[i]), Math.round(b[3] * HudLayout.S[i])};
    }

    private Elem at(double mx, double my) {
        Elem[] all = Elem.values();
        for (int k = all.length - 1; k >= 0; k--) {
            Elem e = all[k];
            if (!shown(e)) continue;
            int[] r = rect(e);
            if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) return e;
        }
        return null;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x66000000);
        Elem hover = at(mx, my);
        for (Elem e : Elem.values()) {
            if (!shown(e)) continue;
            int[] r = rect(e);
            int col = e == dragging || e == hover ? 0xFFFFFFFF : 0xFFB070FF;
            g.fill(r[0] - 1, r[1] - 1, r[0] + r[2] + 1, r[1], col);
            g.fill(r[0] - 1, r[1] + r[3], r[0] + r[2] + 1, r[1] + r[3] + 1, col);
            g.fill(r[0] - 1, r[1], r[0], r[1] + r[3], col);
            g.fill(r[0] + r[2], r[1], r[0] + r[2] + 1, r[1] + r[3], col);
            g.fill(r[0], r[1], r[0] + r[2], r[1] + r[3], 0x22B070FF);
            g.drawString(font, e.title, r[0], Math.max(2, r[1] - 10), col);
        }
        String hint = "Мышь: перетащить   Колёсико: размер   ПКМ: сбросить элемент   R: сбросить всё   Esc: готово";
        int w = font.width(hint) + 16;
        MenuScreen.roundRect(g, width / 2 - w / 2, height - 30, w, 18, 6, 0xE0101018);
        g.drawString(font, hint, width / 2 - w / 2 + 8, height - 25, 0xFFD0D0DC);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Elem e = at(event.x(), event.y());
        if (e == null) return super.mouseClicked(event, doubleClick);
        if (event.button() == 1) {
            HudLayout.reset(e);
        } else {
            dragging = e;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(event, dx, dy);
        int i = dragging.ordinal();
        HudLayout.DX[i] += (float) dx;
        HudLayout.DY[i] += (float) dy;
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = null;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        Elem e = at(mx, my);
        if (e == null) return super.mouseScrolled(mx, my, sx, sy);
        int i = e.ordinal();
        HudLayout.S[i] = Math.max(0.5f, Math.min(2.5f, HudLayout.S[i] + (float) Math.signum(sy) * 0.1f));
        return true;
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_R) {
            HudLayout.reset();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Config.save();
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

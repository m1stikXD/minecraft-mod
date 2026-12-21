package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;

import java.util.Properties;

/** Положение и размер элементов HUD (смещение от стандартного места и масштаб). */
public final class HudLayout {
    public enum Elem {
        INFO("FPS и координаты"), EFFECTS("Эффекты"), TARGET_NAME("Ник над хотбаром"),
        ARMOR("Броня"), TARGET("Информация о цели"), WATERMARK("Плашка клиента"), STATS("Часы и счётчики");

        public final String title;

        Elem(String title) {
            this.title = title;
        }
    }

    private static final int N = Elem.values().length;
    public static final float[] DX = new float[N], DY = new float[N], S = new float[N];

    static {
        reset();
    }

    public static void reset() {
        for (int i = 0; i < N; i++) {
            DX[i] = 0;
            DY[i] = 0;
            S[i] = 1f;
        }
    }

    public static void reset(Elem e) {
        DX[e.ordinal()] = 0;
        DY[e.ordinal()] = 0;
        S[e.ordinal()] = 1f;
    }

    /** Начинает рисование элемента: ax, ay — его стандартный левый верхний угол. */
    public static void begin(GuiGraphics g, Elem e, int ax, int ay) {
        int i = e.ordinal();
        g.pose().pushMatrix();
        g.pose().translate(ax + DX[i], ay + DY[i]);
        g.pose().scale(S[i], S[i]);
        g.pose().translate(-ax, -ay);
    }

    public static void end(GuiGraphics g) {
        g.pose().popMatrix();
    }

    public static void load(Properties p) {
        for (Elem e : Elem.values()) {
            int i = e.ordinal();
            DX[i] = f(p, "HUD_" + e.name() + "_DX", 0);
            DY[i] = f(p, "HUD_" + e.name() + "_DY", 0);
            S[i] = Math.max(0.5f, Math.min(2.5f, f(p, "HUD_" + e.name() + "_S", 1)));
        }
    }

    public static void save(Properties p) {
        for (Elem e : Elem.values()) {
            int i = e.ordinal();
            p.setProperty("HUD_" + e.name() + "_DX", String.valueOf(DX[i]));
            p.setProperty("HUD_" + e.name() + "_DY", String.valueOf(DY[i]));
            p.setProperty("HUD_" + e.name() + "_S", String.valueOf(S[i]));
        }
    }

    private static float f(Properties p, String k, float def) {
        try {
            return Float.parseFloat(p.getProperty(k, String.valueOf(def)));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}

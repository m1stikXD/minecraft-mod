package com.novavisuals;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.dimaskama.mcef.api.MCEFApi;
import net.dimaskama.mcef.api.MCEFBrowser;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.BlitRenderState;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import org.joml.Matrix3x2f;

import java.util.ArrayList;
import java.util.List;

/** Встроенный браузер (Chromium через MCEF Modern) в окне поверх игры. Страница живёт, пока ты не нажмёшь «Выгрузить». */
public class BrowserOverlay extends Screen {
    private static MCEFBrowser browser;
    private final Screen parent;
    private EditBox urlBox;
    private int wx, wy, ww, wh, cx, cy, cw, ch;
    private static int offX, offY;
    private static double zoom;
    private boolean dragging;
    private int grabX, grabY;
    private int sc = 1;
    private String error = "";

    private record Btn(int x, int y, int w, int h, String label, Runnable run) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Btn> btns = new ArrayList<>();

    public BrowserOverlay(Screen parent) {
        super(Component.literal("Браузер"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        ww = (int) (width * 0.84);
        wh = (int) (height * 0.84);
        sc = Math.max(1, (int) Math.round(minecraft.getWindow().getGuiScale()));
        place();
        urlBox = new EditBox(font, wx + 4 + 78, wy + 6, Math.max(60, ww - 8 - 78 - 238), 18, Component.literal("Адрес"));
        urlBox.setMaxLength(2048);
        urlBox.setHint(Component.literal("Адрес или запрос для поиска"));
        addRenderableWidget(urlBox);
        MCEFApi.initialize(); // старт загрузки и запуска Chromium (при первом разе докачивается)
        if (browser != null) browser.resize(cw * sc, ch * sc);
    }

    /** Положение окна: по центру плюс сдвиг, который ты задал перетаскиванием. */
    private void place() {
        wx = Math.max(-ww + 80, Math.min(width - 80, (width - ww) / 2 + offX));
        wy = Math.max(0, Math.min(height - 40, (height - wh) / 2 + offY));
        cx = wx + 4;
        cy = wy + 30;
        cw = ww - 8;
        ch = wh - 34;
    }

    private void ensureBrowser() {
        if (browser != null || !error.isEmpty()) return;
        var init = MCEFApi.initialize();
        if (init.getFuture().isCompletedExceptionally()) {
            error = "Chromium не запустился (смотри лог игры). Возможно, нет интернета для первой загрузки.";
            return;
        }
        if (!init.isDone()) return;
        try {
            String start = BrowserHome.url != null ? BrowserHome.url : "https://duckduckgo.com";
            browser = MCEFApi.getInstance().createBrowser(start, false);
            browser.resize(cw * sc, ch * sc); // физические пиксели: страница чёткая при любом масштабе интерфейса
            browser.getCefBrowser().setZoomLevel(zoom);
            browser.setFocus(true);
            BrowserHome.url = null;
        } catch (Throwable t) {
            error = "Не удалось создать браузер: " + t.getMessage();
        }
    }

    private static String normalize(String s) {
        s = s.trim();
        if (s.isEmpty()) return "https://duckduckgo.com";
        if (s.matches("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) return s;
        if (!s.contains(" ") && s.contains(".")) return "https://" + s;
        return "https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
    }

    private void go(String url) {
        if (browser != null) browser.getCefBrowser().loadURL(url);
    }

    private void layout() {
        btns.clear();
        int y = wy + 6;
        btns.add(new Btn(wx + 4, y, 24, 18, "<", () -> {
            if (browser != null) browser.getCefBrowser().goBack();
        }));
        btns.add(new Btn(wx + 30, y, 24, 18, ">", () -> {
            if (browser != null) browser.getCefBrowser().goForward();
        }));
        btns.add(new Btn(wx + 56, y, 20, 18, "R", () -> {
            if (browser != null) browser.getCefBrowser().reload();
        }));
        int rx = wx + ww - 4;
        rx -= 22;
        btns.add(new Btn(rx, y, 22, 18, "x", this::onClose));
        rx -= 24;
        btns.add(new Btn(rx, y, 22, 18, "A+", () -> setZoom(zoom + 0.5)));
        rx -= 24;
        btns.add(new Btn(rx, y, 22, 18, "A-", () -> setZoom(zoom - 0.5)));
        rx -= 62;
        btns.add(new Btn(rx, y, 60, 18, "Выгрузить", this::unload));
        rx -= 58;
        btns.add(new Btn(rx, y, 56, 18, "YouTube", () -> go("https://www.youtube.com")));
        rx -= 40;
        btns.add(new Btn(rx, y, 38, 18, "SC", () -> go("https://soundcloud.com")));
    }

    private void setZoom(double z) {
        zoom = Math.max(-3, Math.min(5, z));
        if (browser != null) browser.getCefBrowser().setZoomLevel(zoom);
    }

    private void unload() {
        if (browser != null) {
            browser.close();
            browser = null;
        }
        error = "";
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x88000000);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g, mx, my, delta);
        place();
        urlBox.setX(wx + 82);
        urlBox.setY(wy + 6);
        ensureBrowser();
        layout();
        MenuScreen.roundRect(g, wx - 1, wy - 1, ww + 2, wh + 2, 9, 0xFF2C2C3C);
        MenuScreen.roundRect(g, wx, wy, ww, wh, 8, 0xF0101018);
        g.fill(cx, cy, cx + cw, cy + ch, 0xFF000000);

        if (browser != null) {
            if (!urlBox.isFocused()) {
                String u = browser.getCefBrowser().getURL();
                if (u != null && !u.equals(urlBox.getValue())) urlBox.setValue(u);
            }
            GpuTextureView view = browser.getTextureView();
            if (view != null) {
                g.guiRenderState.submitGuiElement(new BlitRenderState(
                        RenderPipelines.GUI_TEXTURED,
                        TextureSetup.singleTexture(view, RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR)),
                        new Matrix3x2f(g.pose()), cx, cy, cx + cw, cy + ch, 0.0F, 1.0F, 0.0F, 1.0F, 0xFFFFFFFF,
                        g.scissorStack.peek()));
            }
            if (inside(mx, my)) g.requestCursor(browser.getCursorType());
        } else {
            String msg;
            if (!error.isEmpty()) {
                msg = error;
            } else {
                var init = MCEFApi.initialize();
                float p = init.getPercentage();
                msg = "Запускаю Chromium: " + stage(init.getStage()) + (p >= 0 ? " " + Math.round(p) + "%" : "")
                        + (init.getStage() == MCEFApi.Initialization.Stage.DOWNLOADING ? "  (первый раз, подожди)" : "");
            }
            g.drawCenteredString(font, msg, cx + cw / 2, cy + ch / 2 - 4, 0xFFD0D0DC);
        }

        for (Btn b : btns) {
            boolean hov = b.hit(mx, my);
            MenuScreen.roundRect(g, b.x(), b.y(), b.w(), b.h(), 5, hov ? 0xFF3A2C5A : 0xFF2A2040);
            g.drawCenteredString(font, b.label(), b.x() + b.w() / 2, b.y() + (b.h() - 8) / 2, 0xFFFFFFFF);
        }
        super.render(g, mx, my, delta); // адресная строка
    }

    private static String stage(MCEFApi.Initialization.Stage s) {
        return switch (s) {
            case NOT_STARTED -> "подготовка";
            case DOWNLOADING -> "загрузка";
            case EXTRACTING -> "распаковка";
            case INSTALL -> "установка";
            case INITIALIZING -> "запуск";
            case DONE -> "готово";
        };
    }

    private boolean inside(double mx, double my) {
        return mx >= cx && mx < cx + cw && my >= cy && my < cy + ch;
    }

    private MouseButtonEvent shift(MouseButtonEvent e) {
        return new MouseButtonEvent((e.x() - cx) * sc, (e.y() - cy) * sc, e.buttonInfo());
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            for (Btn b : new ArrayList<>(btns)) {
                if (b.hit(mx, my)) {
                    urlBox.setFocused(false);
                    b.run().run();
                    return true;
                }
            }
        }
        if (event.button() == 0 && mx >= wx && mx < wx + ww && my >= wy && my < wy + 5 + 25 && !urlBox.isMouseOver(mx, my)) {
            dragging = true; // тянем окно за верхнюю панель
            grabX = (int) mx - wx;
            grabY = (int) my - wy;
            return true;
        }
        if (inside(mx, my) && browser != null) {
            urlBox.setFocused(false);
            setFocused(null);
            browser.setFocus(true);
            browser.onMouseClicked(shift(event), doubled);
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        if (browser != null) browser.onMouseReleased(shift(event));
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (browser != null && inside(mx, my)) {
            browser.onMouseScrolled((int) ((mx - cx) * sc), (int) ((my - cy) * sc), sy);
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public void mouseMoved(double x, double y) {
        if (browser != null) browser.onMouseMoved((int) ((x - cx) * sc), (int) ((y - cy) * sc));
        super.mouseMoved(x, y);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) {
            offX = (int) event.x() - grabX - (width - ww) / 2;
            offY = (int) event.y() - grabY - (height - wh) / 2;
            return true;
        }
        if (browser != null && !urlBox.isFocused()) {
            browser.onMouseMoved((int) ((event.x() - cx) * sc), (int) ((event.y() - cy) * sc));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (urlBox.isFocused()) {
            if (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
                String u = normalize(urlBox.getValue());
                urlBox.setFocused(false);
                go(u);
                return true;
            }
            return super.keyPressed(event);
        }
        if (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
            onClose();
            return true;
        }
        if (browser != null) {
            browser.onKeyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (browser != null && !urlBox.isFocused()) browser.onKeyReleased(event);
        return super.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!urlBox.isFocused() && browser != null) {
            browser.onCharTyped(event);
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        if (browser != null) browser.setFocus(false);
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** Личный чат с другом. Файл отправляется перетаскиванием в окно игры. Игра идёт дальше. */
public class DirectChatScreen extends Screen {
    private static final int W = 440, H = 270;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());
    private final Screen parent;
    private final String nick;
    private int x0, y0, scroll;
    private static int offX, offY;
    private boolean dragging;
    private int grabX, grabY;
    private EditBox input;

    private record Row(FormattedCharSequence text, int color, DirectChat.Line file) {
    }

    private final List<Row> rows = new ArrayList<>();
    private final List<int[]> fileRects = new ArrayList<>(); // x, y, w, h, индекс строки

    public DirectChatScreen(Screen parent, String nick) {
        super(Component.literal("Чат: " + nick));
        this.parent = parent;
        this.nick = nick;
    }

    public boolean with(String n) {
        return nick.equalsIgnoreCase(n);
    }

    @Override
    protected void init() {
        place();
        input = new EditBox(font, x0 + 12, y0 + H - 50, W - 24 - 80, 18, Component.literal("Сообщение"));
        input.setMaxLength(300);
        input.setHint(Component.literal("Сообщение, Enter — отправить"));
        addRenderableWidget(input);
        setFocused(input);
        input.setFocused(true);
    }

    private void place() {
        x0 = Math.max(-W + 80, Math.min(width - 80, (width - W) / 2 + offX));
        y0 = Math.max(0, Math.min(height - 40, (height - H) / 2 + offY));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x66000000);
    }

    private void send() {
        DirectChat.send(nick, input.getValue());
        input.setValue("");
        scroll = 0;
    }

    private static String size(long b) {
        return b >= 1024 * 1024 ? String.format("%.1f МБ", b / 1048576.0) : Math.max(1, b / 1024) + " КБ";
    }

    private void buildRows() {
        rows.clear();
        int wrap = W - 40;
        for (DirectChat.Line l : DirectChat.lines(nick)) {
            String t = TIME.format(Instant.ofEpochMilli(l.time()));
            if (l.system()) {
                for (var s : font.split(Component.literal(l.text()), wrap)) rows.add(new Row(s, 0xFFFF9090, null));
            } else if (!l.fileName().isEmpty()) {
                String who = l.mine() ? "Ты" : nick;
                String txt = "[" + t + "] " + who + " отправил файл: " + l.fileName() + " (" + size(l.fileSize()) + ")" + (l.mine() ? "" : "  — нажми, чтобы скачать");
                boolean first = true;
                for (var s : font.split(Component.literal(txt), wrap)) {
                    rows.add(new Row(s, l.mine() ? 0xFF9DB4FF : 0xFF7DE0A0, first && !l.mine() ? l : (!l.mine() ? l : null)));
                    first = false;
                }
            } else {
                String who = l.mine() ? "Ты" : nick;
                for (var s : font.split(Component.literal("[" + t + "] " + who + ": " + l.text()), wrap)) {
                    rows.add(new Row(s, l.mine() ? 0xFF9DB4FF : 0xFFFFFFFF, null));
                }
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g, mx, my, delta);
        place();
        input.setX(x0 + 12);
        input.setY(y0 + H - 50);
        DirectChat.unread.remove(nick);
        buildRows();
        int accent = Theme.accent();
        MenuScreen.roundRect(g, x0 - 1, y0 - 1, W + 2, H + 2, 9, 0xFF2C2C3C);
        MenuScreen.roundRect(g, x0, y0, W, H, 8, 0xF0101018);
        var info = Presence.info(nick);
        int dot = info.status().equals("online") ? 0xFF55FF55 : info.status().equals("dnd") ? 0xFFFF5555 : 0xFF808090;
        g.fill(x0 + 12, y0 + 13, x0 + 20, y0 + 21, dot);
        g.drawString(font, nick, x0 + 26, y0 + 12, 0xFFFFFFFF);
        String st = info.status().equals("offline") ? "не в сети" : info.activity();
        g.drawString(font, st, x0 + 26 + font.width(nick) + 8, y0 + 12, 0xFF8890A8);
        boolean hovClose = mx >= x0 + W - 28 && mx < x0 + W - 12 && my >= y0 + 8 && my < y0 + 26;
        MenuScreen.roundRect(g, x0 + W - 28, y0 + 8, 16, 18, 5, hovClose ? 0xFF3A2C5A : 0xFF2A2040);
        g.drawCenteredString(font, "x", x0 + W - 20, y0 + 13, 0xFFFFFFFF);

        int top = y0 + 34, bottom = y0 + H - 58;
        int visible = (bottom - top) / 10;
        int maxScroll = Math.max(0, rows.size() - visible);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        int end = rows.size() - scroll, start = Math.max(0, end - visible);
        fileRects.clear();
        int y = top;
        for (int i = start; i < end; i++) {
            Row r = rows.get(i);
            g.drawString(font, r.text(), x0 + 14, y, r.color());
            if (r.file() != null) fileRects.add(new int[]{x0 + 12, y - 1, W - 24, 10, i});
            y += 10;
        }
        if (rows.isEmpty()) g.drawString(font, "Сообщений пока нет. Напиши первым.", x0 + 14, top, 0xFF8890A8);
        if (maxScroll > 0) {
            int th = bottom - top, bh = Math.max(12, th * visible / rows.size());
            int by = top + (th - bh) * (maxScroll - scroll) / maxScroll;
            g.fill(x0 + W - 8, by, x0 + W - 5, by + bh, accent);
        }

        MenuScreen.roundRect(g, x0 + W - 12 - 74, y0 + H - 50, 74, 18, 5, 0xFF2A2040);
        g.drawCenteredString(font, "Отправить", x0 + W - 12 - 37, y0 + H - 45, 0xFFFFFFFF);
        MenuScreen.roundRect(g, x0 + 12, y0 + H - 26, 120, 16, 5, 0xFF2A2040);
        g.drawCenteredString(font, "Папка файлов", x0 + 72, y0 + H - 22, 0xFFFFFFFF);
        g.drawString(font, "Чтобы отправить файл (до 8 МБ), перетащи его в окно игры.", x0 + 140, y0 + H - 22, 0xFF8890A8);
        super.render(g, mx, my, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double mx = event.x(), my = event.y();
        if (event.button() == 0) {
            if (mx >= x0 + W - 28 && mx < x0 + W - 12 && my >= y0 + 8 && my < y0 + 26) {
                onClose();
                return true;
            }
            if (mx >= x0 + W - 86 && mx < x0 + W - 12 && my >= y0 + H - 50 && my < y0 + H - 32) {
                send();
                return true;
            }
            if (mx >= x0 + 12 && mx < x0 + 132 && my >= y0 + H - 26 && my < y0 + H - 10) {
                net.minecraft.util.Util.getPlatform().openPath(DirectChat.receivedDir());
                return true;
            }
            for (int[] r : fileRects) {
                if (mx >= r[0] && mx < r[0] + r[2] && my >= r[1] && my < r[1] + r[3]) {
                    DirectChat.download(nick, rows.get(r[4]).file());
                    return true;
                }
            }
        }
        if (event.button() == 0 && mx >= x0 && mx < x0 + W && my >= y0 && my < y0 + 32) {
            dragging = true; // тянем окно за заголовок
            grabX = (int) mx - x0;
            grabY = (int) my - y0;
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) {
            offX = (int) event.x() - grabX - (width - W) / 2;
            offY = (int) event.y() - grabY - (height - H) / 2;
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        scroll += (int) Math.signum(sy) * 3;
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (input.isFocused() && (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            send();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        for (Path p : files) DirectChat.sendFile(nick, p);
    }

    @Override
    public void onClose() {
        minecraft.setScreen(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Друзья и группы (окно поверх игры, игра идёт дальше). Режимы: Друзья / Онлайн / Группы. */
public class FriendsScreen extends Screen {
    private static final int W = 450, H = 262;
    private static int mode; // 0 друзья, 1 онлайн, 2 группы
    private static int pickGroup;
    private static int scroll;
    private final Screen parent;
    private int x0, y0;
    private static int offX, offY;
    private boolean dragging;
    private int grabX, grabY;
    private EditBox box, urlBox, keyBox;
    private String notice = "";

    private record Btn(int x, int y, int w, int h, String label, Runnable run) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Btn> btns = new ArrayList<>();
    private final List<Btn> rows = new ArrayList<>(); // строки списка: run = клик по строке

    public FriendsScreen(Screen parent) {
        super(Component.literal("Друзья"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Friends.ensure();
        place();
        box = new EditBox(font, x0 + 16, y0 + 62, 150, 18, Component.literal("Ник"));
        box.setMaxLength(16);
        addRenderableWidget(box);
        Presence.ensure();
        urlBox = new EditBox(font, x0 + 16, y0 + 62, 260, 18, Component.literal("Адрес сервера"));
        urlBox.setMaxLength(200);
        urlBox.setHint(Component.literal("Адрес сервера, например 1.2.3.4:8787"));
        urlBox.setValue(Presence.url);
        addRenderableWidget(urlBox);
        keyBox = new EditBox(font, x0 + 16, y0 + 96, 260, 18, Component.literal("Ключ сервера"));
        keyBox.setMaxLength(100);
        keyBox.setHint(Component.literal("Ключ сервера (пароль)"));
        keyBox.setValue(Presence.key);
        addRenderableWidget(keyBox);
    }

    private void place() {
        x0 = Math.max(-W + 80, Math.min(width - 80, (width - W) / 2 + offX));
        y0 = Math.max(0, Math.min(height - 40, (height - H) / 2 + offY));
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x66000000);
    }

    private Friends.Group sel() {
        pickGroup = Math.floorMod(pickGroup, Friends.groups.size());
        return Friends.groups.get(pickGroup);
    }

    private List<String> listNames(net.minecraft.client.Minecraft mc) {
        return switch (mode) {
            case 0 -> new ArrayList<>(Friends.friends.keySet());
            case 1 -> Friends.online(mc);
            case 4 -> new ArrayList<>(Presence.incoming);
            default -> new ArrayList<>();
        };
    }

    /** Добавить друга: при подключённом сервере сначала уходит заявка, иначе запись только у тебя. */
    private void addFriend(String nick) {
        nick = nick.trim();
        if (nick.isEmpty()) return;
        if (Presence.connected) {
            Presence.sendRequest(nick, m -> notice = m);
        } else {
            Friends.add(nick, sel().name);
            notice = "Сервер не подключён: ник добавлен только у тебя, без подтверждения.";
        }
    }

    private void layout() {
        btns.clear();
        rows.clear();
        String[] modes = {"Друзья (" + Friends.friends.size() + ")", "Онлайн", "Группы (" + Friends.groups.size() + ")", "Сервер",
                "Заявки" + (Presence.incoming.isEmpty() ? "" : " (" + Presence.incoming.size() + ")")};
        int[] order = {0, 4, 1, 2, 3};
        for (int i = 0; i < 5; i++) {
            int k = order[i];
            btns.add(new Btn(x0 + 12 + i * 80, y0 + 10, 76, 18, modes[k], () -> {
                mode = k;
                scroll = 0;
                notice = "";
            }));
        }
        btns.add(new Btn(x0 + W - 28, y0 + 10, 16, 18, "x", this::onClose));
        if (mode == 3) {
            btns.add(new Btn(x0 + 284, y0 + 62, 120, 18, "Подключить", () -> Presence.connect(urlBox.getValue(), keyBox.getValue())));
            btns.add(new Btn(x0 + 284, y0 + 96, 120, 18, "Отключить", Presence::disconnect));
            for (Status s : Status.values()) {
                btns.add(new Btn(x0 + 16 + s.ordinal() * 130, y0 + 146, 124, 18, s.title, () -> Presence.setStatus(s)));
            }
        } else if (mode != 1 && mode != 4) {
            if (mode == 0) {
                btns.add(new Btn(x0 + 172, y0 + 62, 110, 18, "Группа: " + sel().name, () -> pickGroup++));
                btns.add(new Btn(x0 + 288, y0 + 62, 120, 18, Presence.connected ? "Отправить заявку" : "Добавить", () -> {
                    addFriend(box.getValue());
                    box.setValue("");
                }));
            } else {
                btns.add(new Btn(x0 + 172, y0 + 62, 120, 18, "Создать группу", () -> {
                    Friends.addGroup(box.getValue());
                    box.setValue("");
                }));
            }
        }
        var mc = net.minecraft.client.Minecraft.getInstance();
        int total = mode == 2 ? Friends.groups.size() : listNames(mc).size();
        scroll = Math.max(0, Math.min(scroll, Math.max(0, total - 7)));
        int top = y0 + 92;
        for (int i = 0; i < Math.min(7, total - scroll); i++) {
            int idx = scroll + i;
            int ry = top + i * 20;
            if (mode == 0) {
                String n = listNames(mc).get(idx);
                int un = DirectChat.unread.getOrDefault(n, 0);
                if (!Presence.connected || Presence.linked.contains(n)) {
                    btns.add(new Btn(x0 + W - 98, ry, 46, 18, un > 0 ? "Чат (" + un + ")" : "Чат", () -> minecraft.setScreen(new DirectChatScreen(this, n))));
                }
                rows.add(new Btn(x0 + 16, ry, W - 120, 18, n, () -> {
                    Friends.Group cur = Friends.group(Friends.friends.get(n));
                    int ni = (Friends.groups.indexOf(cur) + 1) % Friends.groups.size();
                    Friends.friends.put(n, Friends.groups.get(ni).name);
                    Friends.save();
                }));
                btns.add(new Btn(x0 + W - 48, ry, 32, 18, "x", () -> Friends.remove(n)));
            } else if (mode == 1) {
                String n = listNames(mc).get(idx);
                boolean fr = Friends.isFriend(n);
                rows.add(new Btn(x0 + 16, ry, W - 70, 18, n, () -> {
                }));
                btns.add(new Btn(x0 + W - 66, ry, 50, 18, fr ? "Убрать" : "+ Друг", () -> {
                    if (fr) Friends.remove(n);
                    else addFriend(n);
                }));
            } else if (mode == 4) {
                String n = listNames(mc).get(idx);
                rows.add(new Btn(x0 + 16, ry, W - 170, 18, n, () -> {
                }));
                btns.add(new Btn(x0 + W - 148, ry, 64, 18, "Принять", () -> Presence.respond(n, true)));
                btns.add(new Btn(x0 + W - 80, ry, 64, 18, "Отклонить", () -> Presence.respond(n, false)));
            } else {
                Friends.Group gr = Friends.groups.get(idx);
                rows.add(new Btn(x0 + 16, ry, W - 70, 18, gr.name, () -> {
                    gr.color = (gr.color + 1) % Friends.COLORS.length;
                    Friends.save();
                }));
                btns.add(new Btn(x0 + W - 48, ry, 32, 18, "x", () -> Friends.removeGroup(gr)));
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g, mx, my, delta);
        place();
        box.setX(x0 + 16);
        box.setY(y0 + 62);
        urlBox.setX(x0 + 16);
        urlBox.setY(y0 + 62);
        keyBox.setX(x0 + 16);
        keyBox.setY(y0 + 96);
        layout();
        int accent = Theme.accent();
        MenuScreen.roundRect(g, x0 - 1, y0 - 1, W + 2, H + 2, 9, 0xFF2C2C3C);
        MenuScreen.roundRect(g, x0, y0, W, H, 8, 0xF0101018);
        String hint = switch (mode) {
            case 0 -> "Ник игрока и группа. Клик по имени в списке меняет группу.";
            case 1 -> "Игроки на этом сервере. Нажми «+ Друг», чтобы добавить.";
            case 3 -> "Сервер статусов: друзья видят твой статус, ты видишь их.";
            case 4 -> "Входящие заявки в друзья. Пока не примешь, игрок не видит твой статус и не может писать.";
            default -> "Группы раскрашивают друзей. Клик по группе меняет цвет.";
        };
        g.drawString(font, hint, x0 + 16, y0 + 38, 0xFFB0B0C0);
        box.visible = mode == 0 || mode == 2;
        box.active = box.visible;
        urlBox.visible = mode == 3;
        urlBox.active = urlBox.visible;
        keyBox.visible = mode == 3;
        keyBox.active = keyBox.visible;
        if (mode == 3) {
            g.drawString(font, "Адрес сервера", x0 + 16, y0 + 50, 0xFFD0D0DC);
            g.drawString(font, "Ключ", x0 + 16, y0 + 84, 0xFFD0D0DC);
            g.drawString(font, "Твой статус", x0 + 16, y0 + 134, 0xFFFFFFFF);
            int dot = Presence.connected ? 0xFF55FF55 : 0xFFFF5555;
            g.fill(x0 + 16, y0 + 176, x0 + 24, y0 + 184, dot);
            g.drawString(font, Presence.message, x0 + 30, y0 + 176, 0xFFD0D0DC);
            g.drawString(font, "Друзья видят только твой ник, статус и где ты играешь, и только если ты добавил их в друзья.", x0 + 16, y0 + 196, 0xFF8890A8);
            g.drawString(font, "Свой сервер: java -jar novapresence.jar --port 8787 --key ПАРОЛЬ (jar лежит на GitHub).", x0 + 16, y0 + 208, 0xFF8890A8);
        }
        if (mode == 0 || mode == 2) g.drawString(font, mode == 0 ? "Ник" : "Название группы", x0 + 16, y0 + 50, 0xFFD0D0DC);

        var mc = net.minecraft.client.Minecraft.getInstance();
        if (mode == 1 && mc.getConnection() == null) {
            g.drawString(font, "Ты не на сервере.", x0 + 16, y0 + 96, 0xFFB0B0C0);
        } else if (mode == 4 && Presence.incoming.isEmpty()) {
            g.drawString(font, Presence.connected ? "Новых заявок нет." : "Заявки работают при подключённом сервере (вкладка «Сервер»).", x0 + 16, y0 + 96, 0xFFB0B0C0);
        } else if (mode == 0 && Friends.friends.isEmpty()) {
            g.drawString(font, "Пока никого. Впиши ник выше или добавь из вкладки «Онлайн».", x0 + 16, y0 + 96, 0xFFB0B0C0);
        }
        for (Btn r : rows) {
            boolean hov = r.hit(mx, my);
            MenuScreen.roundRect(g, r.x(), r.y(), r.w(), r.h(), 4, hov ? 0xFF2A2040 : 0xFF181822);
            int col;
            String right = "";
            if (mode == 2) {
                col = Friends.COLORS[Friends.group(r.label()).color];
                right = Friends.COLOR_NAMES[Friends.group(r.label()).color];
            } else {
                String gn = Friends.friends.get(r.label());
                col = gn != null ? Friends.COLORS[Friends.group(gn).color] : 0xFF808090;
                right = gn != null ? gn : "";
                if (mode == 0 && Presence.connected) {
                    var pi = Presence.info(r.label());
                    Status st = pi.status().equals("online") ? Status.ONLINE : pi.status().equals("dnd") ? Status.DND : null;
                    boolean lk = Presence.linked.contains(r.label());
                    String t = !lk ? (Presence.outgoing.contains(r.label()) ? "заявка отправлена" : "не подтверждён")
                            : st == null ? "не в сети" : st.title + (pi.activity().isEmpty() ? "" : " · " + pi.activity());
                    if (!lk) st = null;
                    while (font.width(t) > 190 && t.length() > 4) t = t.substring(0, t.length() - 2) + "…";
                    g.drawString(font, t, r.x() + r.w() - 6 - font.width(t), r.y() + 5, st == null ? 0xFF808090 : st.color);
                    right = "";
                }
            }
            g.fill(r.x() + 5, r.y() + 5, r.x() + 13, r.y() + 13, col);
            g.drawString(font, r.label(), r.x() + 19, r.y() + 5, 0xFFFFFFFF);
            g.drawString(font, right, r.x() + r.w() - 6 - font.width(right), r.y() + 5, col);
        }
        for (Btn b : btns) {
            boolean selBtn = b.y() == y0 + 10 && b.w() == 76 && b.label().startsWith(new String[]{"Друзья", "Онлайн", "Группы", "Сервер", "Заявки"}[mode]);
            boolean hov = b.hit(mx, my);
            MenuScreen.roundRect(g, b.x(), b.y(), b.w(), b.h(), 5, selBtn ? accent : hov ? 0xFF3A2C5A : 0xFF2A2040);
            g.drawCenteredString(font, b.label(), b.x() + b.w() / 2, b.y() + (b.h() - 8) / 2, 0xFFFFFFFF);
        }
        super.render(g, mx, my, delta);
        if (!notice.isEmpty()) g.drawString(font, notice, x0 + 16, y0 + H - 16, 0xFFE0E0A0);
        g.drawCenteredString(font, "Esc: закрыть.", width / 2, y0 + H + 6, 0xFFB0B0C0);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            for (Btn b : new ArrayList<>(btns)) {
                if (b.hit(event.x(), event.y())) {
                    box.setFocused(false);
                    b.run().run();
                    return true;
                }
            }
            for (Btn r : new ArrayList<>(rows)) {
                if (r.hit(event.x(), event.y())) {
                    box.setFocused(false);
                    r.run().run();
                    return true;
                }
            }
        }
        if (event.button() == 0 && mx0(event) >= x0 && mx0(event) < x0 + W && event.y() >= y0 && event.y() < y0 + 34) {
            dragging = true; // тянем окно за верхнюю полосу
            grabX = (int) event.x() - x0;
            grabY = (int) event.y() - y0;
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    private static double mx0(MouseButtonEvent e) {
        return e.x();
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
        scroll = Math.max(0, scroll - (int) Math.signum(sy));
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (box.isFocused() && (event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
            if (mode == 0) addFriend(box.getValue());
            else if (mode == 2) Friends.addGroup(box.getValue());
            box.setValue("");
            return true;
        }
        return super.keyPressed(event);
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

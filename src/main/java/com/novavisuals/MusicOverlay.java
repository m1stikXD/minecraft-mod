package com.novavisuals;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** Оверлей поверх игры (как в Steam): игра продолжает идти, внутри — музыка и сервисы. Открывается Shift + клавиша оверлея. */
public class MusicOverlay extends Screen {
    private int W = 420, H = 250;
    /** Открывает экран браузера. Задаёт Fabric-версия мода, на NeoForge его нет (null). */
    public static java.util.function.Consumer<Screen> browserOpener;
    private static final Feature.Category[] CATS = java.util.Arrays.stream(Feature.Category.values())
            .filter(c -> c != Feature.Category.MODEL && c != Feature.Category.EMOTES && c != Feature.Category.PROFILES
                    && c != Feature.Category.BINDS && c != Feature.Category.THEME).toArray(Feature.Category[]::new);
    private static int cat, setScroll;
    private final java.util.Map<Btn, Feature> featureBtns = new java.util.HashMap<>();
    private static int scroll;
    private int x0, y0;
    private int dragVol = -1, dragVolWin = -1;
    private int dragWin = -1, dragOffX, dragOffY;
    private EditBox idBox;

    /** Окна оверлея: 0 музыка, 1 Spotify, 2 SoundCloud, 3 настройки. Положение и открытость помнятся до выхода из игры. */
    private int cur;
    private static final String[] TITLES = {"Музыка", "Spotify", "SoundCloud", "Настройки мода"};
    private static final boolean[] open = new boolean[4];
    private static final boolean[] placed = new boolean[4];
    private static final int[] wx = new int[4], wy = new int[4];
    private static final List<Integer> zorder = new ArrayList<>();

    private int winW(int id) {
        return id == 3 ? 490 : 420;
    }

    private int winH(int id) {
        return switch (id) {
            case 1 -> 232;
            case 2 -> 172;
            default -> 250;
        };
    }

    private void select(int id) {
        cur = id;
        W = winW(id);
        H = winH(id);
        x0 = wx[id];
        y0 = wy[id];
    }

    private void raise(int id) {
        zorder.remove(Integer.valueOf(id));
        zorder.add(id);
    }

    private void openWin(int id) {
        if (!placed[id]) {
            int n = 0;
            for (boolean o : open) if (o) n++;
            wx[id] = Math.max(0, (width - winW(id)) / 2 + n * 26 - 40);
            wy[id] = Math.max(0, (height - winH(id)) / 2 + n * 26 - 40);
            placed[id] = true;
        }
        open[id] = true;
        raise(id);
    }

    private void clampWin(int id) {
        wx[id] = Math.max(-winW(id) + 80, Math.min(width - 80, wx[id]));
        wy[id] = Math.max(0, Math.min(height - 40, wy[id]));
    }

    /** Верхнее окно под курсором или -1. */
    private int topAt(double mx, double my) {
        for (int i = zorder.size() - 1; i >= 0; i--) {
            int id = zorder.get(i);
            if (open[id] && mx >= wx[id] && mx < wx[id] + winW(id) && my >= wy[id] && my < wy[id] + winH(id)) return id;
        }
        return -1;
    }

    private record Dock(String label, int win, Runnable run) {
    }

    private List<Dock> dock() {
        List<Dock> d = new ArrayList<>();
        d.add(new Dock("Музыка", 0, () -> toggleWin(0)));
        d.add(new Dock("Spotify", 1, () -> toggleWin(1)));
        d.add(new Dock("SoundCloud", 2, () -> toggleWin(2)));
        d.add(new Dock("Браузер", -1, () -> openBrowser(null)));
        d.add(new Dock("Друзья", -1, () -> minecraft.setScreen(new FriendsScreen(this))));
        d.add(new Dock("Настройки", 3, () -> toggleWin(3)));
        return d;
    }

    private void toggleWin(int id) {
        if (open[id]) open[id] = false;
        else openWin(id);
    }

    private int dockX(int i) {
        return (width - 6 * 92) / 2 + i * 92;
    }

    private int dockY() {
        return height - 30;
    }

    private record Btn(int x, int y, int w, int h, String label, Runnable run) {
        boolean hit(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Btn> btns = new ArrayList<>();

    public MusicOverlay() {
        super(Component.literal("Nova Overlay"));
    }

    @Override
    protected void init() {
        MusicPlayer.scan();
        Spotify.load();
        idBox = new EditBox(font, 0, 0, 380, 18, Component.literal("Client ID"));
        idBox.setMaxLength(64);
        idBox.setHint(Component.literal("Spotify Client ID"));
        idBox.setValue(Spotify.clientId);
        addRenderableWidget(idBox);
        for (int id = 0; id < 4; id++) if (open[id]) clampWin(id);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float delta) {
        g.fill(0, 0, width, height, 0x66000000); // лёгкое затемнение, без размытия — игра видна и идёт дальше
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return String.format("%d:%02d", s / 60, s % 60);
    }

    private void layout() {
        btns.clear();
        final int me = cur;
        btns.add(new Btn(x0 + W - 28, y0 + 8, 16, 18, "x", () -> open[me] = false));
        int y = y0 + 38;
        if (cur == 0) {
            btns.add(new Btn(x0 + 16, y + 40, 40, 18, "<<", () -> MusicPlayer.next(-1)));
            btns.add(new Btn(x0 + 60, y + 40, 80, 18, MusicPlayer.playing && !MusicPlayer.paused ? "Пауза" : "Играть", MusicPlayer::toggle));
            btns.add(new Btn(x0 + 144, y + 40, 40, 18, ">>", () -> MusicPlayer.next(1)));
            btns.add(new Btn(x0 + 190, y + 40, 90, 18, "Папка музыки", () -> net.minecraft.util.Util.getPlatform().openPath(MusicPlayer.dir())));
            btns.add(new Btn(x0 + 284, y + 40, 100, 18, "Обновить список", MusicPlayer::scan));
            int rows = Math.min(5, MusicPlayer.tracks.size());
            scroll = Math.max(0, Math.min(scroll, Math.max(0, MusicPlayer.tracks.size() - 5)));
            for (int i = 0; i < rows; i++) {
                int idx = scroll + i;
                btns.add(new Btn(x0 + 16, y + 92 + i * 18, W - 32, 16, "", () -> MusicPlayer.play(idx)));
            }
        } else if (cur == 1) {
            if (Spotify.connected) {
                btns.add(new Btn(x0 + 16, y + 54, 40, 18, "<<", Spotify::previous));
                btns.add(new Btn(x0 + 60, y + 54, 80, 18, Spotify.isPlaying ? "Пауза" : "Играть", Spotify::toggle));
                btns.add(new Btn(x0 + 144, y + 54, 40, 18, ">>", Spotify::next));
                btns.add(new Btn(x0 + W - 116, y + 54, 100, 18, "Выйти", Spotify::logout));
                btns.add(new Btn(x0 + 190, y + 54, 108, 18, "Сайт Spotify", () -> openBrowser("https://open.spotify.com")));
            } else {
                btns.add(new Btn(x0 + 16, y + 52, 160, 18, "Войти через Spotify", () -> Spotify.login(idBox.getValue())));
                btns.add(new Btn(x0 + 16, y + 72, 250, 18, "Открыть сайт Spotify в браузере", () -> openBrowser("https://open.spotify.com")));
            }
        } else if (cur == 2) {
            btns.add(new Btn(x0 + 16, y + 100, 200, 18, "Открыть в браузере оверлея",
                    () -> openBrowser("https://soundcloud.com")));
        } else {
            buildSettings(y);
        }
    }

    private void buildSettings(int y) {
        featureBtns.clear();
        btns.add(new Btn(x0 + 16, y, 24, 18, "<", () -> {
            cat = Math.floorMod(cat - 1, CATS.length);
            setScroll = 0;
        }));
        btns.add(new Btn(x0 + 44, y, 150, 18, CATS[cat].title, () -> {
            cat = (cat + 1) % CATS.length;
            setScroll = 0;
        }));
        btns.add(new Btn(x0 + 198, y, 24, 18, ">", () -> {
            cat = (cat + 1) % CATS.length;
            setScroll = 0;
        }));
        btns.add(new Btn(x0 + W - 16 - 150, y, 150, 18, "Полное меню мода", () -> minecraft.setScreen(new MenuScreen())));
        java.util.List<Feature> list = new java.util.ArrayList<>();
        for (Feature f : Feature.values()) if (f.category == CATS[cat]) list.add(f);
        int rowsTotal = (list.size() + 1) / 2;
        setScroll = Math.max(0, Math.min(setScroll, Math.max(0, rowsTotal - 6)));
        int cw = (W - 32 - 8) / 2;
        for (int r = 0; r < 6 && setScroll + r < rowsTotal; r++) {
            for (int c = 0; c < 2; c++) {
                int i = (setScroll + r) * 2 + c;
                if (i >= list.size()) break;
                Feature f = list.get(i);
                Btn b = new Btn(x0 + 16 + c * (cw + 8), y + 26 + r * 20, cw, 18,
                        f.title + (f.enabled ? ": ВКЛ" : ": ВЫКЛ"), () -> {
                    f.enabled = !f.enabled;
                    Config.save();
                });
                btns.add(b);
                featureBtns.put(b, f);
            }
        }
    }

    private void openBrowser(String url) {
        if (browserOpener == null) return;
        BrowserHome.url = url;
        browserOpener.accept(this);
    }

    private void text(GuiGraphics g, String s, int x, int y, int col) {
        g.drawString(font, s, x, y, col);
    }

    private void bar(GuiGraphics g, int x, int y, int w, double frac) {
        g.fill(x, y, x + w, y + 4, 0xFF2A2040);
        g.fill(x, y, x + (int) (w * Math.max(0, Math.min(1, frac))), y + 4, Theme.accent());
    }

    private void volume(GuiGraphics g, int x, int y, int w, double v) {
        text(g, "Громкость " + Math.round(v * 100) + "%", x, y - 11, 0xFFB0B0C0);
        g.fill(x, y, x + w, y + 4, 0xFF2A2040);
        g.fill(x, y, x + (int) (w * v), y + 4, Theme.accent());
        g.fill(x + (int) (w * v) - 2, y - 3, x + (int) (w * v) + 2, y + 7, 0xFFFFFFFF);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float delta) {
        renderBackground(g, mx, my, delta);
        idBox.visible = false;
        idBox.active = false;
        int hoverWin = topAt(mx, my);
        for (int id : new ArrayList<>(zorder)) {
            if (!open[id]) continue;
            select(id);
            layout();
            drawWindow(g, mx, my, delta, hoverWin == id);
        }
        // нижняя панель с кнопками
        int accent = Theme.accent();
        int dy = dockY();
        boolean overDock = false;
        List<Dock> dk = dock();
        MenuScreen.roundRect(g, dockX(0) - 8, dy - 6, 6 * 92 + 12, 32, 9, 0xE0101018);
        for (int i = 0; i < dk.size(); i++) {
            Dock d = dk.get(i);
            int bx = dockX(i);
            boolean hov = mx >= bx && mx < bx + 88 && my >= dy && my < dy + 20 && hoverWin < 0;
            boolean on = d.win() >= 0 && open[d.win()];
            MenuScreen.roundRect(g, bx, dy, 88, 20, 6, on ? accent : hov ? 0xFF3A2C5A : 0xFF2A2040);
            g.drawCenteredString(font, d.label(), bx + 44, dy + 6, 0xFFFFFFFF);
        }
        String hint = "Shift + " + (Binds.overlay != null ? Binds.overlay.getTranslatedKeyMessage().getString() : "Tab")
                + " или Esc: закрыть оверлей. Окна двигаются за заголовок. Игра идёт дальше.";
        g.drawCenteredString(font, hint, width / 2, 8, 0xFFB0B0C0);
    }

    private void drawWindow(GuiGraphics g, int mx, int my, float delta, boolean top) {
        int tab = cur == 3 ? 5 : cur;
        int accent = Theme.accent();
        MenuScreen.roundRect(g, x0 - 1, y0 - 1, W + 2, H + 2, 9, top ? 0xFF4A3C7A : 0xFF2C2C3C);
        MenuScreen.roundRect(g, x0, y0, W, H, 8, 0xF2101018);
        g.drawString(font, TITLES[cur], x0 + 14, y0 + 13, 0xFFFFFFFF);
        g.fill(x0 + 8, y0 + 30, x0 + W - 8, y0 + 31, 0xFF22222E);
        if (cur == 1) {
            idBox.setX(x0 + 16);
            idBox.setY(y0 + 66);
            idBox.setWidth(W - 32);
            idBox.visible = !Spotify.connected;
            idBox.active = idBox.visible;
        }
        int y = y0 + 38;
        if (tab == 0) {
            String cur = MusicPlayer.current();
            text(g, cur.isEmpty() ? "Ничего не играет" : "Играет: " + cur, x0 + 16, y, 0xFFFFFFFF);
            text(g, time(MusicPlayer.posMs) + " / " + time(MusicPlayer.totalMs), x0 + W - 16 - font.width("0:00 / 0:00"), y, 0xFFB0B0C0);
            bar(g, x0 + 16, y + 14, W - 32, MusicPlayer.totalMs > 0 ? (double) MusicPlayer.posMs / MusicPlayer.totalMs : 0);
            volume(g, x0 + 16, y + 78 - 14 + 14, 150, MusicPlayer.volume);
            if (MusicPlayer.tracks.isEmpty()) {
                text(g, "Положи .mp3, .ogg или .wav в папку музыки и нажми «Обновить список».", x0 + 16, y + 100, 0xFFB0B0C0);
            }
            if (!MusicPlayer.error.isEmpty()) text(g, MusicPlayer.error, x0 + 16, y + 206 - 14, 0xFFFF7070);
        } else if (tab == 1) {
            text(g, "Spotify", x0 + 16, y, 0xFFFFFFFF);
            if (Spotify.connected) {
                String t = Spotify.title.isEmpty() ? "Ничего не играет" : Spotify.title + (Spotify.artist.isEmpty() ? "" : " — " + Spotify.artist);
                text(g, t, x0 + 16, y + 16, 0xFFFFFFFF);
                bar(g, x0 + 16, y + 34, W - 32, Spotify.duration > 0 ? (double) Spotify.progress / Spotify.duration : 0);
                text(g, time(Spotify.progress) + " / " + time(Spotify.duration), x0 + 16, y + 40 - 2 + 38, 0xFFB0B0C0);
                if (Spotify.volume >= 0) volume(g, x0 + 16, y + 114, 150, Spotify.volume / 100.0);
                text(g, Spotify.status, x0 + 16, y + 140, 0xFFB0B0C0);
                text(g, "Музыка играет в самом приложении Spotify, здесь только управление.", x0 + 16, y + 156, 0xFF8890A8);
            } else {
                String[] info = {
                        "1. Создай бесплатное приложение на developer.spotify.com/dashboard.",
                        "2. Redirect URI: " + Spotify.REDIRECT,
                        "3. Вставь Client ID в поле выше и нажми «Войти».",
                        "Управление работает только с Spotify Premium. Приложение Spotify",
                        "должно быть запущено на ПК или телефоне."};
                text(g, "Нужен свой Client ID (пароль от Spotify мод не видит):", x0 + 16, y + 14, 0xFFB0B0C0);
                for (int i = 0; i < info.length; i++) text(g, info[i], x0 + 16, y + 96 + i * 12, 0xFF8890A8);
                text(g, Spotify.status, x0 + 190, y + 56, 0xFFD0D0DC);
            }
        } else if (tab == 2) {
            text(g, "SoundCloud", x0 + 16, y, 0xFFFFFFFF);
            String[] info = {
                    "Своего входа через API у SoundCloud нет: новым разработчикам он не выдаётся.",
                    "Зато можно открыть сайт SoundCloud во встроенном браузере и войти там",
                    "как обычно. Музыка продолжит играть, даже если закрыть оверлей.",
                    "Не работает на NeoForge (там браузера нет)."};
            for (int i = 0; i < info.length; i++) text(g, info[i], x0 + 16, y + 20 + i * 12, 0xFFB0B0C0);
            if (browserOpener == null) text(g, "В этой версии мода браузера нет.", x0 + 16, y + 76, 0xFFFF9090);
        } else if (tab == 4) {
            text(g, "Друзья и группы", x0 + 16, y, 0xFFFFFFFF);
            String[] info = {"Список друзей с цветными группами. Друзья онлайн видны в блоке",
                    "статистики, а когда друг заходит на сервер, мелькает уведомление.",
                    "Список хранится только у тебя и ни с кем не синхронизируется."};
            for (int i = 0; i < info.length; i++) text(g, info[i], x0 + 16, y + 20 + i * 12, 0xFFB0B0C0);
            Presence.ensure();
            text(g, "Твой статус:", x0 + 16, y + 106, 0xFFFFFFFF);
            text(g, Presence.connected ? "Друзья его видят (сервер подключён)." : "Сервер статусов не подключён: друзья его не увидят. Настрой во вкладке «Сервер» списка друзей.", x0 + 16, y + 146, 0xFFB0B0C0);
            text(g, "«Не беспокоить» ещё и глушит уведомления мода.", x0 + 16, y + 158, 0xFFB0B0C0);
        } else if (tab == 5) {
            Feature hover = null;
            for (var e : featureBtns.entrySet()) if (top && e.getKey().hit(mx, my)) hover = e.getValue();
            String d = hover != null ? hover.desc : "Наведи на функцию, чтобы увидеть описание. Клик включает или выключает. Ползунки и цвета есть в полном меню.";
            int ly = y + 26 + 6 * 20 + 2;
            for (var line : font.split(Component.literal(d), W - 32)) {
                if (ly > y0 + H - 12) break;
                g.drawString(font, line, x0 + 16, ly, 0xFFB0B0C0);
                ly += 10;
            }
        } else {
            text(g, "Браузер", x0 + 16, y, 0xFFFFFFFF);
            String[] info = browserOpener == null
                    ? new String[]{"Встроенный браузер есть только в версии мода для Fabric."}
                    : new String[]{"Настоящий браузер на Chromium поверх игры. Это не Firefox:",
                    "его движок нельзя встроить в игру. При первом запуске он докачает",
                    "около 100-200 МБ, дальше работает без загрузок."};
            for (int i = 0; i < info.length; i++) text(g, info[i], x0 + 16, y + 20 + i * 12, 0xFFB0B0C0);
        }

        for (Btn b : btns) {
            boolean sel = false;
            boolean hov = top && b.hit(mx, my);
            if (b.label().isEmpty()) {
                int idx = scroll + (b.y() - (y + 92)) / 18;
                boolean curRow = idx == MusicPlayer.index && MusicPlayer.playing;
                MenuScreen.roundRect(g, b.x(), b.y(), b.w(), b.h(), 4, curRow ? 0xFF3A2C5A : hov ? 0xFF2A2040 : 0xFF181822);
                if (idx < MusicPlayer.tracks.size()) {
                    String nm = MusicPlayer.name(idx);
                    while (font.width(nm) > b.w() - 12 && nm.length() > 3) nm = nm.substring(0, nm.length() - 2);
                    g.drawString(font, (curRow ? "> " : "") + nm, b.x() + 6, b.y() + 4, curRow ? accent : 0xFFD0D0DC);
                }
                continue;
            }
            Feature ft = featureBtns.get(b);
            boolean on = (tab == 5 && ft != null && ft.enabled)
                    || (tab == 4 && b.w() == 144 && b.label().equals(Status.current.title));
            MenuScreen.roundRect(g, b.x(), b.y(), b.w(), b.h(), 5, sel ? accent : on ? 0xFF3A2C5A : hov ? 0xFF3A2C5A : 0xFF2A2040);
            if (on) g.fill(b.x() + 2, b.y() + 4, b.x() + 4, b.y() + b.h() - 4, accent);
            g.drawCenteredString(font, b.label(), b.x() + b.w() / 2, b.y() + (b.h() - 8) / 2, 0xFFFFFFFF);
        }
        if (cur == 1 && idBox.visible) idBox.render(g, mx, my, delta);
    }

    private boolean volumeArea(double mx, double my, int y) {
        return mx >= x0 + 13 && mx <= x0 + 169 && my >= y - 4 && my <= y + 8;
    }

    private int volY() {
        return cur == 0 ? y0 + 38 + 78 : y0 + 38 + 114;
    }

    private void setVol(double mx, boolean commit) {
        double v = Math.max(0, Math.min(1, (mx - (x0 + 16)) / 150.0));
        if (cur == 0) {
            MusicPlayer.volume = (float) v;
        } else if (commit) {
            Spotify.setVolume((int) Math.round(v * 100));
        } else {
            Spotify.volume = (int) Math.round(v * 100);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x(), my = event.y();
        if (event.button() != 0) return true;
        // нижняя панель
        List<Dock> dk = dock();
        for (int i = 0; i < dk.size(); i++) {
            int bx = dockX(i);
            if (mx >= bx && mx < bx + 88 && my >= dockY() && my < dockY() + 20) {
                idBox.setFocused(false);
                dk.get(i).run().run();
                return true;
            }
        }
        int hit = topAt(mx, my);
        if (hit < 0) {
            idBox.setFocused(false);
            return true;
        }
        raise(hit);
        select(hit);
        layout();
        for (Btn b : new ArrayList<>(btns)) {
            if (b.hit(mx, my)) {
                idBox.setFocused(false);
                b.run().run();
                return true;
            }
        }
        if (cur == 1 && idBox.visible && mx >= idBox.getX() && mx < idBox.getX() + idBox.getWidth()
                && my >= idBox.getY() && my < idBox.getY() + idBox.getHeight()) {
            setFocused(idBox);
            idBox.setFocused(true);
            idBox.mouseClicked(event, doubleClick);
            return true;
        }
        idBox.setFocused(false);
        if ((cur == 0 || (cur == 1 && Spotify.connected && Spotify.volume >= 0)) && volumeArea(mx, my, volY())) {
            dragVol = cur;
            dragVolWin = cur;
            setVol(mx, false);
            return true;
        }
        if (my < y0 + 30) { // заголовок: тянем окно
            dragWin = hit;
            dragOffX = (int) mx - x0;
            dragOffY = (int) my - y0;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragWin >= 0) {
            wx[dragWin] = (int) event.x() - dragOffX;
            wy[dragWin] = (int) event.y() - dragOffY;
            clampWin(dragWin);
            return true;
        }
        if (dragVol >= 0) {
            select(dragVolWin);
            setVol(event.x(), false);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragVol == 1) {
            select(1);
            setVol(event.x(), true);
        }
        dragVol = -1;
        dragWin = -1;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        int hit = topAt(mx, my);
        if (hit == 0) {
            scroll = Math.max(0, Math.min(Math.max(0, MusicPlayer.tracks.size() - 5), scroll - (int) Math.signum(sy)));
            return true;
        }
        if (hit == 3) {
            setScroll = Math.max(0, setScroll - (int) Math.signum(sy));
            return true;
        }
        return super.mouseScrolled(mx, my, sx, sy);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!idBox.isFocused() && event.key() == org.lwjgl.glfw.GLFW.GLFW_KEY_TAB && (event.modifiers() & 1) != 0) {
            onClose();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Spotify.clientId = idBox.getValue().trim();
        Spotify.save();
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}

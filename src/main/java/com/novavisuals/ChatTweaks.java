package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/** Правки входящих сообщений чата (только на экране игрока). */
public final class ChatTweaks {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static String lastText = "";
    private static long lastAt;

    /** true, если такое же сообщение только что уже было (и включён фильтр повторов). */
    public static boolean isDuplicate(Component msg) {
        if (!Feature.CHAT_SPAM.enabled || msg == null) return false;
        String plain = msg.getString().replaceFirst("^\\[\\d\\d:\\d\\d\\] ", "");
        long now = System.currentTimeMillis();
        boolean dup = plain.equals(lastText) && now - lastAt < 10_000;
        lastText = plain;
        lastAt = now;
        return dup;
    }

    /** Добавляет время и подсветку к сообщению. */
    public static Component decorate(Component msg) {
        if (msg == null) return null;
        String plain = msg.getString();
        Component out = msg;
        Minecraft mc = Minecraft.getInstance();
        if (Feature.CHAT_SELF.enabled && mc.player != null && plain.contains(mc.player.getName().getString())) {
            out = out.copy().withStyle(s -> s.withColor(0xFFD966));
        }
        if (Feature.CHAT_TIME.enabled) {
            out = Component.literal("§7[" + LocalTime.now().format(FMT) + "] §r").append(out);
        }
        return out;
    }
}

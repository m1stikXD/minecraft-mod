package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Фиксация камеры: пока включена, мышь не поворачивает обзор. */
public final class CameraLock {
    public static boolean locked;

    public static void toggle(Minecraft mc) {
        if (!Feature.CAM_LOCK.enabled || mc.player == null) return;
        locked = !locked;
        mc.player.displayClientMessage(Component.literal(locked ? "§a[Nova] камера зафиксирована" : "§e[Nova] камера свободна"), true);
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || !Feature.CAM_LOCK.enabled) locked = false;
    }
}

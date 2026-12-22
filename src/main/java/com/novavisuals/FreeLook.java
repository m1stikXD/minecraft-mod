package com.novavisuals;

import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;

/** Свободный обзор как в Rust: пока зажат Alt, камера крутится вокруг персонажа, а он продолжает смотреть и идти прежним курсом. */
public final class FreeLook {
    public static boolean active;
    public static float yaw, pitch;
    private static CameraType prev;

    public static void tick(Minecraft mc, boolean down) {
        boolean want = down && Feature.FREE_LOOK.enabled && mc.player != null && mc.screen == null && !Emotes.previewing();
        if (want && !active) {
            active = true;
            yaw = mc.player.getYRot();
            pitch = mc.player.getXRot();
            if (mc.options.getCameraType() == CameraType.FIRST_PERSON) {
                prev = CameraType.FIRST_PERSON;
                mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            }
        } else if (!want && active) {
            active = false;
            if (prev != null) {
                if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) mc.options.setCameraType(prev);
                prev = null;
            }
        }
    }

    /** Движение мыши (в тех же единицах, что и Entity.turn). */
    public static void turn(double dYaw, double dPitch) {
        yaw += (float) dYaw * 0.15f;
        pitch = Math.max(-90f, Math.min(90f, pitch + (float) dPitch * 0.15f));
    }
}

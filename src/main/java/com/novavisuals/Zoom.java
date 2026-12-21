package com.novavisuals;

import net.minecraft.client.Minecraft;

/** Зум: пока зажата клавиша, поле зрения плавно уменьшается, потом возвращается. */
public final class Zoom {
    private static boolean zooming;
    private static double curFov, origFov, origSens;
    private static final int ZOOM_FOV = 30;

    public static void tick(Minecraft mc, boolean keyDown) {
        boolean want = Feature.ZOOM.enabled && keyDown && mc.player != null && mc.screen == null;
        var fov = mc.options.fov();
        var sens = mc.options.sensitivity();
        if (want && !zooming) {
            zooming = true;
            origFov = fov.get();
            origSens = sens.get();
            curFov = origFov;
        }
        if (!zooming) return;
        double target = want ? Math.min(ZOOM_FOV, origFov) : origFov;
        curFov += (target - curFov) * (Feature.ZOOM_SMOOTH.enabled ? 0.45 : 1.0);
        if (Math.abs(target - curFov) < 0.6) curFov = target;
        fov.set((int) Math.round(curFov));
        sens.set(Feature.ZOOM_SENS.enabled ? Math.max(0.0, Math.min(1.0, origSens * (curFov / origFov))) : origSens);
        if (!want && curFov == origFov) {
            fov.set((int) Math.round(origFov));
            sens.set(origSens);
            zooming = false;
        }
    }
}

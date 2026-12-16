package com.novavisuals;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = NovaVisuals.ID, value = Dist.CLIENT)
public final class ClientEvents {
    private static boolean wasOnGround = true;

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        while (ModBusEvents.MENU_KEY.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new MenuScreen());
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) return;

        boolean onGround = player.onGround();
        if (Feature.JUMP_CIRCLES.enabled && wasOnGround && !onGround && player.getDeltaMovement().y > 0) {
            for (int i = 0; i < 32; i++) {
                double a = Math.PI * 2 * i / 32;
                mc.level.addParticle(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 0.05, player.getZ(),
                        Math.cos(a) * 0.12, 0, Math.sin(a) * 0.12);
            }
        }
        wasOnGround = onGround;

        if (Feature.TRAILS.enabled && player.getDeltaMovement().horizontalDistanceSqr() > 0.005) {
            mc.level.addParticle(ParticleTypes.WITCH, player.getX(), player.getY() + 0.1, player.getZ(), 0, 0, 0);
        }
    }

    // Меняется только картинка на твоём экране, сервер об этом не знает.
    @SubscribeEvent
    public static void renderTick(TickEvent.RenderTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.START && Feature.ALWAYS_DAY.enabled && mc.level != null) {
            mc.level.setDayTime(6000);
        }
    }

    @SubscribeEvent
    public static void attack(AttackEntityEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (!Feature.HIT_PARTICLES.enabled || mc.level == null || event.getEntity() != mc.player) return;
        Entity target = event.getTarget();
        for (int i = 0; i < 20; i++) {
            mc.level.addParticle(ParticleTypes.FIREWORK,
                    target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                    (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4);
        }
    }

    @SubscribeEvent
    public static void fog(ViewportEvent.ComputeFogColor event) {
        if (!Feature.PINK_FOG.enabled) return;
        event.setRed(0.55f);
        event.setGreen(0.35f);
        event.setBlue(0.85f);
    }
}

package com.novavisuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.lwjgl.glfw.GLFW;

public class NovaVisuals implements ClientModInitializer {
    public static final String ID = "novavisuals";

    private static KeyMapping menuKey;
    private static boolean wasOnGround = true;

    @Override
    public void onInitializeClient() {
        Config.load();
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.menu",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"))));

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "hud"),
                (graphics, delta) -> Hud.render(graphics, graphics.guiWidth(), graphics.guiHeight()));

        ClientTickEvents.END_CLIENT_TICK.register(NovaVisuals::tick);

        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (Feature.HIT_PARTICLES.enabled && level.isClientSide()) {
                for (int i = 0; i < 20; i++) {
                    level.addParticle(ParticleTypes.FIREWORK,
                            target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                            (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4);
                }
            }
            return InteractionResult.PASS;
        });
    }

    private static void tick(Minecraft mc) {
        while (menuKey.consumeClick()) {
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
}

package com.novavisuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.ResourcePackActivationType;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;
import com.novavisuals.mixin.MinecraftAccessor;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AnvilScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import org.lwjgl.glfw.GLFW;

public class NovaVisuals implements ClientModInitializer {
    public static final String ID = "novavisuals";

    private static KeyMapping menuKey, zoomKey, editorKey, profileKey, lockKey, emoteKey, freeLookKey, overlayKey;
    private static boolean wasOnGround = true;

    @Override
    public void onInitializeClient() {
        Config.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.menu",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, cat));
        zoomKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.zoom",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, cat));
        editorKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.editor",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));
        profileKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.profile",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, cat));
        lockKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.lock",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat));
        emoteKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.emote",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, cat));
        freeLookKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.freelook",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, cat));
        overlayKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.novavisuals.overlay",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_TAB, cat));
        Binds.overlay = overlayKey;
        MusicOverlay.browserOpener = s -> Minecraft.getInstance().setScreen(new BrowserOverlay(s));
        Binds.freeLook = freeLookKey;
        Binds.emote = emoteKey;
        Binds.lock = lockKey;
        Binds.menu = menuKey;
        Binds.zoom = zoomKey;
        Binds.editor = editorKey;
        Binds.profile = profileKey;

        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?>) {
                net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.afterRender(screen)
                        .register((s, graphics, mx, my, delta) -> ShulkerPreview.render(graphics, s, mx, my));
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseScroll(screen)
                        .register((s, mx, my, hs, vs) -> !FastInventory.onScroll(Minecraft.getInstance(), s, vs));
            }
        });

        HudElementRegistry.replaceElement(net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements.CROSSHAIR,
                original -> (graphics, delta) -> {
                    if (Crosshair.replaces()) Crosshair.draw(graphics, graphics.guiWidth(), graphics.guiHeight());
                    else original.render(graphics, delta);
                });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "hud"),
                (graphics, delta) -> Hud.render(graphics, graphics.guiWidth(), graphics.guiHeight()));

        HudElementRegistry.addFirst(Identifier.fromNamespaceAndPath(ID, "skygrade"),
                (graphics, delta) -> SkyGrade.render(graphics));
        ClientTickEvents.START_CLIENT_TICK.register(NovaVisuals::invMove);
        ClientTickEvents.START_CLIENT_TICK.register(NovaVisuals::fastExp);
        ClientTickEvents.START_CLIENT_TICK.register(Optimizer::tick);
        ClientTickEvents.END_CLIENT_TICK.register(NovaVisuals::tick);

        AttackEntityCallback.EVENT.register((player, level, hand, target, hit) -> {
            if (level.isClientSide()) {
                PudgeHook.onAttack(target);
                SoundSettings.onAttack(player, target);
            }
            if (Feature.HIT_PARTICLES.enabled && level.isClientSide()) {
                for (int i = 0; i < 20; i++) {
                    level.addAlwaysVisibleParticle(ParticleTypes.FIREWORK,
                            target.getX(), target.getY() + target.getBbHeight() / 2, target.getZ(),
                            (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4, (Math.random() - 0.5) * 0.4);
                }
            }
            return InteractionResult.PASS;
        });
    }

    /** Ходьба с открытым инвентарём. Выключена по умолчанию, включается в меню. */
    private static void invMove(Minecraft mc) {
        if (!Feature.INV_MOVE.enabled || mc.player == null) return;
        var screen = mc.screen;
        boolean ok = screen instanceof MenuScreen
                || (screen instanceof AbstractContainerScreen<?>
                && !(screen instanceof AnvilScreen) && !(screen instanceof CreativeModeInventoryScreen));
        if (!ok) return;
        KeyMapping[] keys = {mc.options.keyUp, mc.options.keyDown, mc.options.keyLeft, mc.options.keyRight,
                mc.options.keyJump, mc.options.keyShift, mc.options.keySprint};
        for (KeyMapping k : keys) {
            InputConstants.Key bound = KeyBindingHelper.getBoundKeyOf(k);
            if (bound.getType() == InputConstants.Type.KEYSYM) {
                k.setDown(InputConstants.isKeyDown(mc.getWindow(), bound.getValue()));
            }
        }
        // Двойное нажатие вперёд мод не видит, поэтому включаем бег сам, пока зажат «вперёд».
        var p = mc.player;
        if (mc.options.keyUp.isDown() && !p.isUsingItem() && !p.horizontalCollision
                && (p.getFoodData().getFoodLevel() > 6 || p.getAbilities().mayfly)) {
            p.setSprinting(true);
        }
    }

    /** Убирает паузу между бросками бутылок опыта, пока ты сам держишь кнопку использования. */
    private static void fastExp(Minecraft mc) {
        if (!Feature.FAST_EXP.enabled || mc.player == null || mc.screen != null) return;
        if (mc.options.keyUse.isDown() && (mc.player.getMainHandItem().is(Items.EXPERIENCE_BOTTLE)
                || mc.player.getOffhandItem().is(Items.EXPERIENCE_BOTTLE))) {
            ((MinecraftAccessor) mc).novavisuals$setRightClickDelay(0);
        }
    }

    private static void tick(Minecraft mc) {
        Zoom.tick(mc, zoomKey.isDown());
        RenderTweaks.tick(mc);
        FastInventory.tick(mc);
        CameraLock.tick(mc);
        FreeLook.tick(mc, freeLookKey.isDown());
        Emotes.tick(mc);
        while (emoteKey.consumeClick()) {
            if (mc.screen == null) Emotes.playSelected();
        }
        while (overlayKey.consumeClick()) {
            if (mc.screen == null && mc.player != null && mc.options.keyShift.isDown()) mc.setScreen(new MusicOverlay());
        }
        while (lockKey.consumeClick()) CameraLock.toggle(mc);
        StorageLabels.tick(mc);
        while (editorKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new HudEditor(null));
        }
        while (profileKey.consumeClick()) Profiles.cycleAndLoad(1);
        PudgeHook.tick(mc);
        KillEffects.tick(mc);
        while (menuKey.consumeClick()) {
            if (mc.screen == null) mc.setScreen(new MenuScreen());
        }
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || mc.isPaused()) return;

        boolean onGround = player.onGround();
        if (Feature.JUMP_CIRCLES.enabled && wasOnGround && !onGround && player.getDeltaMovement().y > 0) {
            for (int i = 0; i < 32; i++) {
                double a = Math.PI * 2 * i / 32;
                mc.level.addAlwaysVisibleParticle(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 0.05, player.getZ(),
                        Math.cos(a) * 0.12, 0, Math.sin(a) * 0.12);
            }
        }
        wasOnGround = onGround;

        if (Feature.TRAILS.enabled && player.getDeltaMovement().horizontalDistanceSqr() > 0.005) {
            mc.level.addAlwaysVisibleParticle(ParticleTypes.WITCH, player.getX(), player.getY() + 0.1, player.getZ(), 0, 0, 0);
        }
    }
}

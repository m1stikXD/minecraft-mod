package com.novavisuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

/**
 * Быстрый инвентарь как в Mouse Tweaks: Shift + зажатая левая кнопка + движение по ячейкам.
 * За такт делается не больше одного обычного Shift-клика, ничего не автоматизируется.
 */
public final class FastInventory {
    private static final Set<Integer> DONE = new HashSet<>();
    private static boolean wasDown, armed;

    public static void tick(Minecraft mc) {
        boolean ok = Feature.FAST_INV.enabled && mc.player != null && mc.gameMode != null
                && mc.screen instanceof AbstractContainerScreen<?> && !(mc.screen instanceof CreativeModeInventoryScreen);
        boolean down = ok && GLFW.glfwGetMouseButton(mc.getWindow().handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;
        if (!down) {
            wasDown = false;
            armed = false;
            DONE.clear();
            return;
        }
        AbstractContainerScreen<?> sc = (AbstractContainerScreen<?>) mc.screen;
        Slot slot = sc.getSlotUnderMouse();
        if (!wasDown) { // момент нажатия: обычный Shift-клик по этой ячейке сделала сама игра
            wasDown = true;
            boolean shift = InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_LEFT_SHIFT)
                    || InputConstants.isKeyDown(mc.getWindow(), GLFW.GLFW_KEY_RIGHT_SHIFT);
            armed = shift && sc.getMenu().getCarried().isEmpty();
            if (slot != null) DONE.add(slot.index);
            return;
        }
        if (!armed || slot == null || !slot.hasItem() || !sc.getMenu().getCarried().isEmpty()) return;
        if (DONE.add(slot.index)) {
            mc.gameMode.handleInventoryMouseClick(sc.getMenu().containerId, slot.index, 0, ClickType.QUICK_MOVE, mc.player);
        }
    }
}

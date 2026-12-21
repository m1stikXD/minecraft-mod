package com.novavisuals;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.item.ItemStack;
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
        Slot slot = ((com.novavisuals.mixin.ContainerScreenAccessor) sc).novavisuals$hoveredSlot();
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

    private static void click(Minecraft mc, AbstractContainerScreen<?> sc, Slot slot, int button) {
        mc.gameMode.handleInventoryMouseClick(sc.getMenu().containerId, slot.index, button, ClickType.PICKUP, mc.player);
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return ItemStack.isSameItemSameComponents(a, b);
    }

    /** Колесо мыши над ячейкой. Возвращает true, если событие обработано. */
    public static boolean onScroll(Minecraft mc, Screen screen, double dy) {
        if (!Feature.MT_SCROLL.enabled || dy == 0 || mc.player == null || mc.gameMode == null) return false;
        if (!(screen instanceof AbstractContainerScreen<?> sc) || screen instanceof CreativeModeInventoryScreen) return false;
        if (!sc.getMenu().getCarried().isEmpty()) return false;
        Slot h = ((com.novavisuals.mixin.ContainerScreenAccessor) sc).novavisuals$hoveredSlot();
        if (h == null || h instanceof ResultSlot || !h.hasItem()) return false;
        boolean up = (dy > 0) != Feature.MT_SCROLL_INVERT.enabled;
        boolean hoverPlayer = h.container instanceof Inventory;
        ItemStack hs = h.getItem();

        if (up) { // один предмет из ячейки в другую часть окна
            Slot target = null;
            for (Slot s : sc.getMenu().slots) {
                if (s == h || s instanceof ResultSlot || (s.container instanceof Inventory) == hoverPlayer || !s.mayPlace(hs)) continue;
                if (s.hasItem()) {
                    ItemStack t = s.getItem();
                    if (same(t, hs) && t.getCount() < Math.min(t.getMaxStackSize(), s.getMaxStackSize(t))) {
                        target = s;
                        break;
                    }
                } else if (target == null) {
                    target = s;
                }
            }
            if (target == null) return false;
            click(mc, sc, h, 0);
            click(mc, sc, target, 1);
            click(mc, sc, h, 0);
            return true;
        }
        // вниз: подтянуть один такой же предмет из другой части окна в эту ячейку
        if (hs.getCount() >= hs.getMaxStackSize()) return false;
        for (Slot s : sc.getMenu().slots) {
            if (s == h || s instanceof ResultSlot || (s.container instanceof Inventory) == hoverPlayer || !s.hasItem()) continue;
            if (!same(s.getItem(), hs)) continue;
            click(mc, sc, s, 0);
            click(mc, sc, h, 1);
            click(mc, sc, s, 0);
            return true;
        }
        return false;
    }
}

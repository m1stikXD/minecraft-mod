package com.novavisuals.mixin;

import com.novavisuals.ChatTweaks;
import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Правки чата: время, подсветка ника, фильтр повторов. require = 0, чтобы при несовпадении версии игра не падала. */
@Mixin(ChatComponent.class)
public class ChatMixin {
    private static final String ADD = "addMessage(Lnet/minecraft/network/chat/Component;"
            + "Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V";

    @Inject(method = ADD, at = @At("HEAD"), cancellable = true, require = 0)
    private void novavisuals$filter(Component message, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        if (ChatTweaks.isDuplicate(message)) ci.cancel();
    }

    @ModifyVariable(method = ADD, at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private Component novavisuals$decorate(Component message) {
        return ChatTweaks.decorate(message);
    }
}

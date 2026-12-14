package dev.aurora.client.v121.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Chat timestamps: prefixes each new chat line with the time. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
	@ModifyArg(
			method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
			at = @At(value = "INVOKE", target = "Lnet/minecraft/client/GuiMessage;<init>(ILnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V"),
			index = 1)
	private Component aurora$timestamp(Component contents) {
		AuroraCore core = AuroraCore.get();
		if (core == null || !core.config.chat.timestamps) return contents;
		return Component.literal(core.chat.timestamp(core.config.chat.twentyFourHour)).withStyle(ChatFormatting.GRAY).append(contents);
	}
}

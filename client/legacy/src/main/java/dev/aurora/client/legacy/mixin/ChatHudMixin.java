package dev.aurora.client.legacy.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.gui.hud.ChatHud;
import net.minecraft.text.LiteralText;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Chat timestamps and stacking. 1.8.9's chat can replace a line by id, so a repeated
 * message replaces the previous one with a "(x3)" count instead of adding a line.
 */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
	@Shadow
	public abstract void addMessage(Text message, int messageId);

	@Unique
	private static int aurora$nextId = 0x41750000;
	@Unique
	private static int aurora$lastId;

	@Inject(method = "addMessage(Lnet/minecraft/text/Text;)V", at = @At("HEAD"), cancellable = true)
	private void aurora$addMessage(Text message, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core == null || message == null) return;
		core.onChat(message.asUnformattedString()); // AutoGG
		boolean ts = core.config.chat.timestamps, stack = core.config.chat.stackRepeats;
		if (!ts && !stack) return;

		int count = core.chat.repeatCount(message.asUnformattedString());
		Text out = message.copy();
		if (stack && count > 1) out.append(new LiteralText(" \u00a77(x" + count + ")"));
		if (ts) out = new LiteralText("\u00a77" + core.chat.timestamp(core.config.chat.twentyFourHour) + "\u00a7r").append(out);

		int id;
		if (stack && count > 1) {
			id = aurora$lastId; // replaces the previous copy of this message
		} else {
			id = aurora$nextId++;
			if (aurora$nextId > 0x417FFFFF) aurora$nextId = 0x41750000;
			aurora$lastId = id;
		}
		addMessage(out, id);
		ci.cancel();
	}
}

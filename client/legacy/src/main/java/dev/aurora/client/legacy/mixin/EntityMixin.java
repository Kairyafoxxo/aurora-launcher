package dev.aurora.client.legacy.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: while it's on, mouse movement turns the camera instead of the player. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "increaseTransforms", at = @At("HEAD"), cancellable = true)
	private void aurora$freelook(float yaw, float pitch, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core == null || !core.freelook.active() || (Object) this != MinecraftClient.getInstance().player) return;
		// 1.8.9 subtracts pitch: moving the mouse up looks up.
		core.freelook.turn(yaw * 0.15F, -pitch * 0.15F);
		ci.cancel();
	}
}

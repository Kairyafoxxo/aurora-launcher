package dev.aurora.client.modern.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook: while it's on, mouse movement turns the camera instead of the player. */
@Mixin(Entity.class)
public abstract class EntityMixin {
	@Inject(method = "turn", at = @At("HEAD"), cancellable = true)
	private void aurora$freelook(double yRot, double xRot, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core == null || !core.freelook.active() || (Object) this != Minecraft.getInstance().player) return;
		core.freelook.turn((float) yRot * 0.15F, (float) xRot * 0.15F);
		ci.cancel();
	}
}

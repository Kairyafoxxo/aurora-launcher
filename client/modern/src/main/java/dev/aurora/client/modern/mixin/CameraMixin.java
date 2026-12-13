package dev.aurora.client.modern.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Freelook: point the camera where the player is looking around, not where they face. */
@Mixin(Camera.class)
public abstract class CameraMixin {
	@ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 0)
	private float aurora$yaw(float yRot) {
		AuroraCore core = AuroraCore.get();
		return core != null && core.freelook.active() ? core.freelook.yaw() : yRot;
	}

	@ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private float aurora$pitch(float xRot) {
		AuroraCore core = AuroraCore.get();
		return core != null && core.freelook.active() ? core.freelook.pitch() : xRot;
	}
}

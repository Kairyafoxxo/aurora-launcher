package dev.aurora.client.legacy.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Freelook camera angles and the no-hurt-camera option. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "bobViewWhenHurt", at = @At("HEAD"), cancellable = true)
	private void aurora$noHurtCam(float tickDelta, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.noHurtCam) ci.cancel();
	}

	// transformCamera reads the camera entity's angles to place and turn the camera;
	// during freelook it gets the freelook angles instead.
	@Redirect(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;yaw:F"))
	private float aurora$yaw(Entity entity) {
		AuroraCore core = AuroraCore.get();
		return core != null && core.freelook.active() ? core.freelook.yaw() : entity.yaw;
	}

	@Redirect(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevYaw:F"))
	private float aurora$prevYaw(Entity entity) {
		AuroraCore core = AuroraCore.get();
		return core != null && core.freelook.active() ? core.freelook.yaw() : entity.prevYaw;
	}

	@Redirect(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;pitch:F"))
	private float aurora$pitch(Entity entity) {
		AuroraCore core = AuroraCore.get();
		return core != null && core.freelook.active() ? core.freelook.pitch() : entity.pitch;
	}

	@Redirect(method = "transformCamera", at = @At(value = "FIELD", target = "Lnet/minecraft/entity/Entity;prevPitch:F"))
	private float aurora$prevPitch(Entity entity) {
		AuroraCore core = AuroraCore.get();
		return core != null && core.freelook.active() ? core.freelook.pitch() : entity.prevPitch;
	}
}

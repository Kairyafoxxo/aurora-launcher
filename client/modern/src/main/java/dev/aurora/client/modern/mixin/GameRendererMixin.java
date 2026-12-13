package dev.aurora.client.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visuals tab: no camera shake when you take damage. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	@Inject(method = "bobHurt", at = @At("HEAD"), cancellable = true)
	private void aurora$noHurtCam(CameraRenderState camera, PoseStack poseStack, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.noHurtCam) ci.cancel();
	}
}

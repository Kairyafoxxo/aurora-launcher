package dev.aurora.client.legacy.mixin;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.render.item.HeldItemRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visuals tab: low fire draws the burning overlay lower on the screen. */
@Mixin(HeldItemRenderer.class)
public abstract class HeldItemRendererMixin {
	@Unique
	private boolean aurora$lowered;

	@Inject(method = "renderFireOverlay", at = @At("HEAD"))
	private void aurora$lowerFire(float tickDelta, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		aurora$lowered = core != null && core.config.visuals.lowFire;
		if (aurora$lowered) {
			GlStateManager.pushMatrix();
			GlStateManager.translate(0.0F, -0.3F, 0.0F);
		}
	}

	@Inject(method = "renderFireOverlay", at = @At("RETURN"))
	private void aurora$restoreFire(float tickDelta, CallbackInfo ci) {
		if (aurora$lowered) GlStateManager.popMatrix();
		aurora$lowered = false;
	}
}

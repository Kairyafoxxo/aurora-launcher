package dev.aurora.client.modern.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visuals tab: low fire draws the burning overlay lower on the screen. */
@Mixin(ScreenEffectRenderer.class)
public abstract class ScreenEffectRendererMixin {
	@Unique
	private static final float AURORA_FIRE_DROP = 0.3F;

	@Inject(method = "submitFire", at = @At("HEAD"))
	private static void aurora$lowerFire(PoseStack poseStack, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci) {
		if (lowFire()) poseStack.translate(0.0F, -AURORA_FIRE_DROP, 0.0F);
	}

	@Inject(method = "submitFire", at = @At("RETURN"))
	private static void aurora$restoreFire(PoseStack poseStack, SubmitNodeCollector collector, TextureAtlasSprite sprite, CallbackInfo ci) {
		if (lowFire()) poseStack.translate(0.0F, AURORA_FIRE_DROP, 0.0F);
	}

	@Unique
	private static boolean lowFire() {
		AuroraCore core = AuroraCore.get();
		return core != null && core.config.visuals.lowFire;
	}
}

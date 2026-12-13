package dev.aurora.client.modern.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visuals tab: hide the vignette, pumpkin and portal overlays. */
@Mixin(Hud.class)
public abstract class HudMixin {
	@Inject(method = "extractVignette", at = @At("HEAD"), cancellable = true)
	private void aurora$vignette(GuiGraphicsExtractor graphics, Entity camera, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hideVignette) ci.cancel();
	}

	@Inject(method = "extractPortalOverlay", at = @At("HEAD"), cancellable = true)
	private void aurora$portal(GuiGraphicsExtractor graphics, float alpha, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hidePortal) ci.cancel();
	}

	// Used for the carved pumpkin blur and powder snow; only the pumpkin is hidden.
	@Inject(method = "extractTextureOverlay", at = @At("HEAD"), cancellable = true)
	private void aurora$pumpkin(GuiGraphicsExtractor graphics, Identifier texture, float alpha, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hidePumpkin && texture.getPath().contains("pumpkin")) ci.cancel();
	}
}

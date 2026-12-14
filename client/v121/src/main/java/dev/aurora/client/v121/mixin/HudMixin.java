package dev.aurora.client.v121.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.Gui;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Visuals tab: hide the vignette, pumpkin and portal overlays. */
@Mixin(Gui.class)
public abstract class HudMixin {
	@Inject(method = "renderVignette", at = @At("HEAD"), cancellable = true)
	private void aurora$vignette(GuiGraphics graphics, Entity camera, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hideVignette) ci.cancel();
	}

	@Inject(method = "renderPortalOverlay", at = @At("HEAD"), cancellable = true)
	private void aurora$portal(GuiGraphics graphics, float alpha, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hidePortal) ci.cancel();
	}

	// Used for the carved pumpkin blur and powder snow; only the pumpkin is hidden.
	@Inject(method = "renderTextureOverlay", at = @At("HEAD"), cancellable = true)
	private void aurora$pumpkin(GuiGraphics graphics, Identifier texture, float alpha, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hidePumpkin && texture.getPath().contains("pumpkin")) ci.cancel();
	}
}

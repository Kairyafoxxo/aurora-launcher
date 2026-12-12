package dev.aurora.client.legacy.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Hides the vanilla crosshair when Aurora's custom one is on (Aurora draws its own). */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "showCrosshair", at = @At("HEAD"), cancellable = true)
	private void aurora$hideVanilla(CallbackInfoReturnable<Boolean> cir) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.crosshair.enabled) cir.setReturnValue(false);
	}
}

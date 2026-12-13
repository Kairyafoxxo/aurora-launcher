package dev.aurora.client.legacy.mixin;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.util.Window;
import net.minecraft.scoreboard.ScoreboardObjective;

/** Hides the vanilla crosshair when Aurora's custom one is on (Aurora draws its own). */
@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
	@Inject(method = "showCrosshair", at = @At("HEAD"), cancellable = true)
	private void aurora$hideVanilla(CallbackInfoReturnable<Boolean> cir) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.crosshair.enabled) cir.setReturnValue(false);
	}

	// ---------- Visuals tab ----------

	@Inject(method = "renderPumpkinBlur", at = @At("HEAD"), cancellable = true)
	private void aurora$pumpkin(Window window, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hidePumpkin) ci.cancel();
	}

	@Inject(method = "renderVignetteOverlay", at = @At("HEAD"), cancellable = true)
	private void aurora$vignette(float brightness, Window window, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hideVignette) ci.cancel();
	}

	@Inject(method = "renderBossBar", at = @At("HEAD"), cancellable = true)
	private void aurora$bossBar(CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hideBossBar) ci.cancel();
	}

	@Inject(method = "renderScoreboardObjective", at = @At("HEAD"), cancellable = true)
	private void aurora$scoreboard(ScoreboardObjective objective, Window window, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core != null && core.config.visuals.hideScoreboard) ci.cancel();
	}
}

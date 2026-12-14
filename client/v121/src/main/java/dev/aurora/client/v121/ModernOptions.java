package dev.aurora.client.v121;

import dev.aurora.client.common.Features;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;

/**
 * Gamma, FOV and sensitivity on 1.21.11. The option sliders clamp their values, so fullbright
 * and zoom write the value field directly, through a mixin accessor (the game is obfuscated,
 * so the field can't be found by name).
 */
final class ModernOptions implements Features.OptionsBridge {
	private static void force(OptionInstance<?> option, Object value) {
		try {
			((dev.aurora.client.v121.mixin.OptionInstanceAccessor) (Object) option).aurora$setValue(value);
		} catch (RuntimeException e) {
			System.err.println("[Aurora] Couldn't change option: " + e);
		}
	}

	private static net.minecraft.client.Options opts() {
		return Minecraft.getInstance().options;
	}

	@Override public double gamma() { return opts().gamma().get(); }
	@Override public void setGamma(double value) { force(opts().gamma(), value); }
	@Override public double fov() { return opts().fov().get(); }
	@Override public void setFov(double value) { force(opts().fov(), (int) Math.max(1, Math.round(value))); }
	@Override public double sensitivity() { return opts().sensitivity().get(); }
	@Override public void setSensitivity(double value) { force(opts().sensitivity(), value); }
}

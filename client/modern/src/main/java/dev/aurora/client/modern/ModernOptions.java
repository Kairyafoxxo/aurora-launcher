package dev.aurora.client.modern;

import dev.aurora.client.common.Features;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;

import java.lang.reflect.Field;

/**
 * Gamma, FOV and sensitivity on 26.4. The option sliders clamp their values, so fullbright
 * and zoom write the value field directly (Minecraft is unobfuscated, so the name is stable).
 */
final class ModernOptions implements Features.OptionsBridge {
	private static Field valueField;

	private static void force(OptionInstance<?> option, Object value) {
		try {
			if (valueField == null) {
				valueField = OptionInstance.class.getDeclaredField("value");
				valueField.setAccessible(true);
			}
			valueField.set(option, value);
		} catch (ReflectiveOperationException | RuntimeException e) {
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

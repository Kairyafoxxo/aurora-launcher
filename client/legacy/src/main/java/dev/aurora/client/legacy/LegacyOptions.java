package dev.aurora.client.legacy;

import dev.aurora.client.common.Features;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.GameOptions;

/** On 1.8.9 gamma, FOV and sensitivity are plain fields, so no clamping gets in the way. */
final class LegacyOptions implements Features.OptionsBridge {
	private static GameOptions o() {
		return MinecraftClient.getInstance().options;
	}

	public double gamma() { return o().gamma; }
	public void setGamma(double value) { o().gamma = (float) value; }
	public double fov() { return o().fov; }
	public void setFov(double value) { o().fov = (float) value; }
	public double sensitivity() { return o().sensitivity; }
	public void setSensitivity(double value) { o().sensitivity = (float) value; }
}

package dev.aurora.client.common;

import java.io.File;

/**
 * Fullbright, zoom and toggle sprint. Version code supplies an {@link OptionsBridge};
 * this class decides what to set and always restores the player's own values.
 */
public final class Features {
	/** Reads and writes the game options these features change. */
	public interface OptionsBridge {
		double gamma();

		void setGamma(double value);

		double fov();

		void setFov(double value);

		double sensitivity();

		void setSensitivity(double value);
	}

	public static final double FULLBRIGHT_GAMMA = 16.0;

	private final OptionsBridge opts;
	private final AuroraConfig cfg;
	private final File configFile;

	private boolean zooming;
	private float zoomCurrent = 1f;
	private Double fovBefore;
	private Double sensBefore;
	private boolean sprintToggled;
	private boolean sneakToggled;
	private boolean fullbrightApplied;

	public Features(OptionsBridge opts, AuroraConfig cfg, File configFile) {
		this.opts = opts;
		this.cfg = cfg;
		this.configFile = configFile;
	}

	/** Call once at startup: undoes a fullbright gamma left behind by a crash. */
	public void recover() {
		if (cfg.savedGamma != null && !cfg.fullbright) {
			opts.setGamma(cfg.savedGamma);
			cfg.savedGamma = null;
			cfg.save(configFile);
		}
	}

	// ---------- fullbright ----------

	public void setFullbright(boolean on) {
		cfg.fullbright = on;
		applyFullbright();
		cfg.save(configFile);
	}

	public void applyFullbright() {
		if (cfg.fullbright && !fullbrightApplied) {
			double g = opts.gamma();
			if (g < FULLBRIGHT_GAMMA) cfg.savedGamma = g;
			opts.setGamma(FULLBRIGHT_GAMMA);
			fullbrightApplied = true;
		} else if (!cfg.fullbright && fullbrightApplied) {
			opts.setGamma(cfg.savedGamma != null ? cfg.savedGamma : 1.0);
			cfg.savedGamma = null;
			fullbrightApplied = false;
		}
	}

	/** Before the game saves options, put the real gamma back so options.txt stays valid. */
	public void restoreForSave() {
		if (fullbrightApplied) {
			opts.setGamma(cfg.savedGamma != null ? cfg.savedGamma : 1.0);
			fullbrightApplied = false;
		}
		stopZoom(true);
	}

	public boolean fullbright() {
		return cfg.fullbright;
	}

	// ---------- zoom ----------

	/** Call every frame with whether the zoom key is held and no screen is open. */
	public void updateZoom(boolean keyHeld) {
		if (keyHeld && !zooming) {
			zooming = true;
			fovBefore = opts.fov();
			sensBefore = opts.sensitivity();
		}
		float target = keyHeld ? cfg.zoomFactor : 1f;
		if (cfg.smoothZoom) zoomCurrent += (target - zoomCurrent) * 0.35f;
		else zoomCurrent = target;
		if (Math.abs(zoomCurrent - target) < 0.01f) zoomCurrent = target;

		if (zooming && fovBefore != null) {
			opts.setFov(fovBefore / zoomCurrent);
			opts.setSensitivity(sensBefore / Math.max(1f, zoomCurrent * 0.8f));
			if (!keyHeld && zoomCurrent == 1f) stopZoom(false);
		}
	}

	private void stopZoom(boolean immediately) {
		if (!zooming) return;
		if (fovBefore != null) opts.setFov(fovBefore);
		if (sensBefore != null) opts.setSensitivity(sensBefore);
		zooming = false;
		fovBefore = null;
		sensBefore = null;
		if (immediately) zoomCurrent = 1f;
	}

	public boolean zooming() {
		return zooming;
	}

	// ---------- toggle sprint ----------

	/** Call when the toggle-sprint key is pressed. */
	public void pressToggleSprint() {
		if (!cfg.toggleSprint) return;
		sprintToggled = !sprintToggled;
	}

	/** True when the game should hold the sprint key down this tick. */
	public boolean sprintToggled() {
		return cfg.toggleSprint && sprintToggled;
	}

	// ---------- toggle sneak ----------

	public void pressToggleSneak() {
		if (!cfg.pvp.toggleSneak) return;
		sneakToggled = !sneakToggled;
	}

	/** True when the game should hold the sneak key down this tick. */
	public boolean sneakToggled() {
		return cfg.pvp.toggleSneak && sneakToggled;
	}

	/** Leaving a world turns toggles off, so you don't spawn sneaking. */
	public void resetToggles() {
		sneakToggled = false;
	}
}

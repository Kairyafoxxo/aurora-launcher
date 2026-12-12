package dev.aurora.client.common;

import java.io.File;

/** Shared state for the running client. One instance per game session. */
public final class AuroraCore {
	public static final String NAME = "Aurora Client";
	private static AuroraCore instance;

	public final File configDir;
	public final File configFile;
	public final AuroraConfig config;
	public final Integer launcherAccent;
	public final Counters counters = new Counters();
	public final Features features;
	public final ScreenshotCopier screenshots;
	public final Minimap minimap = new Minimap();
	public final ChatTweaks chat = new ChatTweaks();
	/** A cape image the player picked in Aurora Launcher (copied here before launch). */
	public final File customCapeFile;
	public Host host;
	/** The version's game data, so menus can reach it. */
	public GameState state;

	private String notice;
	private long noticeUntil;

	private AuroraCore(File gameDir, Features.OptionsBridge options) {
		this.configDir = new File(new File(gameDir, "config"), "aurora-client");
		this.configFile = new File(configDir, "settings.json");
		this.config = AuroraConfig.load(configFile);
		this.launcherAccent = ThemeSync.launcherAccent(configDir);
		this.features = new Features(options, config, configFile);
		this.screenshots = new ScreenshotCopier(new File(gameDir, "screenshots"));
		this.customCapeFile = new File(configDir, "cape.png");
	}

	/** Safe to call before the game's options exist. Call {@link #started()} once they do. */
	public static AuroraCore init(File gameDir, Features.OptionsBridge options) {
		instance = new AuroraCore(gameDir, options);
		return instance;
	}

	/** Call when the game has finished starting. */
	public void started() {
		features.recover();
	}

	/** Call when the game is closing: puts the player's real options back. */
	public void stopping() {
		features.restoreForSave();
	}

	public static AuroraCore get() {
		return instance;
	}

	public int accent() {
		return config.accentColor(launcherAccent);
	}

	public void save() {
		config.save(configFile);
	}

	/** The cape to draw, or null for none. "custom" means {@link #customCapeFile}. */
	public String activeCape() {
		String id = config.cape;
		if ("custom".equals(id)) return customCapeFile.isFile() ? "custom" : null;
		return Capes.bundled(id);
	}

	/** Adds a waypoint where the player stands (the "Add waypoint" key). */
	public void addWaypointHere() {
		if (state == null || !state.inWorld()) return;
		AuroraConfig.Waypoint w = Waypoints.addHere(config, state);
		save();
		notice("Added " + w.name + " at " + w.x + " " + w.y + " " + w.z);
	}

	/** Per-frame HUD work: counters and minimap sampling. */
	public void frame(boolean attackDown, boolean useDown) {
		counters.onFrame(attackDown, useDown);
		AuroraConfig.Widget mm = config.widget("minimap");
		if (state != null && mm != null && mm.enabled) minimap.update(state, Math.max(1, Math.min(4, config.minimapZoom)));
	}

	/** Shows a short message at the top of the screen. */
	public void notice(String text) {
		notice = text;
		noticeUntil = System.currentTimeMillis() + 2500;
	}

	public void drawNotice(Canvas c, int screenW) {
		if (notice == null || System.currentTimeMillis() > noticeUntil) return;
		int w = c.textWidth(notice) + 20, h = c.fontHeight() + 10;
		int x = (screenW - w) / 2, y = 8;
		c.fill(x, y, x + w, y + h, 0xE6151C22);
		c.fill(x, y + h - 2, x + w, y + h, accent());
		c.textCentered(notice, screenW / 2, y + 5, Colors.WHITE, false);
	}

	/**
	 * Per-tick work shared by every version.
	 * @param optionsScreenOpen while the game's options are open, real values are shown
	 *                          (and saved); fullbright comes back when they close.
	 */
	public void tick(boolean optionsScreenOpen) {
		if (optionsScreenOpen) features.restoreForSave();
		else features.applyFullbright();
		String shot = screenshots.poll(config.screenshotCopy);
		if (shot != null) notice("Screenshot copied to clipboard");
	}
}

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
	public final Combat combat = new Combat();
	public final Freelook freelook = new Freelook();
	/** The moving sky behind Aurora's menus when no world is loaded. */
	public final Starfield stars = new Starfield();
	/** A cape image the player picked in Aurora Launcher (copied here before launch). */
	public final File customCapeFile;
	public Host host;
	/** The version's game data, so menus can reach it. */
	public GameState state;

	private String notice;
	private long noticeUntil;

	// Minimap and world map: the current world's waypoints and explored map.
	private dev.aurora.client.common.map.WorldStore world;
	private File worldDir;
	private final dev.aurora.client.common.map.MapScanner scanner = new dev.aurora.client.common.map.MapScanner();
	private int flushTicks;

	// Speed and session tracking
	private double lastX, lastZ;
	private long lastSampleAt;
	private double speed;
	private long sessionStart;
	private boolean wasDead;
	private boolean wasInWorld;
	// AutoGG
	private long ggAt;
	private long lastGg;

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
		closeWorld();
	}

	/** The world you're in (waypoints and map), or null outside a world. */
	public dev.aurora.client.common.map.WorldStore world() {
		return world;
	}

	private java.util.List<dev.aurora.client.common.map.MapEntity> entities = new java.util.ArrayList<dev.aurora.client.common.map.MapEntity>();
	private double entitiesRange;
	private long entitiesAt;

	/**
	 * Players and mobs near you for the maps, refreshed at most 20 times a second (the game's tick rate),
	 * so drawing the minimap and world map every frame doesn't walk the entity list every frame.
	 */
	public java.util.List<dev.aurora.client.common.map.MapEntity> mapEntities(double range) {
		long now = System.nanoTime();
		if (state == null || !state.inWorld()) return new java.util.ArrayList<dev.aurora.client.common.map.MapEntity>();
		if (now - entitiesAt > 50_000_000L || range > entitiesRange) {
			entities = state.mapEntities(Math.max(range, 64));
			entitiesRange = Math.max(range, 64);
			entitiesAt = now;
		}
		return entities;
	}

	/** The explored map of the dimension you're in, or null outside a world. */
	public dev.aurora.client.common.map.MapLayer currentLayer() {
		return world == null || state == null || !state.inWorld() ? null : world.layer(state.dimension());
	}

	private void closeWorld() {
		if (world != null) world.close();
		world = null;
		worldDir = null;
	}

	/** Opens the right world's store when you join, switch worlds or leave. */
	private void syncWorld(boolean inWorld) {
		if (!inWorld) {
			closeWorld();
			return;
		}
		File dir = dev.aurora.client.common.map.WorldStore.dirFor(configDir, state);
		if (world != null && dir.equals(worldDir)) return;
		closeWorld();
		boolean[] migrated = {false};
		world = dev.aurora.client.common.map.WorldStore.open(state.worldKey(), dir, config, migrated);
		worldDir = dir;
		if (migrated[0]) save();
	}

	public static AuroraCore get() {
		return instance;
	}

	public int accent() {
		return config.accentColor(launcherAccent);
	}

	public void save() {
		config.save(configFile);
		if (world != null) world.saveWaypoints();
	}

	/** The cape to draw, or null for none. "custom" means {@link #customCapeFile}. */
	public String activeCape() {
		String id = config.cape;
		if ("custom".equals(id)) return customCapeFile.isFile() ? "custom" : null;
		return Capes.bundled(id);
	}

	/** The minimap zoom key: closer, then farther out, then back around. */
	public void cycleMinimapZoom() {
		config.minimapZoom = config.minimapZoom % Minimap.ZOOMS.length + 1;
		save();
		notice("Minimap: " + Math.round(Minimap.size(config) * Minimap.blocksPerPixel(config)) + " blocks across");
	}

	/** Adds a waypoint where the player stands (the "Add waypoint" key). */
	public void addWaypointHere() {
		if (state == null || !state.inWorld()) return;
		AuroraConfig.Waypoint w = Waypoints.addHere(config, state);
		save();
		notice("Added " + w.name + " at " + w.x + " " + w.y + " " + w.z);
	}

	/** Per-frame HUD work: counters, speed and minimap sampling. */
	public void frame(boolean attackDown, boolean useDown) {
		counters.onFrame(attackDown, useDown);
		if (state != null && state.inWorld()) {
			long now = System.nanoTime();
			if (sessionStart == 0) sessionStart = System.currentTimeMillis();
			if (lastSampleAt == 0) {
				lastSampleAt = now;
				lastX = state.x();
				lastZ = state.z();
			} else if (now - lastSampleAt >= 100_000_000L) {
				double dt = (now - lastSampleAt) / 1e9;
				double dx = state.x() - lastX, dz = state.z() - lastZ;
				double v = Math.sqrt(dx * dx + dz * dz) / dt;
				if (v > 200) v = 0; // teleport
				speed += (v - speed) * 0.5;
				lastSampleAt = now;
				lastX = state.x();
				lastZ = state.z();
			}
		} else {
			sessionStart = 0;
			lastSampleAt = 0;
			speed = 0;
		}
	}

	/** Horizontal speed in blocks per second. */
	public double speed() {
		return speed;
	}

	/** Milliseconds since you joined this world or server; 0 outside a world. */
	public long sessionMillis() {
		return sessionStart == 0 ? 0 : System.currentTimeMillis() - sessionStart;
	}

	/** Freelook is on and this server allows it. */
	public boolean freelookAllowed() {
		return config.pvp.freelook && (state == null || ServerRules.freelookAllowed(state.serverAddress()));
	}

	/** Call with each incoming chat line's plain text. */
	public void onChat(String plain) {
		if (!config.pvp.autoGG || plain == null) return;
		long now = System.currentTimeMillis();
		if (now - lastGg > 10_000L && ChatTweaks.gameOver(plain)) {
			lastGg = now;
			ggAt = now + 600; // a moment after the results, like a person would
		}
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
		c.fill(x, y, x + w, y + h, Colors.GLASS);
		c.outline(x, y, x + w, y + h, Colors.BORDER);
		c.fill(x + 4, y + h - 1, x + w - 4, y + h, accent());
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

		boolean inWorld = state != null && state.inWorld();
		syncWorld(inWorld);
		if (inWorld && world != null) {
			// Keep mapping while you play, so the world map fills in even with the minimap hidden.
			AuroraConfig.Widget mm = config.widget("minimap");
			scanner.tick(state, world.layer(state.dimension()), mm != null && mm.enabled);
			if (++flushTicks >= 600) { // save changed map tiles every 30 seconds
				flushTicks = 0;
				world.flush(false);
			}
		}
		if (inWorld) {
			combat.tick(state);
			boolean dead = state.dead();
			if (dead && !wasDead && config.deathWaypoints) {
				AuroraConfig.Waypoint w = Waypoints.addDeath(config, state);
				save();
				notice("Death waypoint at " + w.x + " " + w.y + " " + w.z);
			}
			wasDead = dead;
		} else {
			wasDead = false;
		}
		if (wasInWorld && !inWorld) {
			features.resetToggles();
			freelook.stop();
		}
		wasInWorld = inWorld;
		if (ggAt != 0 && System.currentTimeMillis() >= ggAt) {
			ggAt = 0;
			if (inWorld && host != null) host.sendChat(config.pvp.autoGGMessage);
		}
	}
}

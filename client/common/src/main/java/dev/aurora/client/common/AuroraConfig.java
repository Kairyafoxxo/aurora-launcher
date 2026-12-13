package dev.aurora.client.common;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.LinkedHashMap;
import java.util.Map;

/** Everything the player can change, saved to config/aurora-client/settings.json. */
public final class AuroraConfig {
	public static final class Widget {
		public boolean enabled;
		/** Top-left corner as a fraction of the screen size, so layouts survive resizing. */
		public float x;
		public float y;
		/** Size multiplier, 0.5–2.0 (scroll over a widget in the layout editor). */
		public float scale = 1f;

		public Widget() {
		}

		Widget(boolean enabled, float x, float y) {
			this.enabled = enabled;
			this.x = x;
			this.y = y;
		}
	}

	public Map<String, Widget> widgets = new LinkedHashMap<String, Widget>();

	public static final class Crosshair {
		public boolean enabled = false;
		/** "cross", "dot", "plus_dot", "square", "arrow" */
		public String style = "cross";
		public int size = 5;
		public int gap = 2;
		public int thickness = 1;
		public boolean outline = true;
		/** "accent" or "#rrggbb" */
		public String color = "#ffffff";
	}

	public static final class Chat {
		public boolean timestamps = false;
		public boolean twentyFourHour = true;
		public boolean stackRepeats = true;
	}

	public static final class Waypoint {
		public String name;
		public int x, y, z;
		public String dimension;
		public int color;
		public boolean visible = true;

		public Waypoint() {
		}

		public Waypoint(String name, int x, int y, int z, String dimension, int color) {
			this.name = name;
			this.x = x;
			this.y = y;
			this.z = z;
			this.dimension = dimension;
			this.color = color;
		}
	}

	public static final class Pvp {
		public boolean toggleSneak = false;
		/** Hold the Freelook key to look around without turning. Off on servers that ban it. */
		public boolean freelook = false;
		/** Always show critical-hit particles when you hit something. */
		public boolean hitParticles = false;
		/** Say GG when a game ends (Hypixel-style end-of-game messages). */
		public boolean autoGG = false;
		public String autoGGMessage = "gg";
	}

	public static final class Visuals {
		public boolean hidePumpkin = false;
		public boolean hideVignette = false;
		public boolean hidePortal = false;
		public boolean noHurtCam = false;
		public boolean lowFire = false;
		public boolean hideBossBar = false;
		public boolean hideScoreboard = false;
		public boolean hideTitles = false;
	}

	public Pvp pvp = new Pvp();
	public Visuals visuals = new Visuals();
	/** Drop a "Death" waypoint where you die. */
	public boolean deathWaypoints = true;
	public boolean clock24h = false;

	public Crosshair crosshair = new Crosshair();
	public Chat chat = new Chat();
	/**
	 * Waypoints from older versions, by world. They now live with each world
	 * (see map.WorldStore) and move there the first time that world is joined.
	 */
	public Map<String, java.util.List<Waypoint>> waypoints = new LinkedHashMap<String, java.util.List<Waypoint>>();
	/** Minimap zoom 1..5 (see Minimap.ZOOMS). */
	public int minimapZoom = 2;

	/** Minimap and world map. */
	public static final class MapSettings {
		/** "square" or "round". */
		public String shape = "square";
		/** 0 small, 1 medium, 2 large. */
		public int size = 1;
		/** Turn the map with the player (off: north is always up). */
		public boolean rotate = true;
		public boolean showCoords = true;
		public boolean showBiome = true;
		public boolean players = true;
		public boolean hostile = true;
		public boolean passive = true;
		/** Names above icons: "all", "players" or "none". */
		public String names = "all";
		/** World map zoom, in screen pixels per block. */
		public double worldMapScale = 2;
	}

	public MapSettings map = new MapSettings();
	/** "none", "aurora", "prism", "ember", "frost", "verdant" or "custom". */
	public String cape = "none";

	public boolean hudBackground = true;
	public boolean hudTextShadow = true;
	public boolean hudAccentBar = true;

	public boolean fullbright = false;
	public boolean toggleSprint = false;
	public float zoomFactor = 4f;
	public boolean smoothZoom = true;
	public boolean screenshotCopy = true;
	public boolean customMenus = true;

	public boolean useLauncherAccent = true;
	public String accent = "#7c8bff";

	/** Gamma before fullbright changed it, so it can be put back after a crash. */
	public Double savedGamma = null;

	public static AuroraConfig defaults() {
		AuroraConfig c = new AuroraConfig();
		c.ensureWidgets();
		return c;
	}

	/** Adds widgets that are missing (e.g. after an update added a new one). */
	public void ensureWidgets() {
		// Left column stacks top-down; armor bottom-right; effects top-right.
		put("fps", true, 0.01f, 0.012f);
		put("coords", true, 0.01f, 0.09f);
		put("sprint", true, 0.01f, 0.225f);
		put("cps", false, 0.01f, 0.30f);
		put("keystrokes", false, 0.01f, 0.62f);
		put("armor", true, 0.99f, 0.99f);
		put("effects", true, 0.99f, 0.012f);
		put("compass", false, 0.31f, 0.012f);
		put("minimap", false, 0.99f, 0.30f);
		// General info, second column
		put("ping", false, 0.22f, 0.10f);
		put("memory", false, 0.22f, 0.16f);
		put("biome", false, 0.22f, 0.22f);
		put("clock", false, 0.22f, 0.28f);
		put("worldtime", false, 0.22f, 0.34f);
		put("speed", false, 0.22f, 0.40f);
		put("server", false, 0.22f, 0.46f);
		put("session", false, 0.22f, 0.52f);
		// PvP: near the crosshair and on the right
		put("combo", false, 0.53f, 0.55f);
		put("reach", false, 0.53f, 0.61f);
		put("target", false, 0.40f, 0.20f);
		put("held", false, 0.74f, 0.30f);
		put("arrows", false, 0.74f, 0.38f);
		put("potions", false, 0.74f, 0.46f);
	}

	private void put(String id, boolean enabled, float x, float y) {
		if (!widgets.containsKey(id)) widgets.put(id, new Widget(enabled, x, y));
	}

	public Widget widget(String id) {
		ensureWidgets();
		return widgets.get(id);
	}

	public int accentColor(Integer launcherAccent) {
		if (useLauncherAccent && launcherAccent != null) return launcherAccent;
		return Colors.parseHex(accent, Colors.DEFAULT_ACCENT);
	}

	// ---------- files ----------

	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Charset UTF8 = Charset.forName("UTF-8");

	public static AuroraConfig load(File file) {
		if (file.isFile()) {
			Reader r = null;
			try {
				r = new InputStreamReader(new FileInputStream(file), UTF8);
				AuroraConfig c = GSON.fromJson(r, AuroraConfig.class);
				if (c != null) {
					if (c.widgets == null) c.widgets = new LinkedHashMap<String, Widget>();
					if (c.crosshair == null) c.crosshair = new Crosshair();
					if (c.pvp == null) c.pvp = new Pvp();
					if (c.pvp.autoGGMessage == null || c.pvp.autoGGMessage.trim().isEmpty()) c.pvp.autoGGMessage = "gg";
					if (c.visuals == null) c.visuals = new Visuals();
					// The space makeover changed the default accent; keep colors players picked themselves.
					if ("#3b5bff".equalsIgnoreCase(c.accent)) c.accent = "#7c8bff";
					if (c.chat == null) c.chat = new Chat();
					if (c.waypoints == null) c.waypoints = new LinkedHashMap<String, java.util.List<Waypoint>>();
					if (c.cape == null) c.cape = "none";
					if (c.map == null) c.map = new MapSettings();
					c.minimapZoom = Math.max(1, Math.min(5, c.minimapZoom));
					for (Widget w : c.widgets.values()) if (w.scale < 0.5f || w.scale > 2f) w.scale = 1f;
					c.ensureWidgets();
					c.zoomFactor = Math.max(1.5f, Math.min(10f, c.zoomFactor));
					return c;
				}
			} catch (Exception e) {
				System.err.println("[Aurora] Couldn't read " + file + ", using defaults: " + e);
			} finally {
				closeQuietly(r);
			}
		}
		return defaults();
	}

	public void save(File file) {
		Writer w = null;
		try {
			file.getParentFile().mkdirs();
			File tmp = new File(file.getPath() + ".tmp");
			w = new OutputStreamWriter(new FileOutputStream(tmp), UTF8);
			GSON.toJson(this, w);
			w.close();
			w = null;
			if (file.exists() && !file.delete()) throw new IllegalStateException("can't replace " + file);
			if (!tmp.renameTo(file)) throw new IllegalStateException("can't write " + file);
		} catch (Exception e) {
			System.err.println("[Aurora] Couldn't save settings: " + e);
		} finally {
			closeQuietly(w);
		}
	}

	static void closeQuietly(java.io.Closeable c) {
		if (c != null) {
			try {
				c.close();
			} catch (Exception ignored) {
			}
		}
	}
}

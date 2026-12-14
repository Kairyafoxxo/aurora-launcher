package dev.aurora.client.common;

import dev.aurora.client.common.map.MapEntity;
import dev.aurora.client.common.map.MapLayer;

import java.util.List;

/**
 * The full-screen world map (M): everything you've explored in this dimension of this world.
 * Drag to move, scroll to zoom around the cursor, right-click to add a waypoint there.
 */
public final class WorldMapUi {
	/** Screen pixels per block, from far out to close in. */
	private static final double MIN_SCALE = 1 / 16.0, MAX_SCALE = 8;

	private final Ui ui = new Ui();
	private double centerX, centerZ;
	private boolean centered;
	private boolean dragging;
	private double dragX, dragY, dragCenterX, dragCenterZ;
	private boolean moved;
	// Right-click menu
	private boolean menuOpen;
	private int menuX, menuY, menuBlockX, menuBlockZ;

	private int[] px = new int[0];
	private int imgW, imgH;
	private double builtX = Double.NaN, builtZ, builtScale;
	private int builtRevision = -1;
	private long builtAt;
	private boolean preloaded;

	private double scale(AuroraConfig cfg) {
		double s = cfg.map.worldMapScale;
		if (!(s >= MIN_SCALE && s <= MAX_SCALE)) s = 2;
		return s;
	}

	public void render(Canvas c, int sw, int sh, int mx, int my) {
		AuroraCore core = AuroraCore.get();
		GameState s = core.state;
		AuroraConfig cfg = core.config;
		ui.begin(c, mx, my, core.accent());
		MapLayer layer = core.currentLayer();
		if (s == null || !s.inWorld() || layer == null) {
			c.fill(0, 0, sw, sh, 0xFF05060B);
			c.textCentered("Join a world to see its map.", sw / 2, sh / 2, Colors.MUTED, false);
			return;
		}
		if (!centered) {
			centerX = s.x();
			centerZ = s.z();
			centered = true;
		}
		if (!preloaded) {
			layer.preloadAll();
			preloaded = true;
		}
		double scale = scale(cfg);

		// The map picture: one image pixel per screen GUI pixel.
		boolean changed = false;
		long now = System.currentTimeMillis();
		boolean sizeChanged = px.length != sw * sh || imgW != sw || imgH != sh;
		boolean viewChanged = builtX != centerX || builtZ != centerZ || builtScale != scale;
		// Dragging and zooming redraw at most 60 times a second; new map data at most every 300 ms.
		if (sizeChanged || (viewChanged && now - builtAt >= 16) || (layer.revision != builtRevision && now - builtAt > 300)) {
			if (px.length != sw * sh) px = new int[sw * sh];
			imgW = sw;
			imgH = sh;
			builtX = centerX;
			builtZ = centerZ;
			builtScale = scale;
			builtRevision = layer.revision;
			builtAt = now;
			double step = 1 / scale;
			layer.sample(px, sw, sh, centerX - sw / 2.0 * step, centerZ - sh / 2.0 * step, step);
			for (int i = 0; i < px.length; i++) if (px[i] == 0) px[i] = 0xFF05060B;
			changed = true;
		}
		c.image("worldmap", px, sw, sh, changed, 0, 0, sw, sh);

		// Players and mobs that are loaded around you
		String names = cfg.map.names == null ? "all" : cfg.map.names;
		List<MapEntity> ents = core.mapEntities(256);
		int iconSize = scale >= 2 ? 10 : 8;
		for (MapEntity e : ents) {
			if (e.kind == MapEntity.PLAYER ? !cfg.map.players : e.kind == MapEntity.HOSTILE ? !cfg.map.hostile : !cfg.map.passive) continue;
			if (scale < 0.5 && e.kind != MapEntity.PLAYER) continue; // too small to tell apart when zoomed far out
			int ex = toScreenX(e.x, sw, scale), ez = toScreenY(e.z, sh, scale);
			if (ex < -10 || ez < -10 || ex > sw + 10 || ez > sh + 10) continue;
			boolean label = ("all".equals(names) && (scale >= 1 || e.kind == MapEntity.PLAYER))
					|| ("players".equals(names) && e.kind == MapEntity.PLAYER);
			Minimap.drawEntity(c, e, ex, ez, iconSize, label ? e.name : null, cfg);
		}

		// Waypoints with names
		for (AuroraConfig.Waypoint w : Waypoints.here(cfg, s)) {
			int wx = toScreenX(w.x + 0.5, sw, scale), wz = toScreenY(w.z + 0.5, sh, scale);
			if (wx < -20 || wz < -20 || wx > sw + 20 || wz > sh + 20) continue;
			Minimap.drawWaypoint(c, w, wx, wz);
			int tw = c.textWidth(w.name);
			c.fill(wx - tw / 2 - 3, wz + 7, wx + tw / 2 + 3, wz + 8 + c.fontHeight(), 0xB0000000);
			c.textCentered(w.name, wx, wz + 8, Colors.WHITE, false);
		}

		// You: an arrow pointing the way you face
		drawPlayer(c, toScreenX(s.x(), sw, scale), toScreenY(s.z(), sh, scale), s.yaw(), core.accent());

		// Top bar
		c.fill(0, 0, sw, 22, 0xC0070912);
		c.fill(0, 22, sw, 23, 0x1AFFFFFF);
		c.sprite(Sprites.LOGO, 8, 5, 12, 12);
		c.text("World map", 26, 7, Colors.WHITE, false);
		String dim = prettyDimension(s.dimension());
		c.text(dim, 26 + c.textWidth("World map") + 10, 7, Colors.MUTED, false);
		int bx = (int) Math.floor(centerX + (mx - sw / 2.0) / scale), bz = (int) Math.floor(centerZ + (my - sh / 2.0) / scale);
		String info = "X " + bx + "   Z " + bz + "   " + zoomLabel(scale);
		c.text(info, sw - 8 - c.textWidth(info) - 150, 7, Colors.TEXT, false);
		final WorldMapUi self = this;
		ui.button("Center on me", sw - 146, 2, 82, 18, Ui.SECONDARY, new Runnable() {
			public void run() {
				self.centered = false;
			}
		});
		ui.button("Close", sw - 60, 2, 52, 18, Ui.PRIMARY, new Runnable() {
			public void run() {
				AuroraCore.get().host.back();
			}
		});

		// Help line
		String help = "Drag to move    Scroll to zoom    Right-click to add a waypoint    M or Esc to close";
		c.fill(0, sh - 13, sw, sh, 0xA0070912);
		c.pushScale(0.75f);
		c.textCentered(help, Math.round(sw / 2f / 0.75f), Math.round((sh - 10) / 0.75f), 0xFF9AA0BC, true);
		c.popScale();

		if (menuOpen) drawMenu(c, s);
	}

	private int toScreenX(double wx, int sw, double scale) {
		return (int) Math.round(sw / 2.0 + (wx - centerX) * scale);
	}

	private int toScreenY(double wz, int sh, double scale) {
		return (int) Math.round(sh / 2.0 + (wz - centerZ) * scale);
	}

	private static String zoomLabel(double scale) {
		if (scale >= 1) return Math.round(scale) + " px per block";
		return "1 px per " + Math.round(1 / scale) + " blocks";
	}

	static String prettyDimension(String dim) {
		if (dim == null) return "";
		if (dim.equals("0") || dim.endsWith(":overworld")) return "Overworld";
		if (dim.equals("-1") || dim.endsWith(":the_nether")) return "The Nether";
		if (dim.equals("1") || dim.endsWith(":the_end")) return "The End";
		String d = dim.substring(dim.indexOf(':') + 1).replace('_', ' ');
		return d.isEmpty() ? dim : Character.toUpperCase(d.charAt(0)) + d.substring(1);
	}

	private static void drawPlayer(Canvas c, int x, int y, float yaw, int accent) {
		// A small arrow made of filled rows, pointing the way you face (snapped to 8 directions).
		int dir = Math.round(Waypoints.wrap(yaw + 180) / 45f);
		int[][] offsets = {{0, -1}, {1, -1}, {1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}};
		int[] d = offsets[((dir % 8) + 8) % 8];
		c.fill(x - 4, y - 4, x + 5, y + 5, 0xFF07080D);
		c.fill(x - 3, y - 3, x + 4, y + 4, Colors.WHITE);
		c.fill(x - 1, y - 1, x + 2, y + 2, accent);
		for (int i = 4; i <= 9; i++) {
			int px = x + d[0] * i, py = y + d[1] * i;
			c.fill(px - 1, py - 1, px + 2, py + 2, 0xFF07080D);
		}
		for (int i = 4; i <= 8; i++) {
			int px = x + d[0] * i, py = y + d[1] * i;
			c.fill(px, py, px + 1, py + 1, Colors.WHITE);
		}
	}

	private void drawMenu(Canvas c, final GameState s) {
		int w = 150, h = 48;
		int x = menuX, y = menuY;
		ui.panel(x, y, w, h);
		c.text(menuBlockX + ", " + menuBlockZ, x + 8, y + 6, Colors.MUTED, false);
		final int bx = menuBlockX, bz = menuBlockZ;
		final WorldMapUi self = this;
		ui.button("Add waypoint here", x + 6, y + 22, w - 12, 18, Ui.PRIMARY, new Runnable() {
			public void run() {
				int y = s.topY(bx, bz);
				if (y == Integer.MIN_VALUE) y = (int) Math.floor(s.y());
				else y += 1;
				AuroraConfig.Waypoint wp = Waypoints.addAt(s, bx, y, bz);
				AuroraCore.get().save();
				AuroraCore.get().notice("Added " + wp.name + " at " + bx + " " + y + " " + bz + ". Rename it under Waypoints.");
				self.menuOpen = false;
			}
		});
	}

	// ---------- input ----------

	/** button: 0 left, 1 right. */
	public void mouseDown(double mx, double my, int button, int sw, int sh) {
		if (menuOpen) {
			boolean hit = ui.click(mx, my);
			menuOpen = false;
			if (hit) return;
			if (button != 1) return;
		}
		if (button == 0) {
			if (ui.click(mx, my)) return;
			dragging = true;
			moved = false;
			dragX = mx;
			dragY = my;
			dragCenterX = centerX;
			dragCenterZ = centerZ;
		} else if (button == 1) {
			double scale = scale(AuroraCore.get().config);
			menuBlockX = (int) Math.floor(centerX + (mx - sw / 2.0) / scale);
			menuBlockZ = (int) Math.floor(centerZ + (my - sh / 2.0) / scale);
			menuX = (int) Math.min(mx, sw - 154);
			menuY = (int) Math.min(my, sh - 52);
			menuOpen = true;
		}
	}

	public void mouseDrag(double mx, double my) {
		if (!dragging) return;
		double scale = scale(AuroraCore.get().config);
		centerX = dragCenterX - (mx - dragX) / scale;
		centerZ = dragCenterZ - (my - dragY) / scale;
		moved = true;
	}

	public void mouseUp() {
		dragging = false;
	}

	/** Zooms in (amount > 0) or out, keeping the block under the cursor in place. */
	public void scroll(double mx, double my, double amount, int sw, int sh) {
		AuroraConfig cfg = AuroraCore.get().config;
		double old = scale(cfg);
		double next = Math.max(MIN_SCALE, Math.min(MAX_SCALE, old * (amount > 0 ? 2 : 0.5)));
		if (next == old) return;
		double wx = centerX + (mx - sw / 2.0) / old, wz = centerZ + (my - sh / 2.0) / old;
		centerX = wx - (mx - sw / 2.0) / next;
		centerZ = wz - (my - sh / 2.0) / next;
		cfg.map.worldMapScale = next;
	}

	/** Saves the zoom level when the map closes. */
	public void closed() {
		AuroraCore core = AuroraCore.get();
		if (core != null) core.save();
	}
}

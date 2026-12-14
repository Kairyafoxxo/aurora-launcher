package dev.aurora.client.common;

import dev.aurora.client.common.map.MapEntity;
import dev.aurora.client.common.map.MapLayer;
import dev.aurora.client.common.map.MobFaces;

import java.util.List;

/**
 * A minimap in the style of Xaero's: square or round, turning with the player or north-up,
 * with waypoints, mob faces and player heads (names above them), and coordinates underneath.
 *
 * The map picture is built in code each frame (with the frame, border and player arrow drawn in),
 * then drawn as one texture, so it looks the same on every Minecraft version.
 */
public final class Minimap {
	/** Sizes in GUI pixels: small, medium, large. */
	public static final int[] SIZES = {80, 112, 144};
	/** Blocks per GUI pixel for zoom 1..5. */
	public static final double[] ZOOMS = {0.5, 1, 1.5, 2, 4};
	/** The picture is built at this many pixels per GUI pixel, for sharp edges. */
	private static final int RES = 2;

	private int[] px = new int[0];
	private int built = -1;
	private double lastX = Double.NaN, lastZ, lastYaw;
	private int lastRevision = -1, lastSize, lastZoom;
	private String lastShape;
	private boolean lastRotate;
	private long lastBuild;
	/** Per pixel: 0 outside, 1 dark frame, 2 accent ring, 3 map. Rebuilt only when size or shape changes. */
	private byte[] mask = new byte[0];
	private int maskSize = -1;
	private boolean maskRound;
	/** Arrow scratch buffer: 1 = arrow, 2 = outline. */
	private byte[] arrow = new byte[0];

	public static int size(AuroraConfig cfg) {
		return SIZES[Math.max(0, Math.min(SIZES.length - 1, cfg.map.size))];
	}

	public static double blocksPerPixel(AuroraConfig cfg) {
		return ZOOMS[Math.max(1, Math.min(ZOOMS.length, cfg.minimapZoom)) - 1];
	}

	/** Draws the minimap at (x, y). Returns {width, height}. */
	public int[] draw(Canvas c, int x, int y, GameState s, AuroraConfig cfg, int accent, MapLayer layer, boolean preview) {
		int size = size(cfg);
		boolean round = "round".equals(cfg.map.shape);
		int lines = (cfg.map.showCoords ? 1 : 0) + (cfg.map.showBiome ? 1 : 0);
		int textH = lines * (c.fontHeight() + 1) + (lines > 0 ? 3 : 0);
		if (preview || layer == null || !s.inWorld()) {
			drawEmpty(c, x, y, size, round, accent);
			return new int[] {size, size + textH};
		}

		double bpp = blocksPerPixel(cfg);
		boolean rotate = cfg.map.rotate;
		float yaw = s.yaw();
		double angle = rotate ? Math.toRadians(180 - yaw) : 0; // turns the world so you face up
		double cos = Math.cos(angle), sin = Math.sin(angle);

		boolean changed = rebuildIfNeeded(s, layer, cfg, size, round, rotate, bpp, cos, sin, yaw, accent);
		c.image("minimap", px, size * RES, size * RES, changed, x, y, size, size);

		int cx = x + size / 2, cy = y + size / 2;
		double radius = size / 2.0 - 3;

		// Cardinal letters around the edge
		String[] letters = {"N", "E", "S", "W"};
		double[][] dirs = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
		c.pushScale(0.75f);
		for (int i = 0; i < 4; i++) {
			double[] p = toScreen(dirs[i][0], dirs[i][1], cos, sin);
			double len = Math.hypot(p[0], p[1]);
			double ex = p[0] / len, ey = p[1] / len;
			double r = round ? radius - 2 : edgeDistance(ex, ey, radius - 2);
			int lx = (int) Math.round(cx + ex * r), ly = (int) Math.round(cy + ey * r);
			int col = i == 0 ? 0xFFFF6B6B : Colors.WHITE;
			int sx = Math.round(lx / 0.75f), sy = Math.round(ly / 0.75f);
			c.fill(sx - 5, sy - c.fontHeight() / 2 - 2, sx + 5, sy + c.fontHeight() / 2 + 1, 0xC0070912);
			c.textCentered(letters[i], sx + 1, sy - c.fontHeight() / 2, col, false);
		}
		c.popScale();

		// Mobs and players
		double range = size / 2.0 * bpp;
		AuroraCore core = AuroraCore.get();
		List<MapEntity> ents = core != null ? core.mapEntities(range * 1.5) : s.mapEntities(range * 1.5);
		String names = cfg.map.names == null ? "all" : cfg.map.names;
		for (MapEntity e : ents) {
			if (e.kind == MapEntity.PLAYER ? !cfg.map.players : e.kind == MapEntity.HOSTILE ? !cfg.map.hostile : !cfg.map.passive) continue;
			double[] p = toScreen((e.x - s.x()) / bpp, (e.z - s.z()) / bpp, cos, sin);
			if (!inside(p[0], p[1], radius - 3, round)) continue;
			int ix = (int) Math.round(cx + p[0]), iy = (int) Math.round(cy + p[1]);
			boolean label = "all".equals(names) || ("players".equals(names) && e.kind == MapEntity.PLAYER);
			drawEntity(c, e, ix, iy, 8, label ? e.name : null, cfg);
		}

		// Waypoints: kept on the edge when they're off the map
		for (AuroraConfig.Waypoint w : Waypoints.here(cfg, s)) {
			double[] p = toScreen((w.x + 0.5 - s.x()) / bpp, (w.z + 0.5 - s.z()) / bpp, cos, sin);
			double d = Math.hypot(p[0], p[1]);
			double max = round ? radius - 4 : edgeDistance(p[0] / Math.max(d, 1e-6), p[1] / Math.max(d, 1e-6), radius - 4);
			if (d > max) {
				p[0] = p[0] / d * max;
				p[1] = p[1] / d * max;
			}
			drawWaypoint(c, w, (int) Math.round(cx + p[0]), (int) Math.round(cy + p[1]));
		}

		// Coordinates and biome underneath
		int ty = y + size + 3;
		if (cfg.map.showCoords) {
			String xyz = (int) Math.floor(s.x()) + ", " + (int) Math.floor(s.y()) + ", " + (int) Math.floor(s.z());
			c.textCentered(xyz, cx, ty, Colors.WHITE, true);
			ty += c.fontHeight() + 1;
		}
		if (cfg.map.showBiome) {
			String b = s.biome();
			if (b != null) c.textCentered(b, cx, ty, 0xFFB8BEDA, true);
		}
		return new int[] {size, size + textH};
	}

	/** Screen offset (GUI pixels from the center) for a world offset in pixels. */
	private static double[] toScreen(double dx, double dz, double cos, double sin) {
		return new double[] {dx * cos - dz * sin, dx * sin + dz * cos};
	}

	/** Distance from the center to the square's edge along a unit direction. */
	private static double edgeDistance(double ex, double ey, double half) {
		double m = Math.max(Math.abs(ex), Math.abs(ey));
		return m < 1e-6 ? half : half / m;
	}

	private static boolean inside(double x, double y, double r, boolean round) {
		return round ? x * x + y * y <= r * r : Math.abs(x) <= r && Math.abs(y) <= r;
	}

	private boolean rebuildIfNeeded(GameState s, MapLayer layer, AuroraConfig cfg, int size, boolean round, boolean rotate,
			double bpp, double cos, double sin, float yaw, int accent) {
		int n = size * RES;
		long now = System.currentTimeMillis();
		boolean same = px.length == n * n && lastSize == size && lastZoom == cfg.minimapZoom && round == "round".equals(lastShape)
				&& rotate == lastRotate && Math.abs(s.x() - lastX) < 0.02 && Math.abs(s.z() - lastZ) < 0.02
				&& (!rotate || Math.abs(yaw - lastYaw) < 0.25) && (layer.revision == lastRevision || now - lastBuild < 250);
		if (same) return false;
		// Only movement or turning changed: at most 60 rebuilds a second, however high the frame rate.
		boolean layoutSame = px.length == n * n && lastSize == size && lastZoom == cfg.minimapZoom
				&& round == "round".equals(lastShape) && rotate == lastRotate;
		if (layoutSame && now - lastBuild < 16) return false;
		if (px.length != n * n) px = new int[n * n];
		lastX = s.x();
		lastZ = s.z();
		lastYaw = yaw;
		lastRevision = layer.revision;
		lastSize = size;
		lastZoom = cfg.minimapZoom;
		lastShape = round ? "round" : "square";
		lastRotate = rotate;
		lastBuild = now;
		build(s, layer, n, round, bpp / RES, cos, sin, accent);
		return true;
	}

	/** Which pixels are map, ring, frame or outside, for this size and shape. */
	private void ensureMask(int n, boolean round) {
		if (maskSize == n && maskRound == round && mask.length == n * n) return;
		mask = new byte[n * n];
		double half = n / 2.0, r2 = half * half;
		int border = 2 * RES;
		for (int j = 0; j < n; j++) {
			double v = j + 0.5 - half;
			for (int i = 0; i < n; i++) {
				double u = i + 0.5 - half;
				double edge;
				if (round) {
					double d2 = u * u + v * v;
					if (d2 > r2) continue; // 0: outside
					edge = half - Math.sqrt(d2);
				} else {
					edge = half - Math.max(Math.abs(u), Math.abs(v));
				}
				mask[j * n + i] = (byte) (edge < border * 0.5 ? 1 : edge < border ? 2 : 3);
			}
		}
		maskSize = n;
		maskRound = round;
	}

	/** Builds the picture: terrain, frame, and the player arrow. */
	private void build(GameState s, MapLayer layer, int n, boolean round, double step, double cos, double sin, int accent) {
		ensureMask(n, round);
		layer.poll();
		double half = n / 2.0;
		int frame = 0xFF0A0C14;
		int ring = Colors.withAlpha(accent, 0xE6);
		int unexplored = 0xFF10131C;
		// World position of pixel (i, j) = start + i * (du) + j * (dv); stepped instead of multiplied.
		double dux = cos * step, duz = -sin * step, dvx = sin * step, dvz = cos * step;
		double u0 = 0.5 - half, v0 = 0.5 - half;
		double rowX = s.x() + u0 * dux + v0 * dvx, rowZ = s.z() + u0 * duz + v0 * dvz;
		int lastTx = Integer.MIN_VALUE, lastTz = Integer.MIN_VALUE;
		int[] tile = null;
		final int T = MapLayer.TILE;
		for (int j = 0; j < n; j++, rowX += dvx, rowZ += dvz) {
			double wx = rowX, wz = rowZ;
			int row = j * n;
			for (int i = 0; i < n; i++, wx += dux, wz += duz) {
				int idx = row + i;
				byte m = mask[idx];
				if (m != 3) {
					px[idx] = m == 0 ? 0 : m == 1 ? frame : ring;
					continue;
				}
				int bx = (int) Math.floor(wx), bz = (int) Math.floor(wz);
				int tx = bx >> 8, tz = bz >> 8; // TILE is 256
				if (tx != lastTx || tz != lastTz) {
					lastTx = tx;
					lastTz = tz;
					tile = layer.tilePixels(tx, tz);
				}
				int col = tile == null ? 0 : tile[(bz & (T - 1)) * T + (bx & (T - 1))];
				px[idx] = col == 0 ? unexplored : col;
			}
		}
		drawArrow(n, cos, sin, s.yaw());
	}

	/** The player arrow in the middle: points up when the map turns, or the way you face when north-up. */
	private void drawArrow(int n, double cos, double sin, float yaw) {
		double a = Math.toRadians(yaw + 180); // facing as a screen angle (0 = up) in north-up mode
		double fx, fy;
		boolean rotating = Math.abs(cos - 1) > 1e-9 || Math.abs(sin) > 1e-9;
		if (rotating) {
			fx = 0;
			fy = -1;
		} else {
			fx = Math.sin(a);
			fy = -Math.cos(a);
		}
		double rx = -fy, ry = fx;
		double c0 = n / 2.0, len = 5.5 * RES, wid = 4 * RES;
		double[] tip = {c0 + fx * len, c0 + fy * len};
		double[] left = {c0 - fx * len * 0.7 + rx * wid, c0 - fy * len * 0.7 + ry * wid};
		double[] right = {c0 - fx * len * 0.7 - rx * wid, c0 - fy * len * 0.7 - ry * wid};
		double[] notch = {c0 - fx * len * 0.25, c0 - fy * len * 0.25};
		int r = (int) Math.ceil(len + RES * 2);
		int box = 2 * r + 1, x0 = (int) c0 - r, y0 = (int) c0 - r;
		if (arrow.length < box * box) arrow = new byte[box * box];
		java.util.Arrays.fill(arrow, 0, box * box, (byte) 0);
		// Pass 1: the arrow's own pixels.
		for (int j = 0; j < box; j++)
			for (int i = 0; i < box; i++) {
				double x = x0 + i + 0.5, y = y0 + j + 0.5;
				if (inTri(x, y, tip, left, notch) || inTri(x, y, tip, notch, right)) arrow[j * box + i] = 1;
			}
		// Pass 2: a dark outline around it (grow the shape by RES pixels).
		for (int j = 0; j < box; j++)
			for (int i = 0; i < box; i++) {
				if (arrow[j * box + i] != 0) continue;
				outer:
				for (int dy = -RES; dy <= RES; dy++)
					for (int dx = -RES; dx <= RES; dx++) {
						int a2 = i + dx, b2 = j + dy;
						if (a2 >= 0 && b2 >= 0 && a2 < box && b2 < box && arrow[b2 * box + a2] == 1) {
							arrow[j * box + i] = 2;
							break outer;
						}
					}
			}
		for (int j = 0; j < box; j++)
			for (int i = 0; i < box; i++) {
				byte a3 = arrow[j * box + i];
				int x = x0 + i, y = y0 + j;
				if (a3 == 0 || x < 0 || y < 0 || x >= n || y >= n) continue;
				px[y * n + x] = a3 == 1 ? Colors.WHITE : 0xFF07080D;
			}
	}

	private static boolean inTri(double x, double y, double[] a, double[] b, double[] c) {
		double d1 = (x - b[0]) * (a[1] - b[1]) - (a[0] - b[0]) * (y - b[1]);
		double d2 = (x - c[0]) * (b[1] - c[1]) - (b[0] - c[0]) * (y - c[1]);
		double d3 = (x - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (y - a[1]);
		boolean neg = d1 < 0 || d2 < 0 || d3 < 0, pos = d1 > 0 || d2 > 0 || d3 > 0;
		return !(neg && pos);
	}

	private void drawEmpty(Canvas c, int x, int y, int size, boolean round, int accent) {
		int n = size * RES;
		if (px.length != n * n) px = new int[n * n];
		double half = n / 2.0;
		for (int j = 0; j < n; j++) {
			for (int i = 0; i < n; i++) {
				double u = i + 0.5 - half, v = j + 0.5 - half;
				double edge = round ? half - Math.hypot(u, v) : half - Math.max(Math.abs(u), Math.abs(v));
				px[j * n + i] = edge < 0 ? 0 : edge < RES ? 0xFF0A0C14 : edge < RES * 2 ? Colors.withAlpha(accent, 0xE6) : 0xFF10131C;
			}
		}
		lastX = Double.NaN;
		c.image("minimap", px, n, n, true, x, y, size, size);
		c.textCentered("Minimap", x + size / 2, y + size / 2 - 4, Colors.MUTED, false);
	}

	/** A face or head with an optional name above it. */
	static void drawEntity(Canvas c, MapEntity e, int cx, int cy, int s, String label, AuroraConfig cfg) {
		int x = cx - s / 2, y = cy - s / 2;
		c.fill(x - 1, y - 1, x + s + 1, y + s + 1, e.kind == MapEntity.HOSTILE ? 0xFFB3261E : e.kind == MapEntity.PLAYER ? 0xFFFFFFFF : 0xFF0A0C14);
		c.fill(x, y, x + s, y + s, 0xFF0A0C14);
		if (!MobFaces.draw(c, e, x, y, s)) {
			int col = e.kind == MapEntity.HOSTILE ? 0xFFFF5A4E : e.kind == MapEntity.PLAYER ? 0xFFFFFFFF : 0xFF7BD88F;
			c.fill(x, y, x + s, y + s, 0xFF0A0C14);
			c.fill(x + 1, y + 1, x + s - 1, y + s - 1, col);
		}
		if (label != null && !label.isEmpty()) {
			c.pushScale(0.5f);
			int lx = cx * 2, ly = (y - 6) * 2;
			int w = c.textWidth(label);
			c.fill(lx - w / 2 - 2, ly - 1, lx + w / 2 + 2, ly + c.fontHeight(), 0x99000000);
			c.textCentered(label, lx, ly, e.kind == MapEntity.PLAYER ? Colors.WHITE : 0xFFE6E8F2, false);
			c.popScale();
		}
	}

	/** Xaero-style waypoint: a colored square with the first letter. */
	static void drawWaypoint(Canvas c, AuroraConfig.Waypoint w, int cx, int cy) {
		boolean death = Waypoints.DEATH.equals(w.name);
		String letter = death ? "x" : w.name.isEmpty() ? "?" : w.name.substring(0, 1).toUpperCase();
		int s = 9;
		int x = cx - s / 2, y = cy - s / 2;
		c.fill(x - 1, y - 1, x + s + 1, y + s + 1, 0xFF000000);
		c.fill(x, y, x + s, y + s, w.color);
		int textCol = Colors.onColor(w.color);
		c.textCentered(letter, cx + 1, y + 1, textCol, false);
	}
}

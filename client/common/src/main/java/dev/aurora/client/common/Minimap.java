package dev.aurora.client.common;

/**
 * A north-up minimap built from block map colors, refreshed a few rows per frame
 * so it never costs much at once.
 */
public final class Minimap {
	public static final int SIZE = 64;
	private static final int ROWS_PER_FRAME = 8;

	private final int[] colors = new int[SIZE * SIZE];
	private int nextRow;

	/** Samples the next few rows around the player. */
	public void update(GameState s, int zoom) {
		if (!s.inWorld()) return;
		int cx = (int) Math.floor(s.x()), cz = (int) Math.floor(s.z());
		for (int n = 0; n < ROWS_PER_FRAME; n++) {
			int r = nextRow;
			nextRow = (nextRow + 1) % SIZE;
			int z = cz + (r - SIZE / 2) * zoom;
			for (int c = 0; c < SIZE; c++) {
				int x = cx + (c - SIZE / 2) * zoom;
				colors[r * SIZE + c] = sample(s, x, z, zoom);
			}
		}
	}

	private static int sample(GameState s, int x, int z, int zoom) {
		int y = s.topY(x, z);
		if (y == Integer.MIN_VALUE) return 0;
		int rgb = s.mapColor(x, y, z);
		if (rgb == 0) return 0;
		// Shade like vanilla maps: lighter when higher than the block to the north.
		int north = s.topY(x, z - zoom);
		float shade = north == Integer.MIN_VALUE || north == y ? 1f : (y > north ? 1.12f : 0.82f);
		int r = Math.min(255, Math.round(((rgb >> 16) & 255) * shade));
		int g = Math.min(255, Math.round(((rgb >> 8) & 255) * shade));
		int b = Math.min(255, Math.round((rgb & 255) * shade));
		return 0xFF000000 | (r << 16) | (g << 8) | b;
	}

	/** Draws the map at (x, y), SIZE x SIZE pixels, with waypoints and the player. */
	public void draw(Canvas c, int x, int y, GameState s, AuroraConfig cfg, int accent, int zoom) {
		c.fill(x - 2, y - 2, x + SIZE + 2, y + SIZE + 2, 0xE011171C);
		c.fill(x, y, x + SIZE, y + SIZE, 0xFF0B0F14);
		// Run-length encode each row so long same-colored runs are one rectangle.
		for (int r = 0; r < SIZE; r++) {
			int start = 0;
			int col = colors[r * SIZE];
			for (int i = 1; i <= SIZE; i++) {
				int next = i < SIZE ? colors[r * SIZE + i] : 1;
				if (next != col) {
					if (col != 0) c.fill(x + start, y + r, x + i, y + r + 1, col);
					start = i;
					col = next;
				}
			}
		}
		c.outline(x - 1, y - 1, x + SIZE + 1, y + SIZE + 1, Colors.withAlpha(accent, 200));

		// Waypoints (clamped to the edge when off the map)
		if (s.inWorld()) {
			for (AuroraConfig.Waypoint w : Waypoints.here(cfg, s)) {
				double dx = (w.x + 0.5 - s.x()) / zoom, dz = (w.z + 0.5 - s.z()) / zoom;
				int px = Hud.clamp((int) Math.round(SIZE / 2.0 + dx), 1, SIZE - 2);
				int py = Hud.clamp((int) Math.round(SIZE / 2.0 + dz), 1, SIZE - 2);
				c.fill(x + px - 2, y + py - 2, x + px + 2, y + py + 2, 0xFF000000);
				c.fill(x + px - 1, y + py - 1, x + px + 1, y + py + 1, w.color);
			}
		}

		// Player: white dot with an accent heading line.
		int mx = x + SIZE / 2, my = y + SIZE / 2;
		double yaw = Math.toRadians(s.inWorld() ? s.yaw() : 180);
		double hx = -Math.sin(yaw), hz = Math.cos(yaw);
		for (int i = 2; i <= 6; i++) {
			int px = mx + (int) Math.round(hx * i), py = my + (int) Math.round(hz * i);
			c.fill(px, py, px + 1, py + 1, accent);
		}
		c.fill(mx - 2, my - 2, mx + 2, my + 2, 0xFF000000);
		c.fill(mx - 1, my - 1, mx + 1, my + 1, Colors.WHITE);

		// North marker
		c.fill(x + SIZE / 2 - 4, y - 2, x + SIZE / 2 + 4, y + 7, 0xE011171C);
		c.textCentered("N", x + SIZE / 2, y - 1, Colors.WHITE, false);
	}
}

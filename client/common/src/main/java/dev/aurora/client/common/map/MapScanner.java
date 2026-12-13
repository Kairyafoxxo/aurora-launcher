package dev.aurora.client.common.map;

import dev.aurora.client.common.GameState;

import java.util.ArrayList;
import java.util.List;

/**
 * Turns loaded chunks into map colors, a few chunks per tick, nearest first.
 * Slopes are lit from the north-west like Xaero's map, water shows the floor through it,
 * and in roofed dimensions (the Nether) the floor below the player is mapped instead of the roof.
 */
public final class MapScanner {
	/** Chunks scanned per tick. */
	private static final int BUDGET = 6;
	/** How far out to scan, in chunks. */
	private static final int RADIUS = 12;
	private static final int[][] ORDER = spiral(RADIUS);

	private int cursor;
	private int ticks;
	private final int[] colors = new int[16 * 16];
	private final int[] heights = new int[17 * 17];

	private static int[][] spiral(int r) {
		List<int[]> list = new ArrayList<int[]>();
		for (int dz = -r; dz <= r; dz++)
			for (int dx = -r; dx <= r; dx++)
				if (dx * dx + dz * dz <= r * r) list.add(new int[] {dx, dz});
		list.sort((a, b) -> Integer.compare(a[0] * a[0] + a[1] * a[1], b[0] * b[0] + b[1] * b[1]));
		return list.toArray(new int[0][]);
	}

	/** Call once per tick while in a world. */
	public void tick(GameState s, MapLayer layer) {
		int pcx = (int) Math.floor(s.x()) >> 4, pcz = (int) Math.floor(s.z()) >> 4;
		boolean cave = s.hasCeiling();
		int caveTop = (int) Math.floor(s.y()) + 2;
		ticks++;
		// The player's own area refreshes often so building shows up quickly.
		if (ticks % 10 == 0) {
			for (int dz = -1; dz <= 1; dz++)
				for (int dx = -1; dx <= 1; dx++) scanChunk(s, layer, pcx + dx, pcz + dz, cave, caveTop);
		}
		for (int n = 0; n < BUDGET; n++) {
			int[] o = ORDER[cursor];
			cursor = (cursor + 1) % ORDER.length;
			scanChunk(s, layer, pcx + o[0], pcz + o[1], cave, caveTop);
		}
	}

	private void scanChunk(GameState s, MapLayer layer, int cx, int cz, boolean cave, int caveTop) {
		if (!s.chunkLoaded(cx, cz)) return;
		int bx = cx * 16, bz = cz * 16;
		// Heights for this chunk plus one row/column to the north and west, for slope light.
		for (int z = -1; z < 16; z++)
			for (int x = -1; x < 16; x++) heights[(z + 1) * 17 + x + 1] = surface(s, bx + x, bz + z, cave, caveTop);
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int y = heights[(z + 1) * 17 + x + 1];
				colors[z * 16 + x] = y == Integer.MIN_VALUE ? 0 : color(s, bx + x, y, bz + z, x, z);
			}
		}
		layer.putChunk(cx, cz, colors);
	}

	/** The Y of the block seen from above, or Integer.MIN_VALUE if unknown. */
	private static int surface(GameState s, int x, int z, boolean cave, int caveTop) {
		if (!cave) return s.topY(x, z);
		int top = s.topY(x, z);
		if (top == Integer.MIN_VALUE) return top;
		int y = Math.min(caveTop, top);
		// Climb down out of any block we start inside, then down through air to the floor.
		int limit = y - 64;
		while (y > limit && !s.isAir(x, y, z)) y--;
		while (y > limit && s.isAir(x, y, z)) y--;
		return y <= limit ? Integer.MIN_VALUE : y;
	}

	private int color(GameState s, int x, int y, int z, int lx, int lz) {
		int c = s.blockColor(x, y, z);
		if (c == 0) return 0;
		if (s.isWater(x, y, z)) {
			int depth = 1;
			while (depth < 24 && s.isWater(x, y - depth, z)) depth++;
			int floor = s.blockColor(x, y - depth, z);
			if (floor == 0 || depth >= 24) floor = c;
			float t = Math.min(0.88f, 0.55f + depth * 0.035f);
			return 0xFF000000 | mix(floor, c, t);
		}
		int h = heights[(lz + 1) * 17 + lx + 1];
		int west = heights[(lz + 1) * 17 + lx], north = heights[lz * 17 + lx + 1];
		float shade = 1f;
		if (west != Integer.MIN_VALUE && north != Integer.MIN_VALUE) {
			float diff = h - (west + north) / 2f;
			shade = 1f + Math.max(-5f, Math.min(5f, diff)) * 0.055f;
		}
		return 0xFF000000 | scale(c, shade);
	}

	static int mix(int a, int b, float t) {
		int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
		int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
		int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
		return (r << 16) | (g << 8) | bl;
	}

	static int scale(int c, float f) {
		int r = Math.min(255, Math.round(((c >> 16) & 255) * f));
		int g = Math.min(255, Math.round(((c >> 8) & 255) * f));
		int b = Math.min(255, Math.round((c & 255) * f));
		return (r << 16) | (g << 8) | b;
	}
}

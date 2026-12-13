package dev.aurora.client.common.map;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/**
 * The explored map of one dimension in one world, as 256x256-block tiles.
 * Tiles load from disk on a background thread and are saved when they change.
 * Each tile also keeps smaller copies (1 pixel per 4 and per 16 blocks) for the zoomed-out world map.
 */
public final class MapLayer {
	public static final int TILE = 256;
	private static final int MAGIC = 0x41524D31; // "ARM1"
	/** Full-size tiles kept in memory; smaller copies are always kept. */
	private static final int MAX_FULL = 64;

	private static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "Aurora map IO");
		t.setDaemon(true);
		return t;
	});

	public final File dir;
	private final Map<Long, Tile> tiles = new HashMap<Long, Tile>();
	private final Map<Long, Boolean> loading = new ConcurrentHashMap<Long, Boolean>();
	private final Map<Long, Tile> loaded = new ConcurrentHashMap<Long, Tile>();
	/** Changes whenever any tile changes, so views know to redraw. */
	public volatile int revision;

	public MapLayer(File dir) {
		this.dir = dir;
	}

	static final class Tile {
		final int tx, tz;
		int[] full; // ARGB, 0 = unexplored
		final int[] lod4 = new int[64 * 64];
		final int[] lod16 = new int[16 * 16];
		boolean dirty;
		boolean onDisk;
		long used;

		Tile(int tx, int tz) {
			this.tx = tx;
			this.tz = tz;
		}
	}

	private static long key(int tx, int tz) {
		return ((long) tx << 32) ^ (tz & 0xFFFFFFFFL);
	}

	private File file(int tx, int tz) {
		return new File(dir, tx + "_" + tz + ".bin");
	}

	/** Moves tiles finished by the IO thread into the map. Call on the game thread. */
	private void collect() {
		if (loaded.isEmpty()) return;
		for (Iterator<Map.Entry<Long, Tile>> it = loaded.entrySet().iterator(); it.hasNext();) {
			Map.Entry<Long, Tile> e = it.next();
			it.remove();
			Tile have = tiles.get(e.getKey());
			if (have == null) tiles.put(e.getKey(), e.getValue());
			else if (have.full == null && e.getValue().full != null) {
				// Loaded again for full detail; keep anything scanned meanwhile.
				have.full = e.getValue().full;
			}
			loading.remove(e.getKey());
			revision++;
		}
	}

	/** The tile, or null while it's loading (or if nothing was ever seen there and {@code create} is false). */
	private Tile tile(int tx, int tz, boolean create, boolean needFull) {
		long k = key(tx, tz);
		Tile t = tiles.get(k);
		if (t != null && (t.full != null || !needFull)) {
			t.used = System.nanoTime();
			return t;
		}
		if (t != null && t.full == null && !t.onDisk) {
			// Only ever kept small; nothing on disk to load.
			t.full = new int[TILE * TILE];
			return t;
		}
		File f = file(tx, tz);
		if (!loading.containsKey(k) && (t != null || f.isFile())) {
			loading.put(k, Boolean.TRUE);
			final int ftx = tx, ftz = tz;
			IO.execute(() -> {
				Tile n = new Tile(ftx, ftz);
				n.full = read(file(ftx, ftz));
				n.onDisk = true;
				if (n.full == null) n.full = new int[TILE * TILE];
				rebuildLod(n);
				loaded.put(key(ftx, ftz), n);
			});
		}
		if (t == null && create && !f.isFile()) {
			t = new Tile(tx, tz);
			t.full = new int[TILE * TILE];
			t.used = System.nanoTime();
			tiles.put(k, t);
			return t;
		}
		return null;
	}

	/** Picks up tiles that finished loading. Call once per frame before {@link #tilePixels}. */
	public void poll() {
		collect();
	}

	/** A tile's pixels (256x256 ARGB, row-major), or null if unexplored or still loading. */
	public int[] tilePixels(int tx, int tz) {
		Tile t = tile(tx, tz, false, true);
		return t == null ? null : t.full;
	}

	/** Color at a block (0 if unexplored or still loading). */
	public int color(int bx, int bz) {
		Tile t = tile(Math.floorDiv(bx, TILE), Math.floorDiv(bz, TILE), false, true);
		if (t == null || t.full == null) return 0;
		return t.full[Math.floorMod(bz, TILE) * TILE + Math.floorMod(bx, TILE)];
	}

	/**
	 * Fills {@code out} (w x h, row-major) with the map seen from above: pixel (i, j) shows the block at
	 * (x0 + i * step, z0 + j * step). Blocks per pixel above 2 use the smaller copies.
	 */
	public void sample(int[] out, int w, int h, double x0, double z0, double step) {
		collect();
		int lod = step >= 12 ? 16 : step >= 3 ? 4 : 1;
		int lodSize = TILE / lod;
		int lastTx = Integer.MIN_VALUE, lastTz = Integer.MIN_VALUE;
		int[] arr = null;
		for (int j = 0; j < h; j++) {
			int bz = (int) Math.floor(z0 + j * step);
			int tz = Math.floorDiv(bz, TILE);
			int lz = Math.floorMod(bz, TILE) / lod;
			for (int i = 0; i < w; i++) {
				int bx = (int) Math.floor(x0 + i * step);
				int tx = Math.floorDiv(bx, TILE);
				if (tx != lastTx || tz != lastTz) {
					lastTx = tx;
					lastTz = tz;
					Tile t = tile(tx, tz, false, lod == 1);
					arr = t == null ? null : lod == 1 ? t.full : lod == 4 ? t.lod4 : t.lod16;
				}
				out[j * w + i] = arr == null ? 0 : arr[lz * lodSize + Math.floorMod(bx, TILE) / lod];
			}
		}
	}

	/** Writes one scanned 16x16 chunk (colors row-major, x fastest). */
	public void putChunk(int cx, int cz, int[] colors) {
		collect();
		int bx = cx * 16, bz = cz * 16;
		int tx = Math.floorDiv(bx, TILE), tz = Math.floorDiv(bz, TILE);
		Tile t = tile(tx, tz, true, true);
		if (t == null) return; // loading; it'll be rescanned soon
		int ox = Math.floorMod(bx, TILE), oz = Math.floorMod(bz, TILE);
		boolean changed = false;
		for (int z = 0; z < 16; z++) {
			for (int x = 0; x < 16; x++) {
				int c = colors[z * 16 + x];
				if (c == 0) continue;
				int i = (oz + z) * TILE + ox + x;
				if (t.full[i] != c) {
					t.full[i] = c;
					changed = true;
				}
			}
		}
		if (changed) {
			t.dirty = true;
			updateLod(t, ox, oz);
			revision++;
		}
	}

	private static int average(int[] src, int srcW, int x0, int z0, int n) {
		int r = 0, g = 0, b = 0, count = 0;
		for (int z = 0; z < n; z++) {
			for (int x = 0; x < n; x++) {
				int c = src[(z0 + z) * srcW + x0 + x];
				if (c == 0) continue;
				r += (c >> 16) & 255;
				g += (c >> 8) & 255;
				b += c & 255;
				count++;
			}
		}
		if (count == 0) return 0;
		return 0xFF000000 | ((r / count) << 16) | ((g / count) << 8) | (b / count);
	}

	private static void updateLod(Tile t, int ox, int oz) {
		for (int z = oz; z < oz + 16; z += 4)
			for (int x = ox; x < ox + 16; x += 4) t.lod4[(z / 4) * 64 + x / 4] = average(t.full, TILE, x, z, 4);
		t.lod16[(oz / 16) * 16 + ox / 16] = average(t.lod4, 64, ox / 4, oz / 4, 4);
	}

	private static void rebuildLod(Tile t) {
		for (int z = 0; z < 64; z++)
			for (int x = 0; x < 64; x++) t.lod4[z * 64 + x] = average(t.full, TILE, x * 4, z * 4, 4);
		for (int z = 0; z < 16; z++)
			for (int x = 0; x < 16; x++) t.lod16[z * 16 + x] = average(t.lod4, 64, x * 4, z * 4, 4);
	}

	/** Starts loading the small copies of every saved tile, for the zoomed-out world map. */
	public void preloadAll() {
		File[] files = dir.listFiles();
		if (files == null) return;
		for (File f : files) {
			String n = f.getName();
			if (!n.endsWith(".bin")) continue;
			try {
				String[] p = n.substring(0, n.length() - 4).split("_");
				tile(Integer.parseInt(p[0]), Integer.parseInt(p[1]), false, false);
			} catch (RuntimeException ignored) {
			}
		}
	}

	/** Saves changed tiles and drops full-size tiles that haven't been used lately. */
	public void flush(boolean all) {
		collect();
		List<Tile> full = new ArrayList<Tile>();
		for (Tile t : tiles.values()) {
			if (t.dirty) {
				final int[] copy = t.full.clone();
				final File f = file(t.tx, t.tz);
				t.dirty = false;
				t.onDisk = true;
				IO.execute(() -> write(f, copy));
			}
			if (t.full != null) full.add(t);
		}
		if (all || full.size() > MAX_FULL) {
			full.sort((a, b) -> Long.compare(b.used, a.used));
			long cutoff = System.nanoTime() - 5_000_000_000L;
			for (int i = all ? 0 : MAX_FULL; i < full.size(); i++) {
				Tile t = full.get(i);
				if (all || t.used < cutoff) t.full = null;
			}
		}
	}

	/** Waits for pending saves (when leaving a world or quitting). */
	public static void awaitWrites() {
		try {
			IO.submit(() -> { }).get();
		} catch (Exception ignored) {
		}
	}

	private static int[] read(File f) {
		if (!f.isFile()) return null;
		try (DataInputStream in = new DataInputStream(new InflaterInputStream(new FileInputStream(f), new java.util.zip.Inflater(), 65536))) {
			if (in.readInt() != MAGIC) return null;
			int[] px = new int[TILE * TILE];
			for (int i = 0; i < px.length; i++) {
				int rgb = in.readUnsignedByte() << 16 | in.readUnsignedByte() << 8 | in.readUnsignedByte();
				boolean seen = in.readUnsignedByte() != 0;
				px[i] = seen ? 0xFF000000 | rgb : 0;
			}
			return px;
		} catch (IOException e) {
			return null;
		}
	}

	private static void write(File f, int[] px) {
		f.getParentFile().mkdirs();
		File tmp = new File(f.getPath() + ".tmp");
		try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(new FileOutputStream(tmp), new java.util.zip.Deflater(6), 65536))) {
			out.writeInt(MAGIC);
			byte[] row = new byte[TILE * 4];
			for (int z = 0; z < TILE; z++) {
				for (int x = 0; x < TILE; x++) {
					int c = px[z * TILE + x];
					row[x * 4] = (byte) (c >> 16);
					row[x * 4 + 1] = (byte) (c >> 8);
					row[x * 4 + 2] = (byte) c;
					row[x * 4 + 3] = (byte) (c == 0 ? 0 : 1);
				}
				out.write(row);
			}
		} catch (IOException e) {
			tmp.delete();
			return;
		}
		if (!tmp.renameTo(f)) {
			f.delete();
			tmp.renameTo(f);
		}
	}
}

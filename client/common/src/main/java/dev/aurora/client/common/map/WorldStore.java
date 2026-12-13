package dev.aurora.client.common.map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import dev.aurora.client.common.AuroraConfig;
import dev.aurora.client.common.GameState;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Everything Aurora remembers about one world: its waypoints and explored map.
 * Singleplayer worlds keep it inside their own save folder (saves/&lt;world&gt;/aurora), so a new
 * world never inherits another's waypoints, even with the same name, and copying a world copies them.
 * Servers keep it under config/aurora-client/servers/&lt;address&gt;.
 */
public final class WorldStore {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Charset UTF8 = Charset.forName("UTF-8");

	public final String key;
	public final File dir;
	public final List<AuroraConfig.Waypoint> waypoints;
	private final Map<String, MapLayer> layers = new HashMap<String, MapLayer>();

	private WorldStore(String key, File dir, List<AuroraConfig.Waypoint> waypoints) {
		this.key = key;
		this.dir = dir;
		this.waypoints = waypoints;
	}

	/** Where this world's data lives. */
	public static File dirFor(File configDir, GameState s) {
		File sp = s.singleplayerWorldDir();
		if (sp != null) return new File(sp, "aurora");
		return new File(new File(configDir, "servers"), safe(s.worldKey()));
	}

	static String safe(String key) {
		String k = key.startsWith("mp:") ? key.substring(3) : key;
		StringBuilder b = new StringBuilder();
		for (char ch : k.toLowerCase().toCharArray()) b.append(Character.isLetterOrDigit(ch) || ch == '.' || ch == '-' ? ch : '_');
		return b.length() == 0 ? "unknown" : b.toString();
	}

	/**
	 * Opens a world's store. Waypoints saved in the old place (Aurora's settings file, keyed by world name)
	 * move here the first time; {@code migrated} is set when that happened so settings get saved.
	 */
	public static WorldStore open(String key, File dir, AuroraConfig cfg, boolean[] migrated) {
		File f = new File(dir, "waypoints.json");
		List<AuroraConfig.Waypoint> list = null;
		if (f.isFile()) {
			try (Reader r = new InputStreamReader(new FileInputStream(f), UTF8)) {
				list = GSON.fromJson(r, new TypeToken<List<AuroraConfig.Waypoint>>() { }.getType());
			} catch (Exception e) {
				System.err.println("[Aurora] Couldn't read " + f + ": " + e);
			}
		} else if (cfg.waypoints != null && cfg.waypoints.containsKey(key)) {
			list = cfg.waypoints.remove(key);
			migrated[0] = true;
		}
		if (list == null) list = new ArrayList<AuroraConfig.Waypoint>();
		list.removeIf(w -> w == null || w.name == null || w.dimension == null);
		WorldStore s = new WorldStore(key, dir, list);
		if (migrated[0]) s.saveWaypoints();
		return s;
	}

	public void saveWaypoints() {
		File f = new File(dir, "waypoints.json");
		dir.mkdirs();
		File tmp = new File(f.getPath() + ".tmp");
		try (Writer w = new OutputStreamWriter(new FileOutputStream(tmp), UTF8)) {
			GSON.toJson(waypoints, w);
		} catch (Exception e) {
			System.err.println("[Aurora] Couldn't save waypoints: " + e);
			return;
		}
		if (f.exists()) f.delete();
		tmp.renameTo(f);
	}

	/** The explored map of a dimension. */
	public MapLayer layer(String dimension) {
		MapLayer l = layers.get(dimension);
		if (l == null) {
			l = new MapLayer(new File(new File(dir, "map"), safe(dimension.replace(':', '_'))));
			layers.put(dimension, l);
		}
		return l;
	}

	/** Saves changed map tiles; {@code all} also frees memory (leaving the world). */
	public void flush(boolean all) {
		for (MapLayer l : layers.values()) l.flush(all);
	}

	public void close() {
		saveWaypoints();
		flush(true);
		MapLayer.awaitWrites();
	}
}

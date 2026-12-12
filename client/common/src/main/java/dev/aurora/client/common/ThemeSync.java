package dev.aurora.client.common;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.Reader;

/**
 * Reads config/aurora-client/theme.json, which Aurora Launcher writes before each launch,
 * so in-game menus use the same accent color as the launcher.
 */
public final class ThemeSync {
	private ThemeSync() {
	}

	/** Returns the launcher's accent color, or null if the game wasn't started by Aurora. */
	@SuppressWarnings("deprecation")
	public static Integer launcherAccent(File configDir) {
		File f = new File(configDir, "theme.json");
		if (!f.isFile()) return null;
		Reader r = null;
		try {
			r = new InputStreamReader(new FileInputStream(f), "UTF-8");
			// new JsonParser().parse(...) works on both old (1.8.9) and new Gson.
			JsonObject o = new JsonParser().parse(r).getAsJsonObject();
			if (!o.has("accent")) return null;
			int c = Colors.parseHex(o.get("accent").getAsString(), 0);
			return c == 0 ? null : c;
		} catch (Exception e) {
			return null;
		} finally {
			AuroraConfig.closeQuietly(r);
		}
	}
}

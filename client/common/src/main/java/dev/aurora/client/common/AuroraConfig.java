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

		public Widget() {
		}

		Widget(boolean enabled, float x, float y) {
			this.enabled = enabled;
			this.x = x;
			this.y = y;
		}
	}

	public Map<String, Widget> widgets = new LinkedHashMap<String, Widget>();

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
	public String accent = "#3b5bff";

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

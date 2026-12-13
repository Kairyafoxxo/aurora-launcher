package dev.aurora.client.common;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Draws the HUD widgets. Shared by every Minecraft version. */
public final class Hud {
	/** General-purpose widgets, in settings order. */
	public static final List<String> GENERAL = Arrays.asList("fps", "coords", "sprint", "armor", "effects", "compass", "minimap",
			"ping", "memory", "biome", "clock", "worldtime", "speed", "server", "session");
	/** PvP widgets, in settings order. */
	public static final List<String> PVP = Arrays.asList("keystrokes", "cps", "combo", "reach", "target", "held", "arrows", "potions");
	public static final List<String> ORDER = new ArrayList<String>();

	static {
		ORDER.addAll(GENERAL);
		ORDER.addAll(PVP);
	}

	public static String title(String id) {
		if ("fps".equals(id)) return "FPS";
		if ("coords".equals(id)) return "Coordinates";
		if ("sprint".equals(id)) return "Sprint status";
		if ("cps".equals(id)) return "Clicks per second";
		if ("keystrokes".equals(id)) return "Keystrokes";
		if ("armor".equals(id)) return "Armor";
		if ("effects".equals(id)) return "Potion effects";
		if ("compass".equals(id)) return "Compass and waypoints";
		if ("minimap".equals(id)) return "Minimap";
		if ("ping".equals(id)) return "Ping";
		if ("memory".equals(id)) return "Memory use";
		if ("biome".equals(id)) return "Biome";
		if ("clock".equals(id)) return "Clock";
		if ("worldtime".equals(id)) return "World time and day";
		if ("speed".equals(id)) return "Speed";
		if ("server".equals(id)) return "Server address";
		if ("session".equals(id)) return "Session time";
		if ("combo".equals(id)) return "Combo counter";
		if ("reach".equals(id)) return "Reach";
		if ("target".equals(id)) return "Target";
		if ("held".equals(id)) return "Held item count";
		if ("arrows".equals(id)) return "Arrow count";
		if ("potions".equals(id)) return "Potion count";
		return id;
	}

	/** Where a widget was drawn, for the layout editor. */
	public static final class Bounds {
		public final String id;
		public final int x, y, w, h;
		public final boolean enabled;

		Bounds(String id, int x, int y, int w, int h, boolean enabled) {
			this.id = id;
			this.x = x;
			this.y = y;
			this.w = w;
			this.h = h;
			this.enabled = enabled;
		}

		public boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	/** Everything a frame needs, bundled so widgets stay simple. */
	public static final class Frame {
		public Canvas c;
		public GameState s;
		public AuroraConfig cfg;
		public Counters counters;
		public int accent;
		public int screenW, screenH;
		/** Layout editor: draw every widget (disabled ones dimmed) with sample data if needed. */
		public boolean editing;
		public boolean sprintToggled;
	}

	private static final int PAD = 4;

	public static List<Bounds> render(Frame f) {
		List<Bounds> out = new ArrayList<Bounds>();
		for (String id : ORDER) {
			AuroraConfig.Widget w = f.cfg.widget(id);
			if (w == null || (!w.enabled && !f.editing)) continue;
			Canvas measure = new MeasureCanvas(f.c);
			int[] size = draw(id, f, measure, 0, 0);
			if (size == null) continue; // nothing to show right now
			float sc = Math.max(0.5f, Math.min(2f, w.scale));
			int sw = Math.round(size[0] * sc), sh = Math.round(size[1] * sc);
			int x = clamp(Math.round(w.x * f.screenW), 0, Math.max(0, f.screenW - sw));
			int y = clamp(Math.round(w.y * f.screenH), 0, Math.max(0, f.screenH - sh));
			if (sc == 1f) {
				draw(id, f, f.c, x, y);
			} else {
				f.c.pushScale(sc);
				draw(id, f, f.c, Math.round(x / sc), Math.round(y / sc));
				f.c.popScale();
			}
			if (f.editing && !w.enabled) f.c.fill(x, y, x + sw, y + sh, 0x99000000);
			out.add(new Bounds(id, x, y, sw, sh, w.enabled));
		}
		return out;
	}

	static int clamp(int v, int lo, int hi) {
		return Math.max(lo, Math.min(hi, v));
	}

	// ---------- widgets: each draws at (x, y) and returns {width, height}, or null to hide ----------

	private static int[] draw(String id, Frame f, Canvas c, int x, int y) {
		if ("fps".equals(id)) return lines(f, c, x, y, new String[][] {{"FPS ", String.valueOf(f.counters.fps())}});
		if ("coords".equals(id)) return coords(f, c, x, y);
		if ("sprint".equals(id)) return sprint(f, c, x, y);
		if ("cps".equals(id)) return lines(f, c, x, y, new String[][] {{"CPS ", f.counters.leftCps() + " | " + f.counters.rightCps()}});
		if ("keystrokes".equals(id)) return keystrokes(f, c, x, y);
		if ("armor".equals(id)) return armor(f, c, x, y);
		if ("effects".equals(id)) return effects(f, c, x, y);
		if ("compass".equals(id)) return compass(f, c, x, y);
		if ("minimap".equals(id)) return minimap(f, c, x, y);
		if ("ping".equals(id)) return ping(f, c, x, y);
		if ("memory".equals(id)) return memory(f, c, x, y);
		if ("biome".equals(id)) return biome(f, c, x, y);
		if ("clock".equals(id)) return lines(f, c, x, y, new String[][] {{"Time ", clock(f.cfg.clock24h)}});
		if ("worldtime".equals(id)) return worldTime(f, c, x, y);
		if ("speed".equals(id)) return speed(f, c, x, y);
		if ("server".equals(id)) return server(f, c, x, y);
		if ("session".equals(id)) return session(f, c, x, y);
		if ("combo".equals(id)) return combo(f, c, x, y);
		if ("reach".equals(id)) return reach(f, c, x, y);
		if ("target".equals(id)) return target(f, c, x, y);
		if ("held".equals(id)) return itemCount(f, c, x, y, f.s.inWorld() ? f.s.held() : null, "Blocks", 64);
		if ("arrows".equals(id)) return itemCount(f, c, x, y, f.s.inWorld() ? f.s.arrows() : null, "Arrows", 32);
		if ("potions".equals(id)) return itemCount(f, c, x, y, f.s.inWorld() ? f.s.potions() : null, "Potions", 6);
		return null;
	}

	// ---------- general info ----------

	private static int[] ping(Frame f, Canvas c, int x, int y) {
		int p = f.s.inWorld() ? f.s.ping() : -1;
		if (p < 0 && !f.editing) return null;
		if (p < 0) p = 42;
		return lines(f, c, x, y, new String[][] {{"Ping ", p + " ms"}});
	}

	private static int[] memory(Frame f, Canvas c, int x, int y) {
		Runtime rt = Runtime.getRuntime();
		long used = rt.totalMemory() - rt.freeMemory(), max = rt.maxMemory();
		int pct = max > 0 ? (int) (used * 100 / max) : 0;
		return lines(f, c, x, y, new String[][] {{"RAM ", String.format(Locale.ROOT, "%d%%  %d/%d MB", pct, used >> 20, max >> 20)}});
	}

	private static int[] biome(Frame f, Canvas c, int x, int y) {
		String b = f.s.inWorld() ? f.s.biome() : null;
		if (b == null && !f.editing) return null;
		return lines(f, c, x, y, new String[][] {{"Biome ", b != null ? b : "Plains"}});
	}

	public static String clock(boolean twentyFourHour) {
		return new java.text.SimpleDateFormat(twentyFourHour ? "HH:mm" : "h:mm a", Locale.ROOT).format(new java.util.Date());
	}

	private static int[] worldTime(Frame f, Canvas c, int x, int y) {
		long t = f.s.inWorld() ? f.s.dayTime() : -1;
		if (t < 0 && !f.editing) return null;
		if (t < 0) t = 30000;
		long day = t / 24000 + 1;
		long inDay = t % 24000;
		// Tick 0 is 6:00 in the morning.
		int minutes = (int) (((inDay + 6000) % 24000) * 60 / 1000);
		String time = String.format(Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
		return lines(f, c, x, y, new String[][] {{"Day ", day + "  " + time}});
	}

	private static int[] speed(Frame f, Canvas c, int x, int y) {
		AuroraCore core = AuroraCore.get();
		double v = core != null ? core.speed() : 0;
		if (f.editing && v == 0) v = 5.6;
		return lines(f, c, x, y, new String[][] {{"Speed ", String.format(Locale.ROOT, "%.2f m/s", v)}});
	}

	private static int[] server(Frame f, Canvas c, int x, int y) {
		if (!f.s.inWorld() && !f.editing) return null;
		String a = f.s.inWorld() ? f.s.serverAddress() : "play.example.net";
		return lines(f, c, x, y, new String[][] {{"", a != null ? a : "Singleplayer"}});
	}

	private static int[] session(Frame f, Canvas c, int x, int y) {
		AuroraCore core = AuroraCore.get();
		long ms = core != null ? core.sessionMillis() : 0;
		if (ms == 0 && !f.editing) return null;
		if (ms == 0) ms = 1234000;
		long s = ms / 1000;
		String text = s >= 3600 ? String.format(Locale.ROOT, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
				: String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
		return lines(f, c, x, y, new String[][] {{"Session ", text}});
	}

	// ---------- PvP ----------

	private static int[] combo(Frame f, Canvas c, int x, int y) {
		AuroraCore core = AuroraCore.get();
		int n = core != null ? core.combat.combo() : 0;
		if (n < 2 && !f.editing) return null;
		if (n < 2) n = 4;
		return lines(f, c, x, y, new String[][] {{"Combo ", String.valueOf(n)}});
	}

	private static int[] reach(Frame f, Canvas c, int x, int y) {
		AuroraCore core = AuroraCore.get();
		double r = core != null ? core.combat.reach() : -1;
		if (r < 0 && !f.editing) return null;
		if (r < 0) r = 2.87;
		return lines(f, c, x, y, new String[][] {{"Reach ", String.format(Locale.ROOT, "%.2f", r)}});
	}

	private static int[] target(Frame f, Canvas c, int x, int y) {
		GameState.Target t = f.s.inWorld() ? f.s.target() : null;
		if (t == null) {
			if (!f.editing) return null;
			t = new GameState.Target("Steve", 13f, 20f, 3.1);
		}
		int left = f.cfg.hudAccentBar ? PAD + 2 : PAD;
		String hp = String.format(Locale.ROOT, "%.1f / %.0f", t.health, t.maxHealth);
		String dist = String.format(Locale.ROOT, "%.1fm", t.distance);
		int w = Math.max(110, Math.max(c.textWidth(t.name) + c.textWidth(dist) + 10, c.textWidth(hp)));
		int lh = c.fontHeight() + 2;
		int bw = w + left + PAD, bh = PAD * 2 + lh * 2 + 6;
		panel(f, c, x, y, bw, bh);
		int ty = y + PAD;
		c.text(t.name, x + left, ty, Colors.WHITE, f.cfg.hudTextShadow);
		c.text(dist, x + bw - PAD - c.textWidth(dist), ty, Colors.MUTED, f.cfg.hudTextShadow);
		ty += lh + 1;
		float frac = t.maxHealth > 0 ? Math.max(0f, Math.min(1f, t.health / t.maxHealth)) : 0f;
		int barW = bw - left - PAD;
		c.fill(x + left, ty, x + left + barW, ty + 4, 0x40FFFFFF);
		c.fill(x + left, ty, x + left + Math.round(barW * frac), ty + 4, Colors.durability(frac));
		ty += 7;
		c.text(hp, x + left, ty, Colors.TEXT, f.cfg.hudTextShadow);
		return new int[] {bw, bh};
	}

	private static int[] itemCount(Frame f, Canvas c, int x, int y, GameState.ItemCount item, String sample, int sampleCount) {
		if (item == null || (item.count == 0 && item.stack == null)) {
			if (!f.editing) return null;
			item = new GameState.ItemCount(null, sample, sampleCount);
		}
		String n = String.valueOf(item.count);
		int left = f.cfg.hudAccentBar ? PAD + 2 : PAD;
		boolean icon = item.stack != null;
		int w = (icon ? 18 : c.textWidth(item.name) + 6) + c.textWidth(n);
		int bw = w + left + PAD, bh = icon ? 16 + PAD * 2 - 2 : c.fontHeight() + PAD * 2;
		panel(f, c, x, y, bw, bh);
		int tx = x + left;
		int ty = y + (bh - c.fontHeight()) / 2 + 1;
		if (icon) {
			c.item(item.stack, tx, y + PAD - 1);
			tx += 18;
		} else {
			c.text(item.name, tx, ty, Colors.mix(f.accent, Colors.WHITE, 0.55f), f.cfg.hudTextShadow);
			tx += c.textWidth(item.name) + 6;
		}
		c.text(n, tx, ty, item.count == 0 ? 0xFFEF4444 : Colors.WHITE, f.cfg.hudTextShadow);
		return new int[] {bw, bh};
	}

	private static void panel(Frame f, Canvas c, int x, int y, int w, int h) {
		if (f.cfg.hudBackground) {
			c.fill(x, y, x + w, y + h, Colors.HUD_GLASS);
			c.outline(x, y, x + w, y + h, Colors.BORDER);
		}
		if (f.cfg.hudAccentBar) {
			c.fill(x, y, x + 1, y + h, f.accent);
			c.fill(x + 1, y, x + 2, y + h, Colors.withAlpha(f.accent, 0x50));
		}
	}

	/** Rows of [label, value]; labels muted, values white. */
	private static int[] lines(Frame f, Canvas c, int x, int y, String[][] rows) {
		int lh = c.fontHeight() + 2;
		int w = 0;
		for (String[] r : rows) w = Math.max(w, c.textWidth(r[0]) + c.textWidth(r[1]));
		int left = f.cfg.hudAccentBar ? PAD + 2 : PAD;
		int bw = w + left + PAD, bh = rows.length * lh + PAD * 2 - 2;
		panel(f, c, x, y, bw, bh);
		int ty = y + PAD;
		for (String[] r : rows) {
			c.text(r[0], x + left, ty, Colors.mix(f.accent, Colors.WHITE, 0.55f), f.cfg.hudTextShadow);
			c.text(r[1], x + left + c.textWidth(r[0]), ty, Colors.WHITE, f.cfg.hudTextShadow);
			ty += lh;
		}
		return new int[] {bw, bh};
	}

	private static int[] coords(Frame f, Canvas c, int x, int y) {
		double px = f.s.inWorld() ? f.s.x() : 120.5, py = f.s.inWorld() ? f.s.y() : 64, pz = f.s.inWorld() ? f.s.z() : -330.5;
		float yaw = f.s.inWorld() ? f.s.yaw() : 180;
		return lines(f, c, x, y, new String[][] {
				{"XYZ ", String.format(Locale.ROOT, "%.0f %.0f %.0f", Math.floor(px), Math.floor(py), Math.floor(pz))},
				{"Facing ", facing(yaw)},
		});
	}

	/** Minecraft yaw: 0 = south (+Z), 90 = west (-X), 180 = north (-Z), 270 = east (+X). */
	public static String facing(float yaw) {
		float y = ((yaw % 360) + 360) % 360;
		int i = Math.round(y / 90f) % 4;
		switch (i) {
			case 0: return "South (+Z)";
			case 1: return "West (-X)";
			case 2: return "North (-Z)";
			default: return "East (+X)";
		}
	}

	private static int[] sprint(Frame f, Canvas c, int x, int y) {
		String text;
		if (f.sprintToggled) text = "Sprinting (toggled)";
		else if (f.s.inWorld() && f.s.sprinting()) text = "Sprinting";
		else if (f.editing) text = "Sprinting (toggled)";
		else return null;
		return lines(f, c, x, y, new String[][] {{"", text}});
	}

	private static int[] keystrokes(Frame f, Canvas c, int x, int y) {
		int k = 22, g = 2;
		int w = k * 3 + g * 2;
		key(f, c, x + k + g, y, k, k, "W", f.s.forwardDown(), null);
		int r2 = y + k + g;
		key(f, c, x, r2, k, k, "A", f.s.leftDown(), null);
		key(f, c, x + k + g, r2, k, k, "S", f.s.backDown(), null);
		key(f, c, x + (k + g) * 2, r2, k, k, "D", f.s.rightDown(), null);
		int r3 = r2 + k + g, half = (w - g) / 2;
		key(f, c, x, r3, half, k, "LMB", f.s.attackDown(), f.counters.leftCps() + " CPS");
		key(f, c, x + half + g, r3, w - half - g, k, "RMB", f.s.useDown(), f.counters.rightCps() + " CPS");
		int r4 = r3 + k + g;
		key(f, c, x, r4, w, 12, "", f.s.jumpDown(), null);
		c.fill(x + w / 2 - 10, r4 + 5, x + w / 2 + 10, r4 + 7, f.s.jumpDown() ? Colors.PAGE : Colors.WHITE);
		return new int[] {w, r4 + 12 - y};
	}

	private static void key(Frame f, Canvas c, int x, int y, int w, int h, String label, boolean down, String sub) {
		c.fill(x, y, x + w, y + h, down ? f.accent : Colors.HUD_GLASS);
		c.outline(x, y, x + w, y + h, down ? Colors.withAlpha(0xFFFFFFFF, 0x40) : Colors.BORDER);
		int color = down ? Colors.onColor(f.accent) : Colors.TEXT;
		if (sub == null) {
			c.textCentered(label, x + w / 2, y + (h - c.fontHeight()) / 2 + 1, color, f.cfg.hudTextShadow);
		} else {
			c.pushScale(0.5f);
			c.textCentered(sub, (x + w / 2) * 2, (y + h - 7) * 2, color, false);
			c.popScale();
			c.textCentered(label, x + w / 2, y + 3, color, f.cfg.hudTextShadow);
		}
	}

	private static int[] armor(Frame f, Canvas c, int x, int y) {
		List<GameState.ArmorPiece> list = f.s.inWorld() ? f.s.armor() : new ArrayList<GameState.ArmorPiece>();
		if (list.isEmpty()) {
			if (!f.editing) return null;
			list = Arrays.asList(new GameState.ArmorPiece("Diamond Helmet", 40, 363), new GameState.ArmorPiece("Diamond Chestplate", 300, 528),
					new GameState.ArmorPiece("Diamond Leggings", 100, 495), new GameState.ArmorPiece("Diamond Boots", 380, 429));
		}
		boolean icons = false;
		for (GameState.ArmorPiece p : list) icons |= p.stack != null;
		int lh = icons ? 18 : c.fontHeight() + 2;
		int iconW = icons ? 18 : 0;
		int left = f.cfg.hudAccentBar ? PAD + 2 : PAD;
		int w = 0;
		for (GameState.ArmorPiece p : list) w = Math.max(w, iconW + c.textWidth(shortName(p.name)) + 6 + c.textWidth(durabilityText(p)));
		int bw = w + left + PAD, bh = list.size() * lh + PAD * 2 - 2;
		panel(f, c, x, y, bw, bh);
		int ty = y + PAD;
		for (GameState.ArmorPiece p : list) {
			int textY = icons ? ty + 4 : ty;
			if (p.stack != null) c.item(p.stack, x + left, ty);
			c.text(shortName(p.name), x + left + iconW, textY, Colors.TEXT, f.cfg.hudTextShadow);
			String d = durabilityText(p);
			int color = p.damageable() ? Colors.durability(p.remaining() / (float) p.maxDamage) : Colors.MUTED;
			c.text(d, x + bw - PAD - c.textWidth(d), textY, color, f.cfg.hudTextShadow);
			ty += lh;
		}
		return new int[] {bw, bh};
	}

	private static final int COMPASS_W = 180;

	/** A heading strip with cardinal directions and waypoint markers. */
	private static int[] compass(Frame f, Canvas c, int x, int y) {
		int w = COMPASS_W, h = 16;
		float yaw = f.s.inWorld() ? f.s.yaw() : 180;
		panel(f, c, x, y, w, h);
		int cx = x + w / 2;
		float pxPerDeg = w / 180f;
		String[] names = {"S", "SW", "W", "NW", "N", "NE", "E", "SE"};
		for (int i = 0; i < 8; i++) {
			float rel = Waypoints.wrap(i * 45f - yaw);
			if (Math.abs(rel) > 88) continue;
			int px = cx + Math.round(rel * pxPerDeg);
			boolean major = i % 2 == 0;
			c.textCentered(names[i], px, y + 4, major ? Colors.WHITE : Colors.MUTED, f.cfg.hudTextShadow);
		}
		// Waypoints: a colored tick, with the closest-to-center one labelled.
		AuroraConfig.Waypoint best = null;
		float bestRel = 999;
		List<AuroraConfig.Waypoint> wps = Waypoints.here(f.cfg, f.s);
		for (AuroraConfig.Waypoint wp : wps) {
			float rel = Waypoints.wrap(Waypoints.bearing(f.s, wp) - yaw);
			float clamped = Math.max(-88f, Math.min(88f, rel));
			int px = cx + Math.round(clamped * pxPerDeg);
			c.fill(px - 1, y + h - 4, px + 2, y + h, wp.color);
			if (Math.abs(rel) < Math.abs(bestRel)) {
				bestRel = rel;
				best = wp;
			}
		}
		c.fill(cx, y, cx + 1, y + 3, f.accent);
		if (best != null && Math.abs(bestRel) < 30) {
			String label = best.name + "  " + Math.round(Waypoints.distance(f.s, best)) + "m";
			int lw = c.textWidth(label) + 8;
			c.fill(cx - lw / 2, y + h + 2, cx + lw / 2, y + h + 4 + c.fontHeight(), Colors.HUD_GLASS);
			c.textCentered(label, cx, y + h + 3, best.color, f.cfg.hudTextShadow);
			return new int[] {w, h + 4 + c.fontHeight()};
		}
		return new int[] {w, h};
	}

	private static int[] minimap(Frame f, Canvas c, int x, int y) {
		if (!f.s.inWorld() && !f.editing) return null;
		AuroraCore core = AuroraCore.get();
		if (core == null) return null;
		if (c instanceof MeasureCanvas) {
			int size = Minimap.size(f.cfg);
			int lines = (f.cfg.map.showCoords ? 1 : 0) + (f.cfg.map.showBiome ? 1 : 0);
			return new int[] {size, size + lines * (c.fontHeight() + 1) + (lines > 0 ? 3 : 0)};
		}
		return core.minimap.draw(c, x, y, f.s, f.cfg, f.accent, core.currentLayer(), !f.s.inWorld());
	}

	private static String shortName(String name) {
		return name.length() > 22 ? name.substring(0, 20) + "..." : name;
	}

	private static String durabilityText(GameState.ArmorPiece p) {
		return p.damageable() ? p.remaining() + "/" + p.maxDamage : "";
	}

	private static int[] effects(Frame f, Canvas c, int x, int y) {
		List<GameState.Effect> list = f.s.inWorld() ? f.s.effects() : new ArrayList<GameState.Effect>();
		if (list.isEmpty()) {
			if (!f.editing) return null;
			list = Arrays.asList(new GameState.Effect("Speed", 1, 1840), new GameState.Effect("Fire Resistance", 0, 4300));
		}
		String[][] rows = new String[list.size()][];
		for (int i = 0; i < list.size(); i++) {
			GameState.Effect e = list.get(i);
			rows[i] = new String[] {e.name + (e.amplifier > 0 ? " " + roman(e.amplifier + 1) : "") + "  ", duration(e.durationTicks)};
		}
		return lines(f, c, x, y, rows);
	}

	public static String duration(int ticks) {
		if (ticks < 0) return "--:--";
		int s = ticks / 20;
		return String.format(Locale.ROOT, "%d:%02d", s / 60, s % 60);
	}

	static String roman(int n) {
		String[] r = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};
		return n >= 0 && n < r.length ? r[n] : String.valueOf(n);
	}

	/** Measures without drawing. */
	static final class MeasureCanvas implements Canvas {
		private final Canvas base;

		MeasureCanvas(Canvas base) {
			this.base = base;
		}

		public void fill(int x1, int y1, int x2, int y2, int argb) {
		}

		public void text(String text, int x, int y, int argb, boolean shadow) {
		}

		public int textWidth(String text) {
			return base.textWidth(text);
		}

		public int fontHeight() {
			return base.fontHeight();
		}

		public void sprite(String name, int x, int y, int width, int height) {
		}

		public void pushScale(float scale) {
		}

		public void popScale() {
		}
	}
}

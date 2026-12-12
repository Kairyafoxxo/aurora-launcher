package dev.aurora.client.common;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/** Draws the HUD widgets. Shared by every Minecraft version. */
public final class Hud {
	public static final List<String> ORDER = Arrays.asList("fps", "coords", "sprint", "cps", "keystrokes", "armor", "effects", "compass", "minimap");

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
		return null;
	}

	private static void panel(Frame f, Canvas c, int x, int y, int w, int h) {
		if (f.cfg.hudBackground) c.fill(x, y, x + w, y + h, 0xA011171C);
		if (f.cfg.hudAccentBar) c.fill(x, y, x + 2, y + h, f.accent);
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
		c.fill(x, y, x + w, y + h, down ? f.accent : 0xA011171C);
		int color = down ? Colors.WHITE : Colors.TEXT;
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
			c.fill(cx - lw / 2, y + h + 2, cx + lw / 2, y + h + 4 + c.fontHeight(), 0xA011171C);
			c.textCentered(label, cx, y + h + 3, best.color, f.cfg.hudTextShadow);
			return new int[] {w, h + 4 + c.fontHeight()};
		}
		return new int[] {w, h};
	}

	private static int[] minimap(Frame f, Canvas c, int x, int y) {
		if (!f.s.inWorld() && !f.editing) return null;
		int zoom = Math.max(1, Math.min(4, f.cfg.minimapZoom));
		if (!(c instanceof MeasureCanvas)) {
			AuroraCore core = AuroraCore.get();
			if (core != null) core.minimap.draw(c, x + 2, y + 2, f.s, f.cfg, f.accent, zoom);
		}
		return new int[] {Minimap.SIZE + 4, Minimap.SIZE + 4};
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

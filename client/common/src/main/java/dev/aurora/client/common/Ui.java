package dev.aurora.client.common;

import java.util.ArrayList;
import java.util.List;

/**
 * A tiny immediate-mode UI: draw controls each frame, and they remember where they are
 * so clicks can be routed back. Styled like Aurora Launcher (flat, dark, accent color).
 */
public final class Ui {
	private static final class Hit {
		final int x1, y1, x2, y2;
		final Runnable action;

		Hit(int x1, int y1, int x2, int y2, Runnable action) {
			this.x1 = x1;
			this.y1 = y1;
			this.x2 = x2;
			this.y2 = y2;
			this.action = action;
		}
	}

	private final List<Hit> hits = new ArrayList<Hit>();
	public Canvas c;
	public int mouseX, mouseY;
	public int accent = Colors.DEFAULT_ACCENT;
	/** Controls outside this vertical range can't be clicked (for scrolling areas). */
	public int clipTop = Integer.MIN_VALUE, clipBottom = Integer.MAX_VALUE;

	public void begin(Canvas c, int mouseX, int mouseY, int accent) {
		this.c = c;
		this.mouseX = mouseX;
		this.mouseY = mouseY;
		this.accent = accent;
		hits.clear();
		clipTop = Integer.MIN_VALUE;
		clipBottom = Integer.MAX_VALUE;
	}

	public boolean hovered(int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	/** Returns true if a control handled the click. */
	public boolean click(double mx, double my) {
		for (int i = hits.size() - 1; i >= 0; i--) {
			Hit h = hits.get(i);
			if (mx >= h.x1 && mx < h.x2 && my >= h.y1 && my < h.y2) {
				h.action.run();
				return true;
			}
		}
		return false;
	}

	public void region(int x, int y, int w, int h, Runnable action) {
		int y1 = Math.max(y, clipTop), y2 = Math.min(y + h, clipBottom);
		if (y2 > y1) hits.add(new Hit(x, y1, x + w, y2, action));
	}

	// ---------- controls ----------

	public static final int PRIMARY = 0, SECONDARY = 1, GHOST = 2, ON_ART = 3;

	public void button(String label, int x, int y, int w, int h, int style, Runnable action) {
		boolean hov = hovered(x, y, w, h);
		int bg, fg = Colors.WHITE, line;
		switch (style) {
			case PRIMARY:
				bg = hov ? Colors.mix(accent, 0xFFFFFFFF, 0.12f) : accent;
				fg = Colors.onColor(bg);
				line = 0;
				if (hov) glow(x, y, w, h, accent);
				break;
			case GHOST:
				bg = hov ? 0x14FFFFFF : 0x00000000;
				fg = hov ? Colors.WHITE : Colors.TEXT;
				line = 0;
				break;
			case ON_ART:
				bg = hov ? 0x8A070912 : 0x52070912;
				line = hov ? Colors.withAlpha(accent, 0xC0) : 0x33DCE4FF;
				break;
			default:
				bg = hov ? 0xCC141A2E : 0x990E1220;
				fg = Colors.TEXT;
				line = hov ? Colors.withAlpha(accent, 0xB0) : Colors.BORDER;
				break;
		}
		if ((style == ON_ART || style == SECONDARY) && hov) glow(x, y, w, h, accent);
		c.fill(x, y, x + w, y + h, bg);
		if (line != 0) c.outline(x, y, x + w, y + h, line);
		c.textCentered(label, x + w / 2, y + (h - c.fontHeight()) / 2 + 1, fg, false);
		region(x, y, w, h, action);
	}

	/** A soft light around a box: a few fading rings in the accent color. */
	public void glow(int x, int y, int w, int h, int color) {
		c.outline(x - 1, y - 1, x + w + 1, y + h + 1, Colors.withAlpha(color, 0x70));
		c.outline(x - 2, y - 2, x + w + 2, y + h + 2, Colors.withAlpha(color, 0x30));
		c.outline(x - 3, y - 3, x + w + 3, y + h + 3, Colors.withAlpha(color, 0x12));
	}

	/** A switch control; returns its width. */
	public int toggle(boolean on, int x, int y, Runnable action) {
		int w = 22, h = 12;
		c.fill(x, y, x + w, y + h, on ? accent : 0xFF1A2034);
		if (on) glow(x, y, w, h, accent);
		else c.outline(x, y, x + w, y + h, Colors.BORDER_HOVER);
		int kx = on ? x + w - 10 : x + 2;
		c.fill(kx, y + 2, kx + 8, y + h - 2, Colors.WHITE);
		region(x - 2, y - 2, w + 4, h + 4, action);
		return w;
	}

	/** A settings row: title (and optional hint) on the left, a switch on the right. */
	public int toggleRow(String title, String hint, boolean on, int x, int y, int w, Runnable action) {
		int rowH = hint == null ? 20 : 28;
		boolean hov = hovered(x, y, w, rowH);
		if (hov) c.fill(x - 4, y, x + w + 4, y + rowH, 0x10FFFFFF);
		c.text(title, x, y + 4, Colors.WHITE, false);
		if (hint != null) {
			c.pushScale(0.75f);
			c.text(hint, Math.round(x / 0.75f), Math.round((y + 15) / 0.75f), Colors.MUTED, false);
			c.popScale();
		}
		toggle(on, x + w - 22, y + 4, action);
		region(x, y, w - 26, rowH, action);
		return rowH;
	}

	public void panel(int x, int y, int w, int h) {
		c.fill(x, y, x + w, y + h, Colors.GLASS);
		c.outline(x, y, x + w, y + h, Colors.BORDER);
		c.fill(x + 1, y + 1, x + w - 1, y + 2, 0x0FFFFFFF); // faint top highlight, like glass
	}

	/** Pill tabs; returns nothing, calls onPick with the index clicked. */
	public void tabs(String[] labels, int selected, int x, int y, final IntAction onPick) {
		tabs(labels, selected, x, y, Integer.MAX_VALUE, onPick);
	}

	/** Pill tabs that tighten their padding to fit in maxWidth. */
	public void tabs(String[] labels, int selected, int x, int y, int maxWidth, final IntAction onPick) {
		int textTotal = 0;
		for (String l : labels) textTotal += c.textWidth(l);
		int gap = 4;
		int pad = 16;
		while (pad > 4 && textTotal + labels.length * pad + (labels.length - 1) * gap > maxWidth) pad -= 2;
		if (textTotal + labels.length * pad + (labels.length - 1) * gap > maxWidth) gap = 1;
		int tx = x;
		for (int i = 0; i < labels.length; i++) {
			int w = c.textWidth(labels[i]) + pad;
			boolean sel = i == selected;
			boolean hov = hovered(tx, y, w, 18);
			if (hov && !sel) c.fill(tx, y, tx + w, y + 18, 0x0FFFFFFF);
			if (sel) {
				// an underline that glows
				c.fill(tx + 3, y + 15, tx + w - 3, y + 16, Colors.withAlpha(accent, 0x40));
				c.fill(tx + 3, y + 16, tx + w - 3, y + 17, accent);
				c.fill(tx + 3, y + 17, tx + w - 3, y + 18, Colors.withAlpha(accent, 0x40));
			}
			c.text(labels[i], tx + pad / 2, y + 5, sel ? Colors.WHITE : Colors.MUTED, false);
			final int idx = i;
			region(tx, y, w, 18, new Runnable() {
				public void run() {
					onPick.run(idx);
				}
			});
			tx += w + gap;
		}
	}

	public interface IntAction {
		void run(int value);
	}
}

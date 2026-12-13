package dev.aurora.client.common;

import java.util.ArrayList;
import java.util.List;

/** Drag HUD widgets around; right-click shows or hides one. */
public final class HudEditorUi {
	private final Ui ui = new Ui();
	private List<Hud.Bounds> bounds = new ArrayList<Hud.Bounds>();
	private String dragging;
	private double offX, offY;
	private int sw = 1, sh = 1;

	public void render(Canvas c, GameState state, int sw, int sh, int mouseX, int mouseY) {
		final AuroraCore core = AuroraCore.get();
		this.sw = Math.max(1, sw);
		this.sh = Math.max(1, sh);
		ui.begin(c, mouseX, mouseY, core.accent());

		c.fill(0, 0, sw, sh, 0x40000000);
		c.fill(sw / 2, 0, sw / 2 + 1, sh, 0x18FFFFFF);
		c.fill(0, sh / 2, sw, sh / 2 + 1, 0x18FFFFFF);

		Hud.Frame f = new Hud.Frame();
		f.c = c;
		f.s = state;
		f.cfg = core.config;
		f.counters = core.counters;
		f.accent = core.accent();
		f.screenW = sw;
		f.screenH = sh;
		f.editing = true;
		bounds = Hud.render(f);

		for (Hud.Bounds b : bounds) {
			boolean hot = b.id.equals(dragging) || (dragging == null && b.contains(mouseX, mouseY));
			c.outline(b.x - 1, b.y - 1, b.x + b.w + 1, b.y + b.h + 1, hot ? core.accent() : 0x55FFFFFF);
			if (hot) {
				float sc = core.config.widget(b.id).scale;
				String label = Hud.title(b.id) + (Math.abs(sc - 1f) > 0.01f ? " " + Math.round(sc * 100) + "%" : "") + (b.enabled ? "" : " (hidden)");
				int ly = b.y > 12 ? b.y - 11 : b.y + b.h + 2;
				c.fill(b.x - 1, ly - 1, b.x + c.textWidth(label) + 5, ly + c.fontHeight() + 1, Colors.GLASS);
				c.text(label, b.x + 2, ly, Colors.WHITE, false);
			}
		}

		String help = "Drag to move. Scroll to resize. Right-click to show or hide.";
		int bw = c.textWidth(help) + 16 + 140;
		int bx = (sw - bw) / 2, by = sh - 34;
		ui.panel(bx, by, bw, 26);
		c.text(help, bx + 8, by + 9, Colors.TEXT, false);
		ui.button("Reset", bx + bw - 128, by + 4, 56, 18, Ui.SECONDARY, new Runnable() {
			public void run() {
				core.config.widgets.clear();
				core.config.ensureWidgets();
				core.save();
			}
		});
		ui.button("Done", bx + bw - 66, by + 4, 60, 18, Ui.PRIMARY, new Runnable() {
			public void run() {
				core.save();
				core.host.back();
			}
		});
	}

	/** button: 0 = left, 1 = right. */
	public boolean mouseDown(double mx, double my, int button) {
		if (ui.click(mx, my)) return true;
		for (int i = bounds.size() - 1; i >= 0; i--) {
			Hud.Bounds b = bounds.get(i);
			if (!b.contains(mx, my)) continue;
			AuroraConfig.Widget w = AuroraCore.get().config.widget(b.id);
			if (button == 1) {
				w.enabled = !w.enabled;
				AuroraCore.get().save();
			} else {
				dragging = b.id;
				offX = mx - b.x;
				offY = my - b.y;
			}
			return true;
		}
		return false;
	}

	public void mouseDrag(double mx, double my) {
		if (dragging == null) return;
		Hud.Bounds b = find(dragging);
		int w = b == null ? 0 : b.w, h = b == null ? 0 : b.h;
		int x = (int) Math.round(mx - offX), y = (int) Math.round(my - offY);
		// Snap to edges and centre lines.
		int snap = 5;
		if (Math.abs(x) < snap) x = 0;
		if (Math.abs(x + w - sw) < snap) x = sw - w;
		if (Math.abs(x + w / 2 - sw / 2) < snap) x = sw / 2 - w / 2;
		if (Math.abs(y) < snap) y = 0;
		if (Math.abs(y + h - sh) < snap) y = sh - h;
		if (Math.abs(y + h / 2 - sh / 2) < snap) y = sh / 2 - h / 2;
		x = Hud.clamp(x, 0, Math.max(0, sw - w));
		y = Hud.clamp(y, 0, Math.max(0, sh - h));
		AuroraConfig.Widget wdg = AuroraCore.get().config.widget(dragging);
		wdg.x = x / (float) sw;
		wdg.y = y / (float) sh;
	}

	/** Scrolling over a widget makes it bigger or smaller. */
	public void scroll(double mx, double my, double amount) {
		for (int i = bounds.size() - 1; i >= 0; i--) {
			Hud.Bounds b = bounds.get(i);
			if (!b.contains(mx, my)) continue;
			AuroraConfig.Widget w = AuroraCore.get().config.widget(b.id);
			float next = Math.round((w.scale + (amount > 0 ? 0.1f : -0.1f)) * 10f) / 10f;
			w.scale = Math.max(0.5f, Math.min(2f, next));
			AuroraCore.get().save();
			return;
		}
	}

	public void mouseUp() {
		if (dragging != null) {
			dragging = null;
			AuroraCore.get().save();
		}
	}

	private Hud.Bounds find(String id) {
		for (Hud.Bounds b : bounds) if (b.id.equals(id)) return b;
		return null;
	}
}

package dev.aurora.client.common;

/** Custom crosshair styles. */
public final class Crosshair {
	public static final String[] STYLES = {"cross", "dot", "cross_dot", "t", "square"};
	public static final String[] NAMES = {"Cross", "Dot", "Cross + dot", "T shape", "Square"};

	private Crosshair() {
	}

	public static int color(AuroraConfig.Crosshair cfg, int accent) {
		return "accent".equals(cfg.color) ? accent : Colors.parseHex(cfg.color, Colors.WHITE);
	}

	/** Draws the crosshair centred on (cx, cy). */
	public static void draw(Canvas c, AuroraConfig.Crosshair cfg, int cx, int cy, int accent) {
		int col = color(cfg, accent);
		int t = Math.max(1, cfg.thickness), s = Math.max(1, cfg.size), g = Math.max(0, cfg.gap);
		int lo = -(t / 2), hi = lo + t; // thickness span around the centre line
		boolean arms = !"dot".equals(cfg.style) && !"square".equals(cfg.style);
		boolean top = !"t".equals(cfg.style);
		if (arms) {
			rect(c, cfg, cx - g - s, cy + lo, cx - g, cy + hi, col); // left
			rect(c, cfg, cx + g + 1, cy + lo, cx + g + 1 + s, cy + hi, col); // right
			if (top) rect(c, cfg, cx + lo, cy - g - s, cx + hi, cy - g, col);
			rect(c, cfg, cx + lo, cy + g + 1, cx + hi, cy + g + 1 + s, col); // bottom
		}
		if ("dot".equals(cfg.style) || "cross_dot".equals(cfg.style)) {
			int d = Math.max(1, t);
			rect(c, cfg, cx + lo, cy + lo, cx + lo + d, cy + lo + d, col);
		}
		if ("square".equals(cfg.style)) {
			int r = g + s / 2 + 1;
			rect(c, cfg, cx - r, cy - r, cx + r + 1, cy - r + t, col);
			rect(c, cfg, cx - r, cy + r + 1 - t, cx + r + 1, cy + r + 1, col);
			rect(c, cfg, cx - r, cy - r + t, cx - r + t, cy + r + 1 - t, col);
			rect(c, cfg, cx + r + 1 - t, cy - r + t, cx + r + 1, cy + r + 1 - t, col);
		}
	}

	private static void rect(Canvas c, AuroraConfig.Crosshair cfg, int x1, int y1, int x2, int y2, int col) {
		if (cfg.outline) c.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, 0xC0000000);
		c.fill(x1, y1, x2, y2, col);
	}
}

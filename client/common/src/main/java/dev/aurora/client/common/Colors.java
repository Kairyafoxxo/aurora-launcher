package dev.aurora.client.common;

public final class Colors {
	public static final int WHITE = 0xFFFFFFFF;
	public static final int TEXT = 0xFFE7EAF6;
	public static final int MUTED = 0xFF7D84A3;
	/** Space palette: near-black void, glass panels, cool hairlines. */
	public static final int PAGE = 0xFF04050A;
	public static final int CARD = 0xFF0E1220;
	public static final int GLASS = 0xE6080A14;
	public static final int HUD_GLASS = 0xA6070912;
	public static final int BORDER = 0x1FAABAFF;
	public static final int BORDER_HOVER = 0x40AABAFF;
	public static final int DEFAULT_ACCENT = 0xFF7C8BFF;
	public static final int GOOD = 0xFF4ADE80;
	public static final int WARN = 0xFFF5C451;
	public static final int BAD = 0xFFFF6B6B;

	private Colors() {
	}

	public static int withAlpha(int argb, int alpha) {
		return (Math.max(0, Math.min(255, alpha)) << 24) | (argb & 0xFFFFFF);
	}

	public static int mix(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int aa = (a >>> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = (b >>> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
				| (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
	}

	/** Parses "#rrggbb" into an opaque ARGB int, or returns the fallback. */
	public static int parseHex(String hex, int fallback) {
		if (hex == null) return fallback;
		String h = hex.trim();
		if (h.startsWith("#")) h = h.substring(1);
		if (h.length() != 6) return fallback;
		try {
			return 0xFF000000 | Integer.parseInt(h, 16);
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	/** Text color that reads on top of a fill: near-black on light colors, white on dark. */
	public static int onColor(int argb) {
		double l = 0.2126 * lin((argb >> 16) & 255) + 0.7152 * lin((argb >> 8) & 255) + 0.0722 * lin(argb & 255);
		return l > 0.28 ? 0xFF0B0D16 : WHITE;
	}

	private static double lin(int c) {
		double v = c / 255.0;
		return v <= 0.03928 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
	}

	public static String toHex(int argb) {
		return String.format("#%06x", argb & 0xFFFFFF);
	}

	/** Durability color: green when healthy, through yellow, to red. */
	public static int durability(float fraction) {
		if (fraction > 0.5f) return mix(WARN, GOOD, (fraction - 0.5f) * 2f);
		return mix(BAD, WARN, fraction * 2f);
	}
}

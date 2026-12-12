package dev.aurora.client.common;

public final class Colors {
	public static final int WHITE = 0xFFFFFFFF;
	public static final int TEXT = 0xFFD5DBFF;
	public static final int MUTED = 0xFF8A8FA3;
	public static final int PAGE = 0xFF11171C;
	public static final int CARD = 0xFF1A2229;
	public static final int BORDER = 0x1AFFFFFF;
	public static final int DEFAULT_ACCENT = 0xFF3B5BFF;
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

	public static String toHex(int argb) {
		return String.format("#%06x", argb & 0xFFFFFF);
	}

	/** Durability color: green when healthy, through yellow, to red. */
	public static int durability(float fraction) {
		if (fraction > 0.5f) return mix(WARN, GOOD, (fraction - 0.5f) * 2f);
		return mix(BAD, WARN, fraction * 2f);
	}
}

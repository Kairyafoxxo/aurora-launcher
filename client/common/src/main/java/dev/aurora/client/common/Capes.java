package dev.aurora.client.common;

/** Aurora's capes. Only you see them (there's no cape server). */
public final class Capes {
	public static final String[] IDS = {"none", "aurora", "prism", "ember", "frost", "verdant", "custom"};
	public static final String[] NAMES = {"None", "Aurora", "Prism", "Ember", "Frost", "Verdant", "Your image"};
	/** Two preview colors per cape for the settings menu. */
	public static final int[][] PREVIEW = {
			{0xFF2A3340, 0xFF2A3340}, {0xFF46E6B0, 0xFF1D2B52}, {0xFF5B8CFF, 0xFFA97BFF},
			{0xFFFF9B3D, 0xFF4A1714}, {0xFF9FF4FF, 0xFF25496E}, {0xFF5CF2A0, 0xFF163A37}, {0xFFFFFFFF, 0xFF444444}};

	private Capes() {
	}

	/** The bundled texture name for a cape id, or null for none/custom. */
	public static String bundled(String id) {
		if (id == null || "none".equals(id) || "custom".equals(id)) return null;
		for (String s : IDS) if (s.equals(id)) return id;
		return null;
	}
}

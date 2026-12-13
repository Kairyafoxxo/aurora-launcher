package dev.aurora.client.common;

/**
 * The only drawing the shared UI needs. Each Minecraft version implements this
 * with its own rendering API, so all HUD and menu logic lives in plain Java.
 */
public interface Canvas {
	/** Fills the rectangle [x1, x2) x [y1, y2) with an ARGB color. */
	void fill(int x1, int y1, int x2, int y2, int argb);

	/** Draws text with its top-left corner at (x, y). */
	void text(String text, int x, int y, int argb, boolean shadow);

	int textWidth(String text);

	int fontHeight();

	/** Draws a bundled image (see {@link Sprites}) stretched to the rectangle. */
	void sprite(String name, int x, int y, int width, int height);

	/** Draws an item icon (16x16). {@code stack} is the version's own item stack object. */
	default void item(Object stack, int x, int y) {
	}

	/**
	 * Draws an ARGB image made in code (the minimap and world map) at (x, y), stretched to dw x dh.
	 * {@code key} names the texture to reuse; {@code changed} uploads new pixels.
	 */
	default void image(String key, int[] argb, int w, int h, boolean changed, int x, int y, int dw, int dh) {
	}

	/**
	 * Draws part of a game texture: {@code texture} is a path like "minecraft:textures/entity/pig.png"
	 * or the version's own texture id (player skins). (u, v, uw, vh) is the region in a tw x th texture.
	 */
	default void texture(Object texture, int x, int y, int w, int h, int u, int v, int uw, int vh, int tw, int th) {
	}

	/** Scales everything drawn until {@link #popScale()}, around (0, 0). */
	void pushScale(float scale);

	void popScale();

	default void textCentered(String text, int centerX, int y, int argb, boolean shadow) {
		text(text, centerX - textWidth(text) / 2, y, argb, shadow);
	}

	default void outline(int x1, int y1, int x2, int y2, int argb) {
		fill(x1, y1, x2, y1 + 1, argb);
		fill(x1, y2 - 1, x2, y2, argb);
		fill(x1, y1 + 1, x1 + 1, y2 - 1, argb);
		fill(x2 - 1, y1 + 1, x2, y2 - 1, argb);
	}

	/** Vertical gradient made of thin bands (works the same on every version). */
	default void gradientV(int x1, int y1, int x2, int y2, int top, int bottom) {
		int h = Math.max(1, y2 - y1);
		int bands = Math.min(h, 48);
		for (int i = 0; i < bands; i++) {
			int a = y1 + h * i / bands;
			int b = y1 + h * (i + 1) / bands;
			fill(x1, a, x2, b, Colors.mix(top, bottom, (i + 0.5f) / bands));
		}
	}

	/** Horizontal gradient made of thin bands. */
	default void gradientH(int x1, int y1, int x2, int y2, int left, int right) {
		int w = Math.max(1, x2 - x1);
		int bands = Math.min(w, 64);
		for (int i = 0; i < bands; i++) {
			int a = x1 + w * i / bands;
			int b = x1 + w * (i + 1) / bands;
			fill(a, y1, b, y2, Colors.mix(left, right, (i + 0.5f) / bands));
		}
	}
}

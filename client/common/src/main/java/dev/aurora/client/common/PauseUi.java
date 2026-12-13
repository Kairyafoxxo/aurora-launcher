package dev.aurora.client.common;

/** Extra drawing on top of the game's pause menu: Aurora branding and tinting. */
public final class PauseUi {
	private PauseUi() {
	}

	/** Full Aurora styling: accent tint plus branding. Draw behind the menu buttons. */
	public static void decorate(Canvas c, int sw, int sh) {
		AuroraCore core = AuroraCore.get();
		if (!core.config.customMenus) return;
		c.fill(0, 0, sw, sh, 0x7004050A);
		c.gradientV(0, sh / 2, sw, sh, 0x0004050A, 0x9004050A);
		c.fill(10, 30, sw - 10, 31, Colors.BORDER);
		branding(c, sw);
	}

	/** Just the logo and hint, for menus where only the foreground can be drawn. */
	public static void branding(Canvas c, int sw) {
		c.sprite(Sprites.LOGO, 10, 10, 14, 14);
		c.text("Aurora Client", 30, 13, Colors.WHITE, false);
		String hint = "Right Shift: Aurora settings";
		c.text(hint, sw - c.textWidth(hint) - 10, 13, Colors.MUTED, false);
	}
}

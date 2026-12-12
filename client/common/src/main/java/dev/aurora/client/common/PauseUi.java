package dev.aurora.client.common;

/** Extra drawing on top of the game's pause menu: Aurora branding and tinting. */
public final class PauseUi {
	private PauseUi() {
	}

	/** Full Aurora styling: accent tint plus branding. Draw behind the menu buttons. */
	public static void decorate(Canvas c, int sw, int sh) {
		AuroraCore core = AuroraCore.get();
		if (!core.config.customMenus) return;
		c.gradientV(0, 0, sw, sh, Colors.withAlpha(core.accent(), 40), 0x80000000);
		branding(c, sw);
	}

	/** Just the logo and hint, for menus where only the foreground can be drawn. */
	public static void branding(Canvas c, int sw) {
		c.sprite(Sprites.LOGO, 10, 10, 14, 14);
		c.text("Aurora Client", 30, 13, Colors.WHITE, true);
		String hint = "Right Shift: Aurora settings";
		c.text(hint, sw - c.textWidth(hint) - 10, 13, 0xA0FFFFFF, true);
	}
}

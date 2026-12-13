package dev.aurora.client.common;

/** Aurora's title screen, laid out like the launcher's Home page. */
public final class TitleUi {
	private final Ui ui = new Ui();

	public void render(Canvas c, int sw, int sh, int mouseX, int mouseY, String mcVersion) {
		final AuroraCore core = AuroraCore.get();
		final Host host = core.host;
		ui.begin(c, mouseX, mouseY, core.accent());

		paintSky(c, sw, sh, mouseX, mouseY, core.accent());

		// Top bar
		c.sprite(Sprites.LOGO, 14, 12, 16, 16);
		c.text("Aurora", 36, 16, Colors.WHITE, false);
		String right = "Minecraft " + mcVersion;
		c.text(right, sw - 14 - c.textWidth(right), 16, Colors.MUTED, false);
		c.fill(14, 38, sw - 14, 39, Colors.BORDER);

		// Hero
		int x = Math.max(24, sw / 16);
		int bw = 170, bh = 22, gap = 6;
		int buttons = 4 + (host.modsAction() != null ? 1 : 0);
		int blockH = 40 + 16 + buttons * (bh + gap) + 24;
		int y = Math.max(44, (sh - blockH) / 2 + 10);

		c.pushScale(3f);
		c.text("Aurora", Math.round(x / 3f), Math.round(y / 3f), Colors.WHITE, false);
		c.popScale();
		y += 30;
		// a thin line that glows in the accent color
		c.fill(x, y, x + 46, y + 1, core.accent());
		c.fill(x, y + 1, x + 46, y + 2, Colors.withAlpha(core.accent(), 0x40));
		y += 8;
		c.text("Minecraft " + mcVersion + " with Aurora Client", x, y, Colors.MUTED, false);
		y += 20;

		ui.button("Singleplayer", x, y, bw, bh, Ui.PRIMARY, new Runnable() {
			public void run() {
				host.openSingleplayer();
			}
		});
		y += bh + gap;
		ui.button("Multiplayer", x, y, bw, bh, Ui.ON_ART, new Runnable() {
			public void run() {
				host.openMultiplayer();
			}
		});
		y += bh + gap;
		if (host.modsAction() != null) {
			ui.button("Mods", x, y, bw, bh, Ui.ON_ART, host.modsAction());
			y += bh + gap;
		}
		int half = (bw - gap) / 2;
		ui.button("Options", x, y, half, bh, Ui.ON_ART, new Runnable() {
			public void run() {
				host.openOptions();
			}
		});
		ui.button("Aurora", x + half + gap, y, bw - half - gap, bh, Ui.ON_ART, new Runnable() {
			public void run() {
				host.openSettings();
			}
		});
		y += bh + gap;
		ui.button("Quit game", x, y, half, bh, Ui.GHOST, new Runnable() {
			public void run() {
				host.quit();
			}
		});
		ui.button("Classic menu", x + half + gap, y, bw - half - gap, bh, Ui.GHOST, new Runnable() {
			public void run() {
				host.openVanillaTitle();
			}
		});

		String legal = "Copyright Mojang AB. Do not distribute!";
		c.text(legal, sw - c.textWidth(legal) - 4, sh - c.fontHeight() - 3, 0x80FFFFFF, false);
		c.text("Aurora Client", 4, sh - c.fontHeight() - 3, 0x80FFFFFF, false);
	}

	/**
	 * Deep space: the void, the moving starfield, then the planet rising in the
	 * bottom-right (kept at its own proportions), and shade on the left for the text.
	 */
	public static void paintSky(Canvas c, int sw, int sh, int mouseX, int mouseY, int accent) {
		paintScene(c, sw, sh, mouseX, mouseY, accent, Sprites.TITLE_BACKGROUND);
		c.gradientH(0, 0, Math.max(1, sw / 2), sh, 0x9904050A, 0x0004050A);
		c.gradientV(0, sh * 3 / 4, sw, sh, 0x0004050A, 0x8004050A);
	}

	/**
	 * The void, the moving starfield, then a 16:9 scene image (transparent sky) covering the
	 * screen without stretching, anchored bottom-right.
	 */
	public static void paintScene(Canvas c, int sw, int sh, int mouseX, int mouseY, int accent, String scene) {
		c.fill(0, 0, sw, sh, Colors.PAGE);
		AuroraCore core = AuroraCore.get();
		if (core != null) core.stars.draw(c, sw, sh, mouseX, mouseY, accent);
		int pw = sw, ph = sw * 9 / 16;
		if (ph < sh) {
			ph = sh;
			pw = sh * 16 / 9;
		}
		c.sprite(scene, sw - pw, sh - ph, pw, ph);
	}

	/** Which scene a vanilla or modded menu gets, by its class name. */
	public static String sceneFor(String screenClass) {
		if (screenClass.startsWith("net.minecraft.client.gui.screens.options.")) return Sprites.SCENE_OPTIONS;
		if (screenClass.startsWith("net.minecraft.client.gui.screens.multiplayer.")
				|| screenClass.startsWith("net.minecraft.client.gui.screens.ConnectScreen")) return Sprites.SCENE_MULTIPLAYER;
		if (screenClass.startsWith("net.minecraft.client.gui.screens.worldselection.")) return Sprites.SCENE_WORLDS;
		if (screenClass.startsWith("com.terraformersmc.modmenu.")) return Sprites.SCENE_MODS;
		return Sprites.TITLE_BACKGROUND;
	}

	public boolean click(double mx, double my) {
		return ui.click(mx, my);
	}
}

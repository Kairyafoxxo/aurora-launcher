package dev.aurora.client.common;

/** Aurora's title screen, laid out like the launcher's Home page. */
public final class TitleUi {
	private final Ui ui = new Ui();

	public void render(Canvas c, int sw, int sh, int mouseX, int mouseY, String mcVersion) {
		final AuroraCore core = AuroraCore.get();
		final Host host = core.host;
		ui.begin(c, mouseX, mouseY, core.accent());

		c.sprite(Sprites.TITLE_BACKGROUND, 0, 0, sw, sh);
		// Darken the left and bottom so text stays readable, like the launcher's Home.
		c.gradientH(0, 0, Math.max(1, sw * 3 / 5), sh, 0xB3000000, 0x00000000);
		c.gradientV(0, sh * 3 / 5, sw, sh, 0x00000000, 0x99000000);
		c.gradientV(0, 0, sw, 40, 0x66000000, 0x00000000);

		// Top bar
		c.sprite(Sprites.LOGO, 14, 12, 16, 16);
		c.text("Aurora", 36, 16, Colors.WHITE, true);
		String right = "Minecraft " + mcVersion;
		c.text(right, sw - 14 - c.textWidth(right), 16, 0xBFFFFFFF, true);

		// Hero
		int x = Math.max(24, sw / 16);
		int bw = 170, bh = 22, gap = 6;
		int buttons = 4 + (host.modsAction() != null ? 1 : 0);
		int blockH = 40 + 16 + buttons * (bh + gap) + 24;
		int y = Math.max(44, (sh - blockH) / 2 + 10);

		c.pushScale(3f);
		c.text("Aurora", Math.round(x / 3f), Math.round(y / 3f), Colors.WHITE, true);
		c.popScale();
		y += 32;
		c.text("Minecraft " + mcVersion + " with Aurora Client", x, y, 0xC0FFFFFF, true);
		y += 18;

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
		c.text(legal, sw - c.textWidth(legal) - 4, sh - c.fontHeight() - 3, 0x99FFFFFF, false);
		c.text("Aurora Client", 4, sh - c.fontHeight() - 3, 0x99FFFFFF, false);
	}

	public boolean click(double mx, double my) {
		return ui.click(mx, my);
	}
}

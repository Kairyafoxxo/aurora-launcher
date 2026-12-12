package dev.aurora.client.common;

/** The Right Shift menu: HUD, features and theme settings. */
public final class SettingsUi {
	private static final String[] TABS = {"HUD", "Features", "Theme"};
	private static int tab;
	private final Ui ui = new Ui();
	private int scroll;

	public void render(Canvas c, int sw, int sh, int mouseX, int mouseY) {
		final AuroraCore core = AuroraCore.get();
		final AuroraConfig cfg = core.config;
		ui.begin(c, mouseX, mouseY, core.accent());

		c.fill(0, 0, sw, sh, 0x8C05080C);
		int w = Math.min(380, sw - 24), h = Math.min(290, sh - 24);
		int x = (sw - w) / 2, y = (sh - h) / 2;
		ui.panel(x, y, w, h);

		// Header
		c.fill(x + 12, y + 14, x + 16, y + 22, core.accent());
		c.text(AuroraCore.NAME, x + 22, y + 14, Colors.WHITE, false);
		ui.tabs(TABS, tab, x + w - 12 - tabsWidth(c), y + 9, new Ui.IntAction() {
			public void run(int v) {
				tab = v;
				scroll = 0;
			}
		});
		c.fill(x, y + 32, x + w, y + 33, 0x1AFFFFFF);

		int cx = x + 16, cw = w - 32, cy = y + 42 - scroll;
		int bodyTop = y + 34, bodyBottom = y + h - 38;
		Canvas body = new ClipCanvas(c, bodyTop, bodyBottom);
		ui.c = body;
		ui.clipTop = bodyTop;
		ui.clipBottom = bodyBottom;

		if (tab == 0) {
			for (final String id : Hud.ORDER) {
				final AuroraConfig.Widget wdg = cfg.widget(id);
				cy += ui.toggleRow(Hud.title(id), null, wdg.enabled, cx, cy, cw, save(new Runnable() {
					public void run() {
						wdg.enabled = !wdg.enabled;
					}
				})) + 2;
			}
			cy += 6;
			cy += ui.toggleRow("Background behind widgets", null, cfg.hudBackground, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.hudBackground = !cfg.hudBackground;
				}
			})) + 2;
			cy += ui.toggleRow("Accent bar", null, cfg.hudAccentBar, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.hudAccentBar = !cfg.hudAccentBar;
				}
			})) + 2;
			cy += ui.toggleRow("Text shadow", null, cfg.hudTextShadow, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.hudTextShadow = !cfg.hudTextShadow;
				}
			})) + 2;
		} else if (tab == 1) {
			cy += ui.toggleRow("Fullbright", "See clearly in the dark.", cfg.fullbright, cx, cy, cw, new Runnable() {
				public void run() {
					core.features.setFullbright(!cfg.fullbright);
				}
			}) + 2;
			cy += ui.toggleRow("Toggle sprint", "Press the Toggle sprint key (V) to keep sprinting.", cfg.toggleSprint, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.toggleSprint = !cfg.toggleSprint;
				}
			})) + 2;
			cy += ui.toggleRow("Smooth zoom", "Hold the Zoom key (C) to zoom in.", cfg.smoothZoom, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.smoothZoom = !cfg.smoothZoom;
				}
			})) + 2;
			// Zoom level stepper
			body.text("Zoom level", cx, cy + 6, Colors.WHITE, false);
			String level = String.format(java.util.Locale.ROOT, "%.1fx", cfg.zoomFactor);
			int sx = cx + cw - 70;
			ui.button("-", sx, cy + 2, 18, 16, Ui.SECONDARY, save(new Runnable() {
				public void run() {
					cfg.zoomFactor = Math.max(1.5f, cfg.zoomFactor - 0.5f);
				}
			}));
			body.textCentered(level, sx + 35, cy + 6, Colors.TEXT, false);
			ui.button("+", sx + 52, cy + 2, 18, 16, Ui.SECONDARY, save(new Runnable() {
				public void run() {
					cfg.zoomFactor = Math.min(10f, cfg.zoomFactor + 0.5f);
				}
			}));
			cy += 24;
			cy += ui.toggleRow("Copy screenshots", ScreenshotCopier.supported() ? "New screenshots go to your clipboard." : "Not available on macOS.", cfg.screenshotCopy, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.screenshotCopy = !cfg.screenshotCopy;
				}
			})) + 2;
			cy += ui.toggleRow("Aurora menus", "Aurora's title screen and pause menu styling.", cfg.customMenus, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.customMenus = !cfg.customMenus;
				}
			})) + 2;
		} else {
			cy += ui.toggleRow("Match the launcher's accent", core.launcherAccent == null ? "Start the game from Aurora Launcher to use this." : "Uses " + Colors.toHex(core.launcherAccent) + " from Aurora Launcher.", cfg.useLauncherAccent, cx, cy, cw, save(new Runnable() {
				public void run() {
					cfg.useLauncherAccent = !cfg.useLauncherAccent;
				}
			})) + 8;
			body.text("Accent color", cx, cy, cfg.useLauncherAccent && core.launcherAccent != null ? Colors.MUTED : Colors.WHITE, false);
			cy += 14;
			String[] swatches = {"#3b5bff", "#2fd39a", "#8b5cf6", "#ec4899", "#ef4444", "#f97316", "#eab308", "#14b8a6"};
			int sx = cx;
			for (final String hex : swatches) {
				int col = Colors.parseHex(hex, 0);
				body.fill(sx, cy, sx + 20, cy + 20, col);
				if (hex.equalsIgnoreCase(cfg.accent)) body.outline(sx - 2, cy - 2, sx + 22, cy + 22, Colors.WHITE);
				ui.region(sx, cy, 20, 20, save(new Runnable() {
					public void run() {
						cfg.accent = hex;
						cfg.useLauncherAccent = false;
					}
				}));
				sx += 26;
			}
			cy += 30;
		}
		int contentH = cy + scroll - (y + 42);
		maxScroll = Math.max(0, contentH - (bodyBottom - bodyTop - 12));
		ui.c = c;
		ui.clipTop = Integer.MIN_VALUE;
		ui.clipBottom = Integer.MAX_VALUE;

		// Footer
		c.fill(x, y + h - 37, x + w, y + h - 36, 0x1AFFFFFF);
		ui.button("Edit HUD layout", x + 12, y + h - 28, 110, 20, Ui.SECONDARY, new Runnable() {
			public void run() {
				core.host.openHudEditor();
			}
		});
		ui.button("Done", x + w - 12 - 70, y + h - 28, 70, 20, Ui.PRIMARY, new Runnable() {
			public void run() {
				core.host.back();
			}
		});
	}

	private int maxScroll;

	public void scroll(double amount) {
		scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(amount * 16)));
	}

	private static int tabsWidth(Canvas c) {
		int w = 0;
		for (String t : TABS) w += c.textWidth(t) + 16 + 4;
		return w - 4;
	}

	private static Runnable save(final Runnable r) {
		return new Runnable() {
			public void run() {
				r.run();
				AuroraCore.get().save();
			}
		};
	}

	public boolean click(double mx, double my) {
		return ui.click(mx, my);
	}

	/** Hides drawing outside the scrolling body (simple vertical clip by row). */
	static final class ClipCanvas implements Canvas {
		private final Canvas base;
		private final int top, bottom;
		private final java.util.ArrayDeque<Float> scales = new java.util.ArrayDeque<Float>();
		private float scale = 1f;

		ClipCanvas(Canvas base, int top, int bottom) {
			this.base = base;
			this.top = top;
			this.bottom = bottom;
		}

		public void fill(int x1, int y1, int x2, int y2, int argb) {
			int a = Math.max(y1, Math.round(top / scale)), b = Math.min(y2, Math.round(bottom / scale));
			if (b > a) base.fill(x1, a, x2, b, argb);
		}

		public void text(String t, int x, int y, int argb, boolean shadow) {
			float sy = y * scale;
			if (sy >= top && sy + base.fontHeight() * scale <= bottom) base.text(t, x, y, argb, shadow);
		}

		public int textWidth(String t) {
			return base.textWidth(t);
		}

		public int fontHeight() {
			return base.fontHeight();
		}

		public void sprite(String n, int x, int y, int w, int h) {
			base.sprite(n, x, y, w, h);
		}

		public void pushScale(float s) {
			scales.push(scale);
			scale *= s;
			base.pushScale(s);
		}

		public void popScale() {
			if (!scales.isEmpty()) scale = scales.pop();
			base.popScale();
		}
	}
}

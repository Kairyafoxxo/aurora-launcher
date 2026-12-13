package dev.aurora.client.common;

/** The Right Shift menu. */
public final class SettingsUi {
	private static final String[] TABS = {"HUD", "Features", "PvP", "Visuals", "Chat", "Crosshair", "Map", "Waypoints", "Cape", "Theme"};
	private static int tab;
	private final Ui ui = new Ui();
	private int scroll;
	private int maxScroll;

	// Waypoint renaming
	private AuroraConfig.Waypoint editing;
	private final StringBuilder buffer = new StringBuilder();

	public void render(Canvas c, int sw, int sh, int mouseX, int mouseY) {
		final AuroraCore core = AuroraCore.get();
		final AuroraConfig cfg = core.config;
		ui.begin(c, mouseX, mouseY, core.accent());

		// Over the title screen: deep space behind the panel. In a world: dim the game.
		if (core.state == null || !core.state.inWorld()) TitleUi.paintSky(c, sw, sh, mouseX, mouseY, core.accent());
		else c.fill(0, 0, sw, sh, 0xA604050A);
		int w = Math.min(480, sw - 24), h = Math.min(310, sh - 24);
		int x = (sw - w) / 2, y = (sh - h) / 2;
		ui.panel(x, y, w, h);

		// Header and tabs
		c.sprite(Sprites.LOGO, x + 12, y + 10, 12, 12);
		c.text(AuroraCore.NAME, x + 30, y + 12, Colors.WHITE, false);
		String keys = "C zoom   V sprint   G sneak   B waypoint   M map   Alt freelook";
		c.pushScale(0.75f);
		c.text(keys, Math.round((x + w - 12) / 0.75f) - c.textWidth(keys), Math.round((y + 13) / 0.75f), Colors.MUTED, false);
		c.popScale();
		ui.tabs(TABS, tab, x + 10, y + 28, w - 20, new Ui.IntAction() {
			public void run(int v) {
				tab = v;
				scroll = 0;
				stopEditing(false);
			}
		});
		c.fill(x, y + 48, x + w, y + 49, 0x1AFFFFFF);

		int cx = x + 16, cw = w - 32, cy = y + 56 - scroll;
		int bodyTop = y + 50, bodyBottom = y + h - 38;
		Canvas body = new ClipCanvas(c, bodyTop, bodyBottom);
		ui.c = body;
		ui.clipTop = bodyTop;
		ui.clipBottom = bodyBottom;

		switch (tab) {
			case 0: cy = hudTab(body, cfg, cx, cy, cw); break;
			case 1: cy = featuresTab(body, core, cfg, cx, cy, cw); break;
			case 2: cy = pvpTab(body, core, cfg, cx, cy, cw); break;
			case 3: cy = visualsTab(body, core, cfg, cx, cy, cw); break;
			case 4: cy = chatTab(cfg, cx, cy, cw); break;
			case 5: cy = crosshairTab(body, core, cfg, cx, cy, cw); break;
			case 6: cy = mapTab(body, core, cfg, cx, cy, cw); break;
			case 7: cy = waypointsTab(body, core, cfg, cx, cy, cw); break;
			case 8: cy = capeTab(body, core, cfg, cx, cy, cw); break;
			default: cy = themeTab(body, core, cfg, cx, cy, cw); break;
		}
		int contentH = cy + scroll - (y + 56);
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
				stopEditing(true);
				core.host.back();
			}
		});
	}

	// ---------- tabs ----------

	private int hudTab(Canvas body, final AuroraConfig cfg, int cx, int cy, int cw) {
		cy = section(body, "General", cx, cy);
		cy = widgetGrid(cfg, Hud.GENERAL, cx, cy, cw);
		cy = section(body, "PvP", cx, cy + 4);
		cy = widgetGrid(cfg, Hud.PVP, cx, cy, cw);
		cy += 6;
		cy += ui.toggleRow("24-hour clock", null, cfg.clock24h, cx, cy, cw, save(new Runnable() {
			public void run() {
				cfg.clock24h = !cfg.clock24h;
			}
		})) + 2;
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
		cy += ui.toggleRow("Text shadow", "Widget sizes: open Edit HUD layout and scroll over a widget.", cfg.hudTextShadow, cx, cy, cw, save(new Runnable() {
			public void run() {
				cfg.hudTextShadow = !cfg.hudTextShadow;
			}
		})) + 2;
		return cy;
	}

	private int featuresTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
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
		cy = stepper(body, "Zoom level", String.format(java.util.Locale.ROOT, "%.1fx", cfg.zoomFactor), cx, cy, cw, new Runnable() {
			public void run() {
				cfg.zoomFactor = Math.max(1.5f, cfg.zoomFactor - 0.5f);
			}
		}, new Runnable() {
			public void run() {
				cfg.zoomFactor = Math.min(10f, cfg.zoomFactor + 0.5f);
			}
		});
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
		return cy;
	}

	private int section(Canvas body, String title, int cx, int cy) {
		body.text(title, cx, cy + 2, Colors.MUTED, false);
		return cy + 14;
	}

	/** Widgets as switches in two columns. */
	private int widgetGrid(AuroraConfig cfg, java.util.List<String> ids, int cx, int cy, int cw) {
		int colW = (cw - 12) / 2;
		for (int i = 0; i < ids.size(); i++) {
			final AuroraConfig.Widget wdg = cfg.widget(ids.get(i));
			int col = i % 2;
			int rowY = cy + (i / 2) * 20;
			ui.toggleRow(Hud.title(ids.get(i)), null, wdg.enabled, cx + col * (colW + 12), rowY, colW, save(new Runnable() {
				public void run() {
					wdg.enabled = !wdg.enabled;
				}
			}));
		}
		return cy + ((ids.size() + 1) / 2) * 20 + 2;
	}

	private int pvpTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
		final AuroraConfig.Pvp p = cfg.pvp;
		cy += ui.toggleRow("Toggle sneak", "Press the Toggle sneak key (G) to keep sneaking.", p.toggleSneak, cx, cy, cw, save(new Runnable() {
			public void run() {
				p.toggleSneak = !p.toggleSneak;
			}
		})) + 2;
		boolean blocked = core.state != null && core.state.inWorld() && !ServerRules.freelookAllowed(core.state.serverAddress());
		cy += ui.toggleRow("Freelook", blocked ? "This server doesn't allow freelook, so it's off here."
				: "Hold Left Alt to look around without turning. Off on servers that ban it, like Hypixel.", p.freelook, cx, cy, cw, save(new Runnable() {
			public void run() {
				p.freelook = !p.freelook;
			}
		})) + 2;
		cy += ui.toggleRow("Hit particles", "Always show critical-hit particles when you hit something.", p.hitParticles, cx, cy, cw, save(new Runnable() {
			public void run() {
				p.hitParticles = !p.hitParticles;
			}
		})) + 2;
		cy += ui.toggleRow("AutoGG", "Says \"" + p.autoGGMessage + "\" in chat when a minigame ends (Hypixel-style servers).", p.autoGG, cx, cy, cw, save(new Runnable() {
			public void run() {
				p.autoGG = !p.autoGG;
			}
		})) + 2;
		final String[] msgs = {"gg", "GG", "Good game", "gg wp"};
		body.text("AutoGG message", cx, cy + 6, Colors.WHITE, false);
		int bx = cx + cw;
		for (int i = msgs.length - 1; i >= 0; i--) {
			final String m = msgs[i];
			int bw = body.textWidth(m) + 12;
			bx -= bw;
			ui.button(m, bx, cy + 1, bw, 16, m.equals(p.autoGGMessage) ? Ui.PRIMARY : Ui.SECONDARY, save(new Runnable() {
				public void run() {
					p.autoGGMessage = m;
				}
			}));
			bx -= 4;
		}
		cy += 24;
		body.text("Combo, reach, target and item counters are on the HUD tab.", cx, cy + 2, Colors.MUTED, false);
		return cy + 16;
	}

	private int visualsTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
		final AuroraConfig.Visuals v = cfg.visuals;
		boolean legacy = core.state != null && "1.8.9".equals(core.state.minecraftVersion());
		cy += ui.toggleRow("Hide pumpkin overlay", "See normally while wearing a carved pumpkin.", v.hidePumpkin, cx, cy, cw, save(new Runnable() {
			public void run() {
				v.hidePumpkin = !v.hidePumpkin;
			}
		})) + 2;
		cy += ui.toggleRow("Hide vignette", "Removes the dark edges around the screen.", v.hideVignette, cx, cy, cw, save(new Runnable() {
			public void run() {
				v.hideVignette = !v.hideVignette;
			}
		})) + 2;
		if (!legacy) {
			cy += ui.toggleRow("Hide portal overlay", "No purple swirl while standing in a nether portal.", v.hidePortal, cx, cy, cw, save(new Runnable() {
				public void run() {
					v.hidePortal = !v.hidePortal;
				}
			})) + 2;
		}
		cy += ui.toggleRow("No hurt camera", "The view doesn't shake when you take damage.", v.noHurtCam, cx, cy, cw, save(new Runnable() {
			public void run() {
				v.noHurtCam = !v.noHurtCam;
			}
		})) + 2;
		cy += ui.toggleRow("Low fire", "Fire covers less of the screen while you're burning.", v.lowFire, cx, cy, cw, save(new Runnable() {
			public void run() {
				v.lowFire = !v.lowFire;
			}
		})) + 2;
		cy += ui.toggleRow("Hide boss bar", null, v.hideBossBar, cx, cy, cw, save(new Runnable() {
			public void run() {
				v.hideBossBar = !v.hideBossBar;
			}
		})) + 2;
		cy += ui.toggleRow("Hide scoreboard", "The sidebar on the right of the screen.", v.hideScoreboard, cx, cy, cw, save(new Runnable() {
			public void run() {
				v.hideScoreboard = !v.hideScoreboard;
			}
		})) + 2;
		if (!legacy) {
			cy += ui.toggleRow("Hide titles", "Big text in the middle of the screen.", v.hideTitles, cx, cy, cw, save(new Runnable() {
				public void run() {
					v.hideTitles = !v.hideTitles;
				}
			})) + 2;
		}
		return cy;
	}

	private int chatTab(final AuroraConfig cfg, int cx, int cy, int cw) {
		cy += ui.toggleRow("Timestamps", "Show the time before each chat message.", cfg.chat.timestamps, cx, cy, cw, save(new Runnable() {
			public void run() {
				cfg.chat.timestamps = !cfg.chat.timestamps;
			}
		})) + 2;
		cy += ui.toggleRow("24-hour time", cfg.chat.twentyFourHour ? "Like 14:05." : "Like 2:05 PM.", cfg.chat.twentyFourHour, cx, cy, cw, save(new Runnable() {
			public void run() {
				cfg.chat.twentyFourHour = !cfg.chat.twentyFourHour;
			}
		})) + 2;
		String hint = AuroraCore.get().state != null && "1.8.9".equals(AuroraCore.get().state.minecraftVersion())
				? "Repeated messages collapse into one line with a count."
				: "Repeats of the last message within a minute are hidden.";
		cy += ui.toggleRow("Stack repeated messages", hint, cfg.chat.stackRepeats, cx, cy, cw, save(new Runnable() {
			public void run() {
				cfg.chat.stackRepeats = !cfg.chat.stackRepeats;
			}
		})) + 2;
		return cy;
	}

	private int crosshairTab(Canvas body, AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
		final AuroraConfig.Crosshair ch = cfg.crosshair;
		cy += ui.toggleRow("Custom crosshair", "Replaces the vanilla crosshair.", ch.enabled, cx, cy, cw, save(new Runnable() {
			public void run() {
				ch.enabled = !ch.enabled;
			}
		})) + 6;
		// Preview
		int pw = 64, px = cx + cw - pw;
		body.fill(px, cy, px + pw, cy + 64, 0xFF5A7FB0);
		body.fill(px, cy + 40, px + pw, cy + 64, 0xFF4E7A35);
		if (cy >= ui.clipTop && cy + 64 <= ui.clipBottom) Crosshair.draw(body, ch, px + pw / 2, cy + 32, core.accent());
		body.text("Style", cx, cy, Colors.MUTED, false);
		int bx = cx, by = cy + 12;
		for (int i = 0; i < Crosshair.STYLES.length; i++) {
			final String st = Crosshair.STYLES[i];
			int bw = body.textWidth(Crosshair.NAMES[i]) + 12;
			if (bx + bw > px - 8) {
				bx = cx;
				by += 20;
			}
			ui.button(Crosshair.NAMES[i], bx, by, bw, 16, st.equals(ch.style) ? Ui.PRIMARY : Ui.SECONDARY, save(new Runnable() {
				public void run() {
					ch.style = st;
				}
			}));
			bx += bw + 4;
		}
		cy = Math.max(by + 22, cy + 70);
		cy = stepper(body, "Size", String.valueOf(ch.size), cx, cy, cw, new Runnable() {
			public void run() {
				ch.size = Math.max(1, ch.size - 1);
			}
		}, new Runnable() {
			public void run() {
				ch.size = Math.min(15, ch.size + 1);
			}
		});
		cy = stepper(body, "Gap", String.valueOf(ch.gap), cx, cy, cw, new Runnable() {
			public void run() {
				ch.gap = Math.max(0, ch.gap - 1);
			}
		}, new Runnable() {
			public void run() {
				ch.gap = Math.min(10, ch.gap + 1);
			}
		});
		cy = stepper(body, "Thickness", String.valueOf(ch.thickness), cx, cy, cw, new Runnable() {
			public void run() {
				ch.thickness = Math.max(1, ch.thickness - 1);
			}
		}, new Runnable() {
			public void run() {
				ch.thickness = Math.min(4, ch.thickness + 1);
			}
		});
		cy += ui.toggleRow("Dark outline", null, ch.outline, cx, cy, cw, save(new Runnable() {
			public void run() {
				ch.outline = !ch.outline;
			}
		})) + 4;
		body.text("Color", cx, cy, Colors.MUTED, false);
		cy += 12;
		String[] colors = {"accent", "#ffffff", "#ff4b4b", "#3cff7a", "#4bd6ff", "#ffe14b", "#ff6bd5", "#000000"};
		int sx = cx;
		for (final String col : colors) {
			int fill = "accent".equals(col) ? core.accent() : Colors.parseHex(col, 0xFFFFFFFF);
			body.fill(sx, cy, sx + 18, cy + 18, fill);
			if ("accent".equals(col)) body.textCentered("A", sx + 9, cy + 5, Colors.WHITE, true);
			if (col.equalsIgnoreCase(ch.color)) body.outline(sx - 2, cy - 2, sx + 20, cy + 20, Colors.WHITE);
			ui.region(sx, cy, 18, 18, save(new Runnable() {
				public void run() {
					ch.color = col;
				}
			}));
			sx += 24;
		}
		return cy + 26;
	}

	private int waypointsTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
		final GameState st = core.state;
		if (st == null || !st.inWorld()) {
			body.text("Join a world to see and add its waypoints.", cx, cy + 4, Colors.MUTED, false);
			return cy + 20;
		}
		ui.button("Add waypoint here", cx, cy, 120, 18, Ui.PRIMARY, new Runnable() {
			public void run() {
				core.addWaypointHere();
			}
		});
		body.text("or press B in game", cx + 128, cy + 5, Colors.MUTED, false);
		cy += 24;
		cy += ui.toggleRow("Death waypoints", "Marks where you last died in each dimension.", cfg.deathWaypoints, cx, cy, cw, save(new Runnable() {
			public void run() {
				cfg.deathWaypoints = !cfg.deathWaypoints;
			}
		})) + 6;
		final java.util.List<AuroraConfig.Waypoint> list = Waypoints.all();
		if (list.isEmpty()) {
			body.text("No waypoints in this world yet.", cx, cy + 2, Colors.MUTED, false);
			return cy + 16;
		}
		for (int i = 0; i < list.size(); i++) {
			final AuroraConfig.Waypoint wp = list.get(i);
			int rowH = 22;
			boolean here = st.dimension().equals(wp.dimension);
			// color chip: click to change
			body.fill(cx, cy + 4, cx + 12, cy + 16, wp.color);
			ui.region(cx, cy + 4, 12, 12, save(new Runnable() {
				public void run() {
					wp.color = Waypoints.nextColor(wp.color);
				}
			}));
			int nx = cx + 18;
			if (wp == editing) {
				body.fill(nx - 2, cy + 2, nx + 150, cy + 18, 0xFF0B0F14);
				body.outline(nx - 2, cy + 2, nx + 150, cy + 18, ui.accent);
				boolean caret = (System.currentTimeMillis() / 500) % 2 == 0;
				body.text(buffer + (caret ? "_" : ""), nx + 2, cy + 6, Colors.WHITE, false);
			} else {
				body.text(wp.name, nx, cy + 6, here ? Colors.WHITE : Colors.MUTED, false);
				ui.region(nx, cy + 2, Math.max(60, body.textWidth(wp.name)), 16, new Runnable() {
					public void run() {
						startEditing(wp);
					}
				});
			}
			String info = here ? Math.round(Waypoints.distance(st, wp)) + "m  " + wp.x + " " + wp.y + " " + wp.z : "other dimension";
			int ix = cx + cw - 70 - body.textWidth(info);
			body.text(info, ix, cy + 6, Colors.MUTED, false);
			ui.toggle(wp.visible, cx + cw - 58, cy + 5, save(new Runnable() {
				public void run() {
					wp.visible = !wp.visible;
				}
			}));
			ui.button("x", cx + cw - 18, cy + 3, 18, 16, Ui.GHOST, save(new Runnable() {
				public void run() {
					if (editing == wp) stopEditing(false);
					list.remove(wp);
				}
			}));
			cy += rowH;
		}
		body.text("Click a name to rename it. Click the color to change it.", cx, cy + 4, Colors.MUTED, false);
		return cy + 18;
	}

	private static final String[] SHAPES = {"square", "round"};
	private static final String[] SIZE_NAMES = {"Small", "Medium", "Large"};
	private static final String[] NAME_MODES = {"all", "players", "none"};

	private int mapTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
		final AuroraConfig.MapSettings m = cfg.map;
		AuroraConfig.Widget widget = cfg.widget("minimap");
		final boolean shown = widget != null && widget.enabled;
		cy += ui.toggleRow("Show the minimap", "Drag it around in Edit HUD layout.", shown, cx, cy, cw, save(new Runnable() {
			public void run() {
				AuroraConfig.Widget w = cfg.widget("minimap");
				if (w != null) w.enabled = !w.enabled;
			}
		})) + 2;
		if (core.state != null && core.state.inWorld()) {
			ui.button("Open world map", cx, cy, 120, 18, Ui.PRIMARY, new Runnable() {
				public void run() {
					core.host.openWorldMap();
				}
			});
			body.text("or press M in game", cx + 128, cy + 5, Colors.MUTED, false);
			cy += 26;
		}
		cy = section(body, "Minimap", cx, cy);
		int shape = "round".equals(m.shape) ? 1 : 0;
		final int nextShape = (shape + 1) % 2;
		cy = stepper(body, "Shape", "round".equals(m.shape) ? "Round" : "Square", cx, cy, cw, new Runnable() {
			public void run() {
				m.shape = SHAPES[nextShape];
			}
		}, new Runnable() {
			public void run() {
				m.shape = SHAPES[nextShape];
			}
		});
		cy = stepper(body, "Size", SIZE_NAMES[Math.max(0, Math.min(2, m.size))], cx, cy, cw, new Runnable() {
			public void run() {
				m.size = Math.max(0, m.size - 1);
			}
		}, new Runnable() {
			public void run() {
				m.size = Math.min(2, m.size + 1);
			}
		});
		double bpp = Minimap.blocksPerPixel(cfg);
		String zoom = (bpp < 1 ? "Close" : bpp == 1 ? "Normal" : "Far") + " (" + Math.round(Minimap.size(cfg) * bpp) + " blocks across)";
		cy = stepper(body, "Zoom", zoom, cx, cy, cw, new Runnable() {
			public void run() {
				cfg.minimapZoom = Math.max(1, cfg.minimapZoom - 1);
			}
		}, new Runnable() {
			public void run() {
				cfg.minimapZoom = Math.min(Minimap.ZOOMS.length, cfg.minimapZoom + 1);
			}
		});
		cy += ui.toggleRow("Turn with me", "Off keeps north at the top.", m.rotate, cx, cy, cw, save(new Runnable() {
			public void run() {
				m.rotate = !m.rotate;
			}
		})) + 2;
		cy += ui.toggleRow("Coordinates under the map", null, m.showCoords, cx, cy, cw, save(new Runnable() {
			public void run() {
				m.showCoords = !m.showCoords;
			}
		})) + 2;
		cy += ui.toggleRow("Biome under the map", null, m.showBiome, cx, cy, cw, save(new Runnable() {
			public void run() {
				m.showBiome = !m.showBiome;
			}
		})) + 2;
		cy = section(body, "On both maps", cx, cy + 4);
		cy += ui.toggleRow("Players", "Their heads, from their skins.", m.players, cx, cy, cw, save(new Runnable() {
			public void run() {
				m.players = !m.players;
			}
		})) + 2;
		cy += ui.toggleRow("Hostile mobs", null, m.hostile, cx, cy, cw, save(new Runnable() {
			public void run() {
				m.hostile = !m.hostile;
			}
		})) + 2;
		cy += ui.toggleRow("Animals and other mobs", null, m.passive, cx, cy, cw, save(new Runnable() {
			public void run() {
				m.passive = !m.passive;
			}
		})) + 2;
		int mode = 0;
		for (int i = 0; i < NAME_MODES.length; i++) if (NAME_MODES[i].equals(m.names)) mode = i;
		final int prev = (mode + NAME_MODES.length - 1) % NAME_MODES.length, next = (mode + 1) % NAME_MODES.length;
		String[] labels = {"Everyone", "Players only", "Off"};
		cy = stepper(body, "Names above icons", labels[mode], cx, cy, cw, new Runnable() {
			public void run() {
				m.names = NAME_MODES[prev];
			}
		}, new Runnable() {
			public void run() {
				m.names = NAME_MODES[next];
			}
		});
		body.text("Z changes the minimap zoom in game. Waypoints and the map are saved with each world.", cx, cy + 4, Colors.MUTED, false);
		return cy + 18;
	}

	private int capeTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
		body.text("Only you can see your cape.", cx, cy, Colors.MUTED, false);
		cy += 14;
		int tile = 52, gap = 8, perRow = Math.max(1, (cw + gap) / (tile + gap));
		for (int i = 0; i < Capes.IDS.length; i++) {
			final String id = Capes.IDS[i];
			int col = i % perRow, row = i / perRow;
			int tx = cx + col * (tile + gap), ty = cy + row * (tile + 22);
			boolean sel = id.equals(cfg.cape);
			boolean available = !"custom".equals(id) || core.customCapeFile.isFile();
			body.fill(tx, ty, tx + tile, ty + tile, 0xFF0B0F14);
			// cape shape preview
			int[] pv = Capes.PREVIEW[i];
			body.gradientV(tx + 14, ty + 6, tx + tile - 14, ty + tile - 6, pv[0], pv[1]);
			if ("none".equals(id)) body.fill(tx + 14, ty + 6, tx + tile - 14, ty + tile - 6, 0xFF1A2229);
			body.outline(tx, ty, tx + tile, ty + tile, sel ? ui.accent : 0x22FFFFFF);
			if (sel) body.outline(tx + 1, ty + 1, tx + tile - 1, ty + tile - 1, ui.accent);
			body.textCentered(Capes.NAMES[i], tx + tile / 2, ty + tile + 4, available ? Colors.WHITE : Colors.MUTED, false);
			if (available) {
				ui.region(tx, ty, tile, tile + 14, save(new Runnable() {
					public void run() {
						cfg.cape = id;
					}
				}));
			}
		}
		int rows = (Capes.IDS.length + perRow - 1) / perRow;
		cy += rows * (tile + 22);
		body.text("For your own image, pick one in Aurora Launcher: Settings, Aurora Client.", cx, cy, Colors.MUTED, false);
		return cy + 14;
	}

	private int themeTab(Canvas body, final AuroraCore core, final AuroraConfig cfg, int cx, int cy, int cw) {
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
			body.fill(sx, cy, sx + 20, cy + 20, Colors.parseHex(hex, 0));
			if (hex.equalsIgnoreCase(cfg.accent)) body.outline(sx - 2, cy - 2, sx + 22, cy + 22, Colors.WHITE);
			ui.region(sx, cy, 20, 20, save(new Runnable() {
				public void run() {
					cfg.accent = hex;
					cfg.useLauncherAccent = false;
				}
			}));
			sx += 26;
		}
		return cy + 30;
	}

	/** "Label   [-] value [+]" row. */
	private int stepper(Canvas body, String label, String value, int cx, int cy, int cw, Runnable minus, Runnable plus) {
		body.text(label, cx, cy + 6, Colors.WHITE, false);
		int vw = Math.max(40, body.textWidth(value) + 10);
		int sx = cx + cw - (36 + vw);
		ui.button("-", sx, cy + 2, 18, 16, Ui.SECONDARY, save(minus));
		body.textCentered(value, sx + 18 + vw / 2, cy + 6, Colors.TEXT, false);
		ui.button("+", sx + 18 + vw, cy + 2, 18, 16, Ui.SECONDARY, save(plus));
		return cy + 24;
	}

	// ---------- text editing (waypoint names) ----------

	public boolean editing() {
		return editing != null;
	}

	private void startEditing(AuroraConfig.Waypoint wp) {
		stopEditing(true);
		editing = wp;
		buffer.setLength(0);
		buffer.append(wp.name);
	}

	/** Ends editing; saves the name if {@code keep}. */
	public void stopEditing(boolean keep) {
		if (editing != null && keep) {
			String name = buffer.toString().trim();
			if (!name.isEmpty()) editing.name = name;
			AuroraCore.get().save();
		}
		editing = null;
	}

	public void typed(String text) {
		if (editing == null || text == null) return;
		for (char ch : text.toCharArray()) {
			if (ch >= 32 && ch != 127 && buffer.length() < 32) buffer.append(ch);
		}
	}

	public void backspace() {
		if (editing != null && buffer.length() > 0) buffer.setLength(buffer.length() - 1);
	}

	public void scroll(double amount) {
		scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.round(amount * 16)));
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
		boolean hit = ui.click(mx, my);
		return hit;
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

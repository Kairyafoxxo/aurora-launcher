package dev.aurora.client.modern;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.common.Crosshair;
import dev.aurora.client.common.Hud;
import dev.aurora.client.common.PauseUi;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;

/** Aurora Client for Minecraft 26.4. */
public final class AuroraClientMod implements ClientModInitializer {
	/** Set when the player picks "Classic menu"; lasts until the game restarts. */
	static boolean classicMenu;

	private static KeyMapping settingsKey;
	private static KeyMapping zoomKey;
	private static KeyMapping sprintKey;
	private static KeyMapping waypointKey;
	private boolean sprintHeldByUs;

	@Override
	public void onInitializeClient() {
		AuroraCore core = AuroraCore.init(FabricLoader.getInstance().getGameDir().toFile(), new ModernOptions());
		ModernState state = new ModernState();
		core.host = new ModernHost(state);
		core.state = state;

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("aurora", "main"));
		settingsKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.aurora.settings", InputConstants.KEY_RSHIFT, category));
		zoomKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.aurora.zoom", InputConstants.KEY_C, category));
		sprintKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.aurora.toggle_sprint", InputConstants.KEY_V, category));
		waypointKey = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.aurora.waypoint", InputConstants.KEY_B, category));

		// Custom crosshair replaces the vanilla one when it's on.
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> graphics -> {
			if (!core.config.crosshair.enabled) {
				original.extractRenderState(graphics);
				return;
			}
			if (!state.firstPerson()) return;
			Crosshair.draw(new ModernCanvas(graphics, Minecraft.getInstance().font), core.config.crosshair,
					graphics.guiWidth() / 2, graphics.guiHeight() / 2, core.accent());
		});

		// Hide repeats of the last chat message (timestamps are added in ChatComponentMixin).
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, timestamp) ->
				allowMessage(core, message.getString()));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || allowMessage(core, message.getString()));

		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> core.started());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			core.stopping();
			mc.options.save();
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> tick(mc, core));

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("aurora", "hud"), graphics -> {
			Minecraft mc = Minecraft.getInstance();
			core.frame(mc.options.keyAttack.isDown(), mc.options.keyUse.isDown());
			core.features.updateZoom(zoomKey.isDown() && mc.gui.screen() == null);
			if (mc.gui.screen() instanceof AuroraHudEditorScreen) return; // the editor draws its own copy
			ModernCanvas canvas = new ModernCanvas(graphics, mc.font);
			Hud.Frame f = new Hud.Frame();
			f.c = canvas;
			f.s = state;
			f.cfg = core.config;
			f.counters = core.counters;
			f.accent = core.accent();
			f.screenW = graphics.guiWidth();
			f.screenH = graphics.guiHeight();
			f.sprintToggled = core.features.sprintToggled();
			Hud.render(f);
			core.drawNotice(canvas, graphics.guiWidth());
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof PauseScreen) || !core.config.customMenus) return;
			ScreenEvents.afterBackground(screen).register((s, g) ->
					PauseUi.decorate(new ModernCanvas(g, mc.font), s.width, s.height));
			Screens.getWidgets(screen).add(new AuroraButton(10, 30, 110, 20, "Aurora settings", () -> core.host.openSettings()));
		});
	}

	private static boolean allowMessage(AuroraCore core, String plain) {
		int n = core.chat.repeatCount(plain);
		return !core.config.chat.stackRepeats || n == 1;
	}

	private void tick(Minecraft mc, AuroraCore core) {
		Screen screen = mc.gui.screen();
		while (settingsKey.consumeClick()) {
			if (screen == null) core.host.openSettings();
		}
		while (sprintKey.consumeClick()) core.features.pressToggleSprint();
		while (waypointKey.consumeClick()) {
			if (screen == null) core.addWaypointHere();
		}

		// Toggle sprint: hold the sprint key for the player while it's on.
		boolean want = core.features.sprintToggled() && mc.player != null && screen == null;
		if (want) {
			mc.options.keySprint.setDown(true);
			sprintHeldByUs = true;
		} else if (sprintHeldByUs) {
			mc.options.keySprint.setDown(false);
			sprintHeldByUs = false;
		}

		boolean optionsOpen = screen != null && screen.getClass().getName().contains("Options");
		core.tick(optionsOpen);

		// Zoom still works with the HUD hidden (F1), when HUD elements don't run.
		if (mc.gui.hud.isHidden()) core.features.updateZoom(zoomKey.isDown() && screen == null);

		if (screen instanceof TitleScreen && core.config.customMenus && !classicMenu) {
			mc.gui.setScreen(new AuroraTitleScreen(new ModernState().minecraftVersion()));
		}
	}
}

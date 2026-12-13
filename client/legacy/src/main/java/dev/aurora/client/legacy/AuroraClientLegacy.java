package dev.aurora.client.legacy;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.common.Crosshair;
import dev.aurora.client.common.Hud;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.legacyfabric.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.legacyfabric.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.legacyfabric.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.legacyfabric.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SettingsScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.VideoOptionsScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.Window;
import org.lwjgl.input.Keyboard;

/** Aurora Client for Minecraft 1.8.9 (Legacy Fabric). */
public final class AuroraClientLegacy implements ClientModInitializer {
	/** Set when the player picks "Classic menu"; lasts until the game restarts. */
	static boolean classicMenu;

	private KeyBinding settingsKey;
	private KeyBinding zoomKey;
	private KeyBinding sprintKey;
	private KeyBinding waypointKey;
	private KeyBinding sneakKey;
	private KeyBinding freelookKey;
	private KeyBinding worldMapKey;
	private KeyBinding minimapZoomKey;
	private boolean sprintHeldByUs;
	private boolean sneakHeldByUs;
	private int perspectiveBeforeFreelook = -1;

	@Override
	public void onInitializeClient() {
		final AuroraCore core = AuroraCore.init(FabricLoader.getInstance().getGameDir().toFile(), new LegacyOptions());
		final LegacyState state = new LegacyState();
		core.host = new LegacyHost(state);
		core.state = state;

		settingsKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.settings", Keyboard.KEY_RSHIFT, "key.categories.aurora"));
		zoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.zoom", Keyboard.KEY_C, "key.categories.aurora"));
		sprintKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.toggle_sprint", Keyboard.KEY_V, "key.categories.aurora"));
		waypointKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.waypoint", Keyboard.KEY_B, "key.categories.aurora"));
		sneakKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.toggle_sneak", Keyboard.KEY_G, "key.categories.aurora"));
		freelookKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.freelook", Keyboard.KEY_LMENU, "key.categories.aurora"));
		worldMapKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.world_map", Keyboard.KEY_M, "key.categories.aurora"));
		minimapZoomKey = KeyBindingHelper.registerKeyBinding(new KeyBinding("key.aurora.minimap_zoom", Keyboard.KEY_Z, "key.categories.aurora"));
		dev.aurora.client.common.map.MobFaces.legacy = true;

		ClientLifecycleEvents.CLIENT_STARTED.register(client -> core.started());
		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			core.stopping();
			client.options.save();
		});

		ClientTickEvents.END_CLIENT_TICK.register(client -> tick(client, core));

		HudRenderCallback.EVENT.register((client, tickDelta) -> {
			core.frame(client.options.attackKey.isPressed(), client.options.useKey.isPressed());
			core.features.updateZoom(zoomKey.isPressed() && client.currentScreen == null);
			if (client.currentScreen instanceof LegacyScreens.HudEditor) return;
			Window window = new Window(client);
			LegacyCanvas canvas = new LegacyCanvas(client);
			Hud.Frame f = new Hud.Frame();
			f.c = canvas;
			f.s = state;
			f.cfg = core.config;
			f.counters = core.counters;
			f.accent = core.accent();
			f.screenW = window.getWidth();
			f.screenH = window.getHeight();
			f.sprintToggled = core.features.sprintToggled();
			Hud.render(f);
			// Vanilla's crosshair is hidden by InGameHudMixin when this one is on.
			if (core.config.crosshair.enabled && state.firstPerson() && client.currentScreen == null) {
				Crosshair.draw(canvas, core.config.crosshair, window.getWidth() / 2, window.getHeight() / 2, core.accent());
			}
			core.drawNotice(canvas, window.getWidth());
			GlStateManager.color(1f, 1f, 1f, 1f);
		});
	}

	private void tick(MinecraftClient client, AuroraCore core) {
		Screen screen = client.currentScreen;
		while (settingsKey.wasPressed()) {
			if (screen == null) core.host.openSettings();
		}
		while (sprintKey.wasPressed()) core.features.pressToggleSprint();
		while (sneakKey.wasPressed()) core.features.pressToggleSneak();
		while (worldMapKey.wasPressed()) {
			if (screen == null && client.player != null) core.host.openWorldMap();
		}
		while (minimapZoomKey.wasPressed()) {
			if (screen == null) core.cycleMinimapZoom();
		}
		while (waypointKey.wasPressed()) {
			if (screen == null) core.addWaypointHere();
		}

		boolean want = core.features.sprintToggled() && client.player != null && screen == null;
		if (want) {
			KeyBinding.setKeyPressed(client.options.sprintKey.getCode(), true);
			sprintHeldByUs = true;
		} else if (sprintHeldByUs) {
			KeyBinding.setKeyPressed(client.options.sprintKey.getCode(), false);
			sprintHeldByUs = false;
		}

		boolean sneak = core.features.sneakToggled() && client.player != null && screen == null;
		if (sneak) {
			KeyBinding.setKeyPressed(client.options.sneakKey.getCode(), true);
			sneakHeldByUs = true;
		} else if (sneakHeldByUs) {
			KeyBinding.setKeyPressed(client.options.sneakKey.getCode(), false);
			sneakHeldByUs = false;
		}

		// Freelook: third person while held; EntityMixin and GameRendererMixin do the looking.
		boolean look = freelookKey.isPressed() && screen == null && client.player != null && core.freelookAllowed();
		if (look && !core.freelook.active()) {
			core.freelook.start(client.player.yaw, client.player.pitch);
			perspectiveBeforeFreelook = client.options.perspective;
			client.options.perspective = 1;
		} else if (!look && core.freelook.active()) {
			core.freelook.stop();
			if (perspectiveBeforeFreelook >= 0) client.options.perspective = perspectiveBeforeFreelook;
			perspectiveBeforeFreelook = -1;
		}

		boolean optionsOpen = screen instanceof SettingsScreen || screen instanceof VideoOptionsScreen;
		core.tick(optionsOpen);

		if (client.options.hudHidden) core.features.updateZoom(zoomKey.isPressed() && screen == null);

		if (core.config.customMenus) {
			if (screen instanceof TitleScreen && !classicMenu) {
				client.setScreen(new LegacyScreens.Title());
			} else if (screen != null && screen.getClass() == GameMenuScreen.class) {
				client.setScreen(new LegacyScreens.Pause());
			}
		}
	}
}

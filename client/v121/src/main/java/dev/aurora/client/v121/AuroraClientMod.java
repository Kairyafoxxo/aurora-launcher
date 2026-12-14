package dev.aurora.client.v121;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.common.Crosshair;
import dev.aurora.client.common.Hud;
import dev.aurora.client.common.PauseUi;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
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
import net.minecraft.network.chat.Component;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.pack.PackActivationType;
import net.minecraft.client.CameraType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;

/** Aurora Client for Minecraft 1.21.11. */
public final class AuroraClientMod implements ClientModInitializer {
	/** Set when the player picks "Classic menu"; lasts until the game restarts. */
	static boolean classicMenu;

	private static KeyMapping settingsKey;
	private static KeyMapping zoomKey;
	private static KeyMapping sprintKey;
	private static KeyMapping waypointKey;
	private static KeyMapping sneakKey;
	private static KeyMapping freelookKey;
	private static KeyMapping worldMapKey;
	private static KeyMapping minimapZoomKey;
	private boolean sprintHeldByUs;
	private boolean sneakHeldByUs;
	private CameraType cameraBeforeFreelook;

	@Override
	public void onInitializeClient() {
		AuroraCore core = AuroraCore.init(FabricLoader.getInstance().getGameDir().toFile(), new ModernOptions());
		ModernState state = new ModernState();
		core.host = new ModernHost(state);
		core.state = state;

		// "Aurora Style": Aurora's look for vanilla buttons, sliders, text boxes and lists. It's a
		// built-in resource pack (on by default) so it can be turned off under Resource Packs.
		FabricLoader.getInstance().getModContainer("aurora-client").ifPresent(container ->
				ResourceLoader.registerBuiltinPack(Identifier.fromNamespaceAndPath("aurora", "aurora_style"), container,
						Component.literal("Aurora Style"), PackActivationType.DEFAULT_ENABLED));

		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("aurora", "main"));
		settingsKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.settings", InputConstants.KEY_RSHIFT, category));
		zoomKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.zoom", InputConstants.KEY_C, category));
		sprintKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.toggle_sprint", InputConstants.KEY_V, category));
		waypointKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.waypoint", InputConstants.KEY_B, category));
		sneakKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.toggle_sneak", InputConstants.KEY_G, category));
		freelookKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.freelook", InputConstants.KEY_LALT, category));
		worldMapKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.world_map", InputConstants.KEY_M, category));
		minimapZoomKey = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.aurora.minimap_zoom", InputConstants.KEY_Z, category));

		// Combo, reach, target HUD and hit particles. Fires on this client before the attack is sent.
		AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
			Minecraft mc = Minecraft.getInstance();
			if (!level.isClientSide() || player != mc.player || !(entity instanceof LivingEntity target)) return InteractionResult.PASS;
			double reach = mc.hitResult != null ? player.getEyePosition().distanceTo(mc.hitResult.getLocation()) : -1;
			core.combat.onAttack(reach, target.hurtTime == 0);
			ModernState.lastTarget = target;
			ModernState.lastTargetAt = System.currentTimeMillis();
			if (core.config.pvp.hitParticles) mc.particleEngine.createTrackingEmitter(target, ParticleTypes.CRIT);
			return InteractionResult.PASS;
		});

		// Custom crosshair replaces the vanilla one when it's on.
		HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (graphics, tick) -> {
			if (!core.config.crosshair.enabled) {
				original.render(graphics, tick);
				return;
			}
			if (!state.firstPerson()) return;
			Crosshair.draw(new ModernCanvas(graphics, Minecraft.getInstance().font), core.config.crosshair,
					graphics.guiWidth() / 2, graphics.guiHeight() / 2, core.accent());
		});

		// Hide repeats of the last chat message (timestamps are added in ChatComponentMixin).
		ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, timestamp) ->
				allowMessage(core, message.getString()));
		ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> {
			if (overlay) return true;
			core.onChat(message.getString()); // AutoGG watches server messages
			return allowMessage(core, message.getString());
		});

		// Hide the scoreboard, boss bar and titles when asked (other overlays are in HudMixin).
		HudElementRegistry.replaceElement(VanillaHudElements.SCOREBOARD, original -> (graphics, tick) -> {
			if (!core.config.visuals.hideScoreboard) original.render(graphics, tick);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.BOSS_BAR, original -> (graphics, tick) -> {
			if (!core.config.visuals.hideBossBar) original.render(graphics, tick);
		});
		HudElementRegistry.replaceElement(VanillaHudElements.TITLE_AND_SUBTITLE, original -> (graphics, tick) -> {
			if (!core.config.visuals.hideTitles) original.render(graphics, tick);
		});

		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> core.started());
		ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
			core.stopping();
			mc.options.save();
		});

		ClientTickEvents.END_CLIENT_TICK.register(mc -> tick(mc, core));

		HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("aurora", "hud"), (graphics, tick) -> {
			Minecraft mc = Minecraft.getInstance();
			core.frame(mc.options.keyAttack.isDown(), mc.options.keyUse.isDown());
			core.features.updateZoom(zoomKey.isDown() && mc.screen == null);
			if (mc.screen instanceof AuroraHudEditorScreen) return; // the editor draws its own copy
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
			f.editing = false;
			Hud.render(f);
			core.drawNotice(canvas, graphics.guiWidth());
		});

		ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
			if (!(screen instanceof PauseScreen) || !core.config.customMenus) return;
			ScreenEvents.afterBackground(screen).register((s, g, mouseX, mouseY, delta) ->
					PauseUi.decorate(new ModernCanvas(g, mc.font), s.width, s.height));
			Screens.getButtons(screen).add(new AuroraButton(10, 30, 110, 20, "Aurora settings", () -> core.host.openSettings()));
		});
	}

	private static boolean allowMessage(AuroraCore core, String plain) {
		int n = core.chat.repeatCount(plain);
		return !core.config.chat.stackRepeats || n == 1;
	}

	private void tick(Minecraft mc, AuroraCore core) {
		Screen screen = mc.screen;
		while (settingsKey.consumeClick()) {
			if (screen == null) core.host.openSettings();
		}
		while (sprintKey.consumeClick()) core.features.pressToggleSprint();
		while (sneakKey.consumeClick()) core.features.pressToggleSneak();
		while (waypointKey.consumeClick()) {
			if (screen == null) core.addWaypointHere();
		}
		while (worldMapKey.consumeClick()) {
			if (screen == null && mc.player != null) core.host.openWorldMap();
		}
		while (minimapZoomKey.consumeClick()) {
			if (screen == null) core.cycleMinimapZoom();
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

		// Toggle sneak works the same way.
		boolean sneak = core.features.sneakToggled() && mc.player != null && screen == null;
		if (sneak) {
			mc.options.keyShift.setDown(true);
			sneakHeldByUs = true;
		} else if (sneakHeldByUs) {
			mc.options.keyShift.setDown(false);
			sneakHeldByUs = false;
		}

		// Freelook: third person while held; EntityMixin and CameraMixin do the looking.
		boolean look = freelookKey.isDown() && screen == null && mc.player != null && core.freelookAllowed();
		if (look && !core.freelook.active()) {
			core.freelook.start(mc.player.getYRot(), mc.player.getXRot());
			cameraBeforeFreelook = mc.options.getCameraType();
			mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
		} else if (!look && core.freelook.active()) {
			core.freelook.stop();
			if (cameraBeforeFreelook != null) mc.options.setCameraType(cameraBeforeFreelook);
			cameraBeforeFreelook = null;
		}

		boolean optionsOpen = screen instanceof net.minecraft.client.gui.screens.options.OptionsScreen
				|| screen instanceof net.minecraft.client.gui.screens.options.OptionsSubScreen;
		core.tick(optionsOpen);

		// Zoom still works with the HUD hidden (F1), when HUD elements don't run.
		if (mc.options.hideGui) core.features.updateZoom(zoomKey.isDown() && screen == null);

		if (screen instanceof TitleScreen && core.config.customMenus && !classicMenu) {
			mc.setScreen(new AuroraTitleScreen(new ModernState().minecraftVersion()));
		}
	}
}

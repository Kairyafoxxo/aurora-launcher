package dev.aurora.client.modern;

import dev.aurora.client.common.Host;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.options.OptionsScreen;

/** Screen navigation on 26.4. */
final class ModernHost implements Host {
	private final ModernState state;

	ModernHost(ModernState state) {
		this.state = state;
	}

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	private static void show(Screen s) {
		mc().gui.setScreen(s);
	}

	private static Screen current() {
		return mc().gui.screen();
	}

	/**
	 * Opens a vanilla or mod screen by class name with a (Screen parent) constructor.
	 * Minecraft 26.x is unobfuscated, so class names are stable at runtime.
	 */
	private static boolean openByName(String className) {
		try {
			Class<?> c = Class.forName(className);
			show((Screen) c.getConstructor(Screen.class).newInstance(current()));
			return true;
		} catch (ReflectiveOperationException | RuntimeException e) {
			System.err.println("[Aurora] Couldn't open " + className + ": " + e);
			return false;
		}
	}

	@Override public void openSettings() { show(new AuroraSettingsScreen(current())); }
	@Override public void openHudEditor() { show(new AuroraHudEditorScreen(current(), state)); }
	@Override public void openWorldMap() { if (state.inWorld()) show(new AuroraWorldMapScreen(current())); }

	@Override
	public void back() {
		Screen s = current();
		show(s instanceof AuroraScreen a ? a.parent : null);
	}

	@Override
	public void openSingleplayer() {
		if (!openByName("net.minecraft.client.gui.screens.worldselection.SelectWorldScreen")) openVanillaTitle();
	}

	@Override
	public void openMultiplayer() {
		if (!openByName("net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen")) openVanillaTitle();
	}

	@Override public void openOptions() { show(new OptionsScreen(current(), mc().options)); }

	@Override
	public Runnable modsAction() {
		if (!FabricLoader.getInstance().isModLoaded("modmenu")) return null;
		return () -> openByName("com.terraformersmc.modmenu.gui.ModsScreen");
	}

	@Override
	public void openVanillaTitle() {
		AuroraClientMod.classicMenu = true;
		show(new TitleScreen());
	}

	@Override public void quit() { mc().stop(); }

	@Override
	public void sendChat(String message) {
		var player = Minecraft.getInstance().player;
		if (player != null) player.connection.sendChat(message);
	}
}

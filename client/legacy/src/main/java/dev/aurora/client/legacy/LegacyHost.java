package dev.aurora.client.legacy;

import dev.aurora.client.common.Host;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.SettingsScreen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.world.SelectWorldScreen;

/** Screen navigation on 1.8.9. */
final class LegacyHost implements Host {
	private final LegacyState state;

	LegacyHost(LegacyState state) {
		this.state = state;
	}

	private static MinecraftClient mc() {
		return MinecraftClient.getInstance();
	}

	private static Screen current() {
		return mc().currentScreen;
	}

	public void openSettings() { mc().setScreen(new LegacyScreens.Settings(current())); }
	public void openHudEditor() { mc().setScreen(new LegacyScreens.HudEditor(current(), state)); }
	public void openWorldMap() { if (state.inWorld()) mc().setScreen(new LegacyScreens.WorldMap(current())); }

	public void back() {
		Screen s = current();
		mc().setScreen(s instanceof LegacyScreens.AuroraScreen ? ((LegacyScreens.AuroraScreen) s).parent : null);
	}

	public void openSingleplayer() { mc().setScreen(new SelectWorldScreen(current())); }
	public void openMultiplayer() { mc().setScreen(new MultiplayerScreen(current())); }
	public void openOptions() { mc().setScreen(new SettingsScreen(current(), mc().options)); }
	public Runnable modsAction() { return null; }

	public void openVanillaTitle() {
		AuroraClientLegacy.classicMenu = true;
		mc().setScreen(new TitleScreen());
	}

	public void quit() { mc().scheduleStop(); }

	public void sendChat(String message) {
		if (mc().player != null) mc().player.sendChatMessage(message);
	}
}

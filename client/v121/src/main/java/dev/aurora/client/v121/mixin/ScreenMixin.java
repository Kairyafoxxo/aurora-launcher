package dev.aurora.client.v121.mixin;

import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.common.TitleUi;
import dev.aurora.client.v121.AuroraScreen;
import dev.aurora.client.v121.ModernCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Out of a world, every menu's background becomes deep space: the moving starfield and a
 * scene that belongs to that menu (Options, Multiplayer, Select World, Mods). In a world the
 * game stays visible behind menus, as usual.
 */
@Mixin(Screen.class)
public abstract class ScreenMixin {
	@Shadow
	@Final
	protected Minecraft minecraft;

	@Shadow
	public int width;

	@Shadow
	public int height;

	@Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true)
	private void aurora$space(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core == null || !core.config.customMenus || minecraft == null || minecraft.level != null) return;
		if ((Object) this instanceof AuroraScreen) return; // Aurora's own screens draw their sky themselves
		String scene = TitleUi.sceneFor(sceneKey((Screen) (Object) this));
		TitleUi.paintScene(ModernCanvas.of(graphics), width, height, mouseX, mouseY, core.accent(), scene);
		ci.cancel();
	}

	/**
	 * The 26.4 class name for this kind of menu, for TitleUi.sceneFor. 1.21.11 is obfuscated at runtime,
	 * so the game's own screens are recognised by type instead of by name.
	 */
	@org.spongepowered.asm.mixin.Unique
	private static String sceneKey(Screen s) {
		if (s instanceof net.minecraft.client.gui.screens.options.OptionsScreen
				|| s instanceof net.minecraft.client.gui.screens.options.OptionsSubScreen) {
			return "net.minecraft.client.gui.screens.options.OptionsScreen";
		}
		if (s instanceof net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen
				|| s instanceof net.minecraft.client.gui.screens.ConnectScreen
				|| s instanceof net.minecraft.client.gui.screens.DirectJoinServerScreen
				|| s instanceof net.minecraft.client.gui.screens.EditServerScreen) {
			return "net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen";
		}
		if (s instanceof net.minecraft.client.gui.screens.worldselection.SelectWorldScreen
				|| s instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen
				|| s instanceof net.minecraft.client.gui.screens.worldselection.EditWorldScreen) {
			return "net.minecraft.client.gui.screens.worldselection.SelectWorldScreen";
		}
		return s.getClass().getName(); // mods like Mod Menu keep their names
	}
}

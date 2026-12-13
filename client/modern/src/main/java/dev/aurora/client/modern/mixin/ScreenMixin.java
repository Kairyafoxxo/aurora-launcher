package dev.aurora.client.modern.mixin;

import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.common.TitleUi;
import dev.aurora.client.modern.AuroraScreen;
import dev.aurora.client.modern.ModernCanvas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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

	@Inject(method = "extractBackground", at = @At("HEAD"), cancellable = true)
	private void aurora$space(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		if (core == null || !core.config.customMenus || minecraft == null || minecraft.level != null) return;
		if ((Object) this instanceof AuroraScreen) return; // Aurora's own screens draw their sky themselves
		String scene = TitleUi.sceneFor(this.getClass().getName());
		TitleUi.paintScene(ModernCanvas.of(graphics), width, height, graphics.mouseX(), graphics.mouseY(), core.accent(), scene);
		ci.cancel();
	}
}

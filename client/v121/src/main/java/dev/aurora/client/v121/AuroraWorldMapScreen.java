package dev.aurora.client.v121;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aurora.client.common.WorldMapUi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** The full-screen world map (M). */
final class AuroraWorldMapScreen extends AuroraScreen {
	private final WorldMapUi ui = new WorldMapUi();

	AuroraWorldMapScreen(Screen parent) {
		super("World map", parent);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// The map covers the whole screen.
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		ui.render(canvas(g), this.width, this.height, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int b = AuroraHudEditorScreen.commonButton(event.button());
		if (b >= 0) ui.mouseDown(event.x(), event.y(), b, this.width, this.height);
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		ui.mouseDrag(event.x(), event.y());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		ui.mouseUp();
		return true;
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		ui.scroll(mouseX, mouseY, verticalAmount, this.width, this.height);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == InputConstants.KEY_M) {
			onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		ui.closed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}

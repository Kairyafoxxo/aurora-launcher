package dev.aurora.client.v121;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aurora.client.common.HudEditorUi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** Drag HUD widgets around over the live game. */
final class AuroraHudEditorScreen extends AuroraScreen {
	private final HudEditorUi ui = new HudEditorUi();
	private final ModernState state;

	AuroraHudEditorScreen(Screen parent, ModernState state) {
		super("Edit HUD layout", parent);
		this.state = state;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// Keep the game visible (no blur) so widgets can be placed against it.
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		ui.render(canvas(g), state, this.width, this.height, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return ui.mouseDown(event.x(), event.y(), commonButton(event.button())) || super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		ui.mouseDrag(event.x(), event.y());
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		ui.mouseUp();
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		ui.scroll(mouseX, mouseY, verticalAmount);
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Aurora's shared UI numbers buttons 0 = left, 1 = right; 26.4's input numbers them differently. */
	static int commonButton(int button) {
		if (button == InputConstants.MOUSE_BUTTON_LEFT) return 0;
		if (button == InputConstants.MOUSE_BUTTON_RIGHT) return 1;
		return -1;
	}
}

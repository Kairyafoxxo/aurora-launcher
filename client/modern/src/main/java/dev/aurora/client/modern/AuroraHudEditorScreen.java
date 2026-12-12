package dev.aurora.client.modern;

import dev.aurora.client.common.HudEditorUi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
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
	public void extractBackground(GuiGraphicsExtractor g) {
		// Keep the game visible (no blur) so widgets can be placed against it.
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		ui.render(canvas(g), state, this.width, this.height, g.mouseX(), g.mouseY());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		return ui.mouseDown(event.x(), event.y(), event.button()) || super.mouseClicked(event, doubleClick);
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
}

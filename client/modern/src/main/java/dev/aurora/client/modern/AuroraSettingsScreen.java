package dev.aurora.client.modern;

import dev.aurora.client.common.SettingsUi;
import dev.aurora.client.common.Sprites;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;

/** The Right Shift menu. */
final class AuroraSettingsScreen extends AuroraScreen {
	private final SettingsUi ui = new SettingsUi();

	AuroraSettingsScreen(Screen parent) {
		super("Aurora Client", parent);
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor g) {
		if (this.minecraft.level == null) {
			canvas(g).sprite(Sprites.TITLE_BACKGROUND, 0, 0, this.width, this.height);
		} else {
			super.extractBackground(g);
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g) {
		super.extractRenderState(g);
		ui.render(canvas(g), this.width, this.height, g.mouseX(), g.mouseY());
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == 0 && ui.click(event.x(), event.y())) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		ui.scroll(verticalAmount);
		return true;
	}
}

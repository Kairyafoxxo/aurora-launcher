package dev.aurora.client.v121;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aurora.client.common.SettingsUi;
import dev.aurora.client.common.Sprites;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

/** The Right Shift menu. */
final class AuroraSettingsScreen extends AuroraScreen {
	private final SettingsUi ui = new SettingsUi();

	AuroraSettingsScreen(Screen parent) {
		super("Aurora Client", parent);
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		if (this.minecraft.level == null) {
			canvas(g).sprite(Sprites.TITLE_BACKGROUND, 0, 0, this.width, this.height);
		} else {
			super.renderBackground(g, mouseX, mouseY, delta);
		}
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		super.render(g, mouseX, mouseY, delta);
		ui.render(canvas(g), this.width, this.height, mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && ui.click(event.x(), event.y())) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean charTyped(CharacterEvent event) {
		if (ui.editing()) {
			ui.typed(event.codepointAsString());
			return true;
		}
		return super.charTyped(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (ui.editing()) {
			int key = event.key();
			if (key == InputConstants.KEY_BACKSPACE) ui.backspace();
			else if (key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) ui.stopEditing(true);
			else if (key == InputConstants.KEY_ESCAPE) ui.stopEditing(false);
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void removed() {
		ui.stopEditing(true);
		super.removed();
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		ui.scroll(verticalAmount);
		return true;
	}
}

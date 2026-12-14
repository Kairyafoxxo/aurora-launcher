package dev.aurora.client.v121;

import com.mojang.blaze3d.platform.InputConstants;
import dev.aurora.client.common.TitleUi;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.input.MouseButtonEvent;

/** Aurora's title screen; "Classic menu" goes back to the vanilla one. */
final class AuroraTitleScreen extends AuroraScreen {
	private final TitleUi ui = new TitleUi();
	private final String version;

	AuroraTitleScreen(String version) {
		super("Aurora", null);
		this.version = version;
	}

	@Override
	public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float delta) {
		// TitleUi draws its own background art.
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
		ui.render(canvas(g), this.width, this.height, mouseX, mouseY, version);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && ui.click(event.x(), event.y())) return true;
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean shouldCloseOnEsc() {
		return false;
	}

	@Override
	public void onClose() {
	}
}

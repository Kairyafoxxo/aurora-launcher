package dev.aurora.client.v121;

import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.common.Colors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;

/** A flat, accent-colored button in Aurora's style, added to the pause menu. */
final class AuroraButton extends AbstractButton {
	private final Runnable action;

	AuroraButton(int x, int y, int width, int height, String label, Runnable action) {
		super(x, y, width, height, Component.literal(label));
		this.action = action;
	}

	@Override
	protected void renderContents(GuiGraphics g, int mouseX, int mouseY, float delta) {
		int accent = AuroraCore.get().accent();
		int bg = this.isHovered() ? Colors.mix(accent, 0xFF000000, 0.15f) : accent;
		g.fill(getX(), getY(), getX() + width, getY() + height, bg);
		var font = Minecraft.getInstance().font;
		String label = getMessage().getString();
		g.drawString(font, label, getX() + (width - font.width(label)) / 2, getY() + (height - 8) / 2, 0xFFFFFFFF, false);
	}

	@Override
	public void onPress(InputWithModifiers input) {
		action.run();
	}

	@Override
	protected void updateWidgetNarration(NarrationElementOutput output) {
		// Uses the label for narration by default.
	}
}

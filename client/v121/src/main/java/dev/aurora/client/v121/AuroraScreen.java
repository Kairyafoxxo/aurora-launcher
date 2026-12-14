package dev.aurora.client.v121;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for Aurora's screens: remembers where to go back to. */
public abstract class AuroraScreen extends Screen {
	final Screen parent;

	AuroraScreen(String title, Screen parent) {
		super(Component.literal(title));
		this.parent = parent;
	}

	ModernCanvas canvas(GuiGraphics g) {
		return new ModernCanvas(g, this.font);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(parent);
	}
}

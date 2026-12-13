package dev.aurora.client.modern;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Base for Aurora's screens: remembers where to go back to. */
public abstract class AuroraScreen extends Screen {
	final Screen parent;

	AuroraScreen(String title, Screen parent) {
		super(Component.literal(title));
		this.parent = parent;
	}

	ModernCanvas canvas(GuiGraphicsExtractor g) {
		return new ModernCanvas(g, this.font);
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(parent);
	}
}

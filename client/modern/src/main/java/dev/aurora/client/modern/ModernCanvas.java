package dev.aurora.client.modern;

import dev.aurora.client.common.Canvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Shared UI drawing on Minecraft 26.4's GUI renderer. */
public final class ModernCanvas implements Canvas {
	private final GuiGraphicsExtractor g;
	private final Font font;

	ModernCanvas(GuiGraphicsExtractor g, Font font) {
		this.g = g;
		this.font = font;
	}

	/** A canvas for any screen's graphics, with the game font. */
	public static ModernCanvas of(GuiGraphicsExtractor g) {
		return new ModernCanvas(g, net.minecraft.client.Minecraft.getInstance().font);
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int argb) {
		if ((argb >>> 24) == 0) return;
		g.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void text(String text, int x, int y, int argb, boolean shadow) {
		g.text(font, text, x, y, argb, shadow);
	}

	@Override
	public int textWidth(String text) {
		return font.width(text);
	}

	@Override
	public int fontHeight() {
		return font.lineHeight;
	}

	@Override
	public void sprite(String name, int x, int y, int width, int height) {
		g.blitSprite(GuiPipeline.TEXTURED, Identifier.fromNamespaceAndPath("aurora", name), x, y, width, height);
	}

	@Override
	public void item(Object stack, int x, int y) {
		if (stack instanceof ItemStack s) g.fakeItem(s, x, y);
	}

	@Override
	public void pushScale(float scale) {
		g.pose().pushMatrix();
		g.pose().scale(scale, scale);
	}

	@Override
	public void popScale() {
		g.pose().popMatrix();
	}
}

package dev.aurora.client.v121;

import dev.aurora.client.common.Canvas;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Shared UI drawing on Minecraft 1.21.11's GUI renderer. */
public final class ModernCanvas implements Canvas {
	private final GuiGraphics g;
	private final Font font;

	ModernCanvas(GuiGraphics g, Font font) {
		this.g = g;
		this.font = font;
	}

	/** A canvas for any screen's graphics, with the game font. */
	public static ModernCanvas of(GuiGraphics g) {
		return new ModernCanvas(g, net.minecraft.client.Minecraft.getInstance().font);
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int argb) {
		if ((argb >>> 24) == 0) return;
		g.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void text(String text, int x, int y, int argb, boolean shadow) {
		g.drawString(font, text, x, y, argb, shadow);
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
		g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.fromNamespaceAndPath("aurora", name), x, y, width, height);
	}

	@Override
	public void item(Object stack, int x, int y) {
		if (stack instanceof ItemStack s) g.renderFakeItem(s, x, y);
	}

	/** Textures made in code (minimap, world map), by name. */
	private static final java.util.Map<String, DynamicImage> IMAGES = new java.util.HashMap<>();

	private static final class DynamicImage {
		final int w, h;
		final net.minecraft.client.renderer.texture.DynamicTexture texture;
		final Identifier id;

		DynamicImage(String key, int w, int h) {
			this.w = w;
			this.h = h;
			this.texture = new net.minecraft.client.renderer.texture.DynamicTexture(() -> "aurora " + key, w, h, false);
			this.id = Identifier.fromNamespaceAndPath("aurora", "dynamic/" + key);
			net.minecraft.client.Minecraft.getInstance().getTextureManager().register(id, texture);
		}

		void upload(int[] argb) {
			var image = texture.getPixels();
			for (int y = 0; y < h; y++) {
				int row = y * w;
				for (int x = 0; x < w; x++) image.setPixel(x, y, argb[row + x]);
			}
			texture.upload();
		}

		void release() {
			net.minecraft.client.Minecraft.getInstance().getTextureManager().release(id);
		}
	}

	@Override
	public void image(String key, int[] argb, int w, int h, boolean changed, int x, int y, int dw, int dh) {
		DynamicImage img = IMAGES.get(key);
		if (img == null || img.w != w || img.h != h) {
			if (img != null) img.release();
			img = new DynamicImage(key, w, h);
			IMAGES.put(key, img);
			changed = true;
		}
		if (changed) img.upload(argb);
		g.blit(RenderPipelines.GUI_TEXTURED, img.id, x, y, 0f, 0f, dw, dh, w, h, w, h);
	}

	@Override
	public void texture(Object texture, int x, int y, int w, int h, int u, int v, int uw, int vh, int tw, int th) {
		Identifier id = texture instanceof Identifier i ? i : Identifier.parse(String.valueOf(texture));
		g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, (float) u, (float) v, w, h, uw, vh, tw, th);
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

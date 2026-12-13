package dev.aurora.client.legacy;

import com.mojang.blaze3d.platform.GlStateManager;
import dev.aurora.client.common.Canvas;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawableHelper;
import net.minecraft.client.render.DiffuseLighting;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

/** Shared UI drawing on Minecraft 1.8.9 (Legacy Fabric, legacy Yarn names). */
final class LegacyCanvas implements Canvas {
	private final MinecraftClient client;

	LegacyCanvas(MinecraftClient client) {
		this.client = client;
	}

	@Override
	public void fill(int x1, int y1, int x2, int y2, int argb) {
		if ((argb >>> 24) == 0) return;
		DrawableHelper.fill(x1, y1, x2, y2, argb);
	}

	@Override
	public void text(String text, int x, int y, int argb, boolean shadow) {
		client.textRenderer.draw(text, (float) x, (float) y, argb, shadow);
	}

	@Override
	public int textWidth(String text) {
		return client.textRenderer.getStringWidth(text);
	}

	@Override
	public int fontHeight() {
		return client.textRenderer.fontHeight;
	}

	@Override
	public void sprite(String name, int x, int y, int width, int height) {
		GlStateManager.enableBlend();
		GlStateManager.blendFuncSeparate(770, 771, 1, 0); // standard alpha blending
		GlStateManager.color(1f, 1f, 1f, 1f);
		client.getTextureManager().bindTexture(new Identifier("aurora", "textures/gui/" + name + ".png"));
		DrawableHelper.drawTexture(x, y, 0f, 0f, width, height, (float) width, (float) height);
	}

	@Override
	public void item(Object stack, int x, int y) {
		if (!(stack instanceof ItemStack)) return;
		DiffuseLighting.enableNormally();
		client.getItemRenderer().renderInGuiWithOverrides((ItemStack) stack, x, y);
		DiffuseLighting.disable();
		GlStateManager.enableBlend();
	}

	@Override
	public void pushScale(float scale) {
		GlStateManager.pushMatrix();
		GlStateManager.scale(scale, scale, 1f);
	}

	@Override
	public void popScale() {
		GlStateManager.popMatrix();
	}
}

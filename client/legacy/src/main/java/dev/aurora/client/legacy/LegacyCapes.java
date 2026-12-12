package dev.aurora.client.legacy;

import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.util.Identifier;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

/** Cape textures for the local player on 1.8.9. */
public final class LegacyCapes {
	private static Identifier custom;
	private static long customStamp;

	private LegacyCapes() {
	}

	/** The cape texture to show on your player, or null for none. */
	public static Identifier current() {
		AuroraCore core = AuroraCore.get();
		if (core == null) return null;
		String id = core.activeCape();
		if (id == null) return null;
		if (!"custom".equals(id)) return new Identifier("aurora", "textures/cape/" + id + ".png");
		if (custom == null || core.customCapeFile.lastModified() != customStamp) {
			customStamp = core.customCapeFile.lastModified();
			try {
				BufferedImage img = ImageIO.read(core.customCapeFile);
				if (img == null) return null;
				custom = MinecraftClient.getInstance().getTextureManager()
						.registerDynamicTexture("aurora_cape_" + customStamp, new NativeImageBackedTexture(img));
			} catch (Exception e) {
				System.err.println("[Aurora] Couldn't load your cape image: " + e);
				return null;
			}
		}
		return custom;
	}
}

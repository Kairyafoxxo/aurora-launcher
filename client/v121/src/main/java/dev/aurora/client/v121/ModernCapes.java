package dev.aurora.client.v121;

import com.mojang.blaze3d.platform.NativeImage;
import dev.aurora.client.common.AuroraCore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Loads Aurora's cape textures (bundled or your own image) for the local player. */
public final class ModernCapes {
	private static final Map<String, ClientAsset.Texture> LOADED = new HashMap<>();
	private static long customStamp;

	private ModernCapes() {
	}

	/** The cape texture to show on your player, or null for none. */
	public static ClientAsset.Texture current() {
		AuroraCore core = AuroraCore.get();
		if (core == null) return null;
		String id = core.activeCape();
		if (id == null) return null;
		if ("custom".equals(id) && core.customCapeFile.lastModified() != customStamp) {
			LOADED.remove("custom");
			customStamp = core.customCapeFile.lastModified();
		}
		ClientAsset.Texture t = LOADED.get(id);
		if (t == null && !LOADED.containsKey(id)) {
			t = load(id, core.customCapeFile);
			LOADED.put(id, t);
		}
		return t;
	}

	private static ClientAsset.Texture load(String id, File custom) {
		try (InputStream in = "custom".equals(id)
				? new FileInputStream(custom)
				: ModernCapes.class.getResourceAsStream("/assets/aurora/textures/cape/" + id + ".png")) {
			if (in == null) return null;
			NativeImage image = NativeImage.read(in);
			String name = "Aurora cape " + id;
			Identifier tid = Identifier.fromNamespaceAndPath("aurora", "cape/" + id);
			TextureManager textures = Minecraft.getInstance().getTextureManager();
			if ("custom".equals(id)) textures.release(tid); // replaced image

			textures.register(tid, new net.minecraft.client.renderer.texture.DynamicTexture(() -> name, image));
			return new ClientAsset.ResourceTexture(tid, null);
		} catch (Exception e) {
			System.err.println("[Aurora] Couldn't load cape " + id + ": " + e);
			return null;
		}
	}

	/** True if this profile id is the signed-in player. */
	public static boolean isLocal(java.util.UUID id) {
		Minecraft mc = Minecraft.getInstance();
		return id != null && mc.getUser() != null && id.equals(mc.getUser().getProfileId());
	}
}

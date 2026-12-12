package dev.aurora.client.legacy;

import dev.aurora.client.common.GameState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.item.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** HUD data from Minecraft 1.8.9. */
final class LegacyState implements GameState {
	private static MinecraftClient mc() {
		return MinecraftClient.getInstance();
	}

	private static ClientPlayerEntity player() {
		return mc().player;
	}

	public boolean inWorld() { return mc().player != null && mc().world != null; }
	public double x() { return player().x; }
	public double y() { return player().y; }
	public double z() { return player().z; }
	public float yaw() { return player().yaw; }

	public List<ArmorPiece> armor() {
		List<ArmorPiece> out = new ArrayList<ArmorPiece>();
		ItemStack[] armor = player().inventory.armor;
		for (int i = armor.length - 1; i >= 0; i--) { // helmet is the last slot
			ItemStack s = armor[i];
			if (s == null) continue;
			boolean dmg = s.isDamageable();
			out.add(new ArmorPiece(s.getCustomName(), dmg ? s.getDamage() : 0, dmg ? s.getMaxDamage() : 0));
		}
		return out;
	}

	public List<Effect> effects() {
		List<Effect> out = new ArrayList<Effect>();
		Collection<?> effects = player().getStatusEffectInstances();
		for (Object o : effects) {
			StatusEffectInstance e = (StatusEffectInstance) o;
			out.add(new Effect(I18n.translate(e.getTranslationKey()), e.getAmplifier(), e.getDuration()));
		}
		return out;
	}

	public boolean forwardDown() { return mc().options.forwardKey.isPressed(); }
	public boolean backDown() { return mc().options.backKey.isPressed(); }
	public boolean leftDown() { return mc().options.leftKey.isPressed(); }
	public boolean rightDown() { return mc().options.rightKey.isPressed(); }
	public boolean jumpDown() { return mc().options.jumpKey.isPressed(); }
	public boolean attackDown() { return mc().options.attackKey.isPressed(); }
	public boolean useDown() { return mc().options.useKey.isPressed(); }
	public boolean sprinting() { return player().isSprinting(); }
	public String minecraftVersion() { return "1.8.9"; }
}

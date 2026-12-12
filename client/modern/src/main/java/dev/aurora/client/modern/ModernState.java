package dev.aurora.client.modern;

import dev.aurora.client.common.GameState;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** HUD data from Minecraft 26.4. */
final class ModernState implements GameState {
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private final String version = FabricLoader.getInstance().getModContainer("minecraft")
			.map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("26.4");

	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	private static LocalPlayer player() {
		return mc().player;
	}

	@Override public boolean inWorld() { return mc().player != null && mc().level != null; }
	@Override public double x() { return player().getX(); }
	@Override public double y() { return player().getY(); }
	@Override public double z() { return player().getZ(); }
	@Override public float yaw() { return player().getYRot(); }

	@Override
	public List<ArmorPiece> armor() {
		List<ArmorPiece> out = new ArrayList<>();
		for (EquipmentSlot slot : ARMOR) {
			ItemStack s = player().getItemBySlot(slot);
			if (s.isEmpty()) continue;
			boolean dmg = s.isDamageableItem();
			out.add(new ArmorPiece(s.getHoverName().getString(), dmg ? s.getDamageValue() : 0, dmg ? s.getMaxDamage() : 0));
		}
		return out;
	}

	@Override
	public List<Effect> effects() {
		List<Effect> out = new ArrayList<>();
		for (MobEffectInstance e : player().getActiveEffects()) {
			out.add(new Effect(e.getEffect().value().getDisplayName().getString(), e.getAmplifier(),
					e.isInfiniteDuration() ? -1 : e.getDuration()));
		}
		return out;
	}

	@Override public boolean forwardDown() { return mc().options.keyUp.isDown(); }
	@Override public boolean backDown() { return mc().options.keyDown.isDown(); }
	@Override public boolean leftDown() { return mc().options.keyLeft.isDown(); }
	@Override public boolean rightDown() { return mc().options.keyRight.isDown(); }
	@Override public boolean jumpDown() { return mc().options.keyJump.isDown(); }
	@Override public boolean attackDown() { return mc().options.keyAttack.isDown(); }
	@Override public boolean useDown() { return mc().options.keyUse.isDown(); }
	@Override public boolean sprinting() { return player().isSprinting(); }
	@Override public String minecraftVersion() { return version; }
}

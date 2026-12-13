package dev.aurora.client.legacy;

import dev.aurora.client.common.GameState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.resource.language.I18n;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.block.BlockState;
import net.minecraft.block.material.MaterialColor;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.util.math.BlockPos;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.world.biome.Biome;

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
			out.add(new ArmorPiece(s.getCustomName(), dmg ? s.getDamage() : 0, dmg ? s.getMaxDamage() : 0, s));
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

	public String worldKey() {
		MinecraftClient mc = mc();
		if (mc.isIntegratedServerRunning() && mc.getServer() != null) return "sp:" + mc.getServer().getLevelName();
		ServerInfo server = mc.getCurrentServerEntry();
		return server != null ? "mp:" + server.address : "unknown";
	}

	public String dimension() { return String.valueOf(player().dimension); }

	public boolean firstPerson() { return mc().options.perspective == 0; }

	public int topY(int x, int z) {
		if (mc().world == null || mc().world.getChunk(x >> 4, z >> 4).isEmpty()) return Integer.MIN_VALUE;
		return mc().world.getTopPosition(new BlockPos(x, 0, z)).getY() - 1;
	}

	public int mapColor(int x, int y, int z) {
		if (mc().world == null) return 0;
		BlockState state = mc().world.getBlockState(new BlockPos(x, y, z));
		MaterialColor color = state.getBlock().getMaterialColor(state);
		return color == null ? 0 : color.color;
	}

	// ---------- HUD and PvP pack ----------

	/** Set by the attack mixin. */
	static LivingEntity lastTarget;
	static long lastTargetAt;

	public int ping() {
		if (mc().isIntegratedServerRunning() || mc().getNetworkHandler() == null) return -1;
		PlayerListEntry e = mc().getNetworkHandler().getPlayerListEntry(player().getUuid());
		return e == null ? -1 : e.getLatency();
	}

	public String biome() {
		Biome b = mc().world.getBiome(player().getBlockPos());
		return b == null ? null : b.name;
	}

	public long dayTime() {
		return mc().world.getTimeOfDay();
	}

	public String serverAddress() {
		if (mc().isIntegratedServerRunning()) return null;
		ServerInfo server = mc().getCurrentServerEntry();
		return server != null ? server.address : null;
	}

	public ItemCount held() {
		ItemStack h = player().getMainHandStack();
		if (h == null) return null;
		return new ItemCount(h, h.getCustomName(), count(h.getItem()));
	}

	public ItemCount arrows() {
		return new ItemCount(new ItemStack(Items.ARROW), "Arrows", count(Items.ARROW));
	}

	public ItemCount potions() {
		return new ItemCount(new ItemStack(Items.POTION), "Potions", count(Items.POTION));
	}

	private int count(Item item) {
		int n = 0;
		for (ItemStack s : player().inventory.main) if (s != null && s.getItem() == item) n += s.count;
		return n;
	}

	public float health() { return player().getHealth(); }
	public float maxHealth() { return player().getMaxHealth(); }
	public float absorption() { return player().getAbsorption(); }
	public boolean dead() { return player().getHealth() <= 0f; }
	public int hurtTime() { return player().hurtTime; }

	public Target target() {
		LivingEntity t = lastTarget;
		if (t == null || t.removed || !t.isAlive() || System.currentTimeMillis() - lastTargetAt > 10000L) return null;
		double d = player().distanceTo(t);
		if (d > 24) return null;
		return new Target(t.getName().asUnformattedString(), t.getHealth(), t.getMaxHealth(), d);
	}
}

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

	// ---------- minimap and world map ----------

	private static final int GRASS = 0x7FB238, FOLIAGE = 0x007C00, WATER = 0x4040FF;

	@Override
	public int blockColor(int x, int y, int z) {
		if (mc().world == null) return 0;
		for (int i = 0; i < 6; i++) {
			BlockPos pos = new BlockPos(x, y - i, z);
			if (mc().world.isAir(pos)) return 0;
			BlockState state = mc().world.getBlockState(pos);
			MaterialColor color = state.getBlock().getMaterialColor(state);
			if (color == null || color.color == 0) continue; // glass and other see-through blocks
			if (color.color == GRASS) return dim(net.minecraft.client.color.world.BiomeColors.getGrassColor(mc().world, pos), 0.9f);
			if (color.color == FOLIAGE) return dim(net.minecraft.client.color.world.BiomeColors.getFoliageColor(mc().world, pos), 0.82f);
			if (color.color == WATER) return dim(net.minecraft.client.color.world.BiomeColors.getWaterColor(mc().world, pos), 0.95f);
			return color.color;
		}
		return 0;
	}

	private static int dim(int rgb, float f) {
		int r = Math.round(((rgb >> 16) & 255) * f), g = Math.round(((rgb >> 8) & 255) * f), b = Math.round((rgb & 255) * f);
		return (r << 16) | (g << 8) | b;
	}

	@Override
	public boolean isWater(int x, int y, int z) {
		return mapColor(x, y, z) == WATER;
	}

	@Override
	public boolean isAir(int x, int y, int z) {
		return mc().world == null || mc().world.isAir(new BlockPos(x, y, z));
	}

	@Override
	public boolean chunkLoaded(int chunkX, int chunkZ) {
		return mc().world != null && !mc().world.getChunk(chunkX, chunkZ).isEmpty();
	}

	@Override
	public boolean hasCeiling() {
		return mc().world != null && mc().world.dimension.getType() == -1; // the Nether
	}

	@Override
	public java.io.File singleplayerWorldDir() {
		if (!mc().isIntegratedServerRunning() || mc().getServer() == null) return null;
		java.io.File saves = new java.io.File(net.fabricmc.loader.api.FabricLoader.getInstance().getGameDir().toFile(), "saves");
		return new java.io.File(saves, mc().getServer().getLevelName());
	}

	@Override
	public List<dev.aurora.client.common.map.MapEntity> mapEntities(double range) {
		List<dev.aurora.client.common.map.MapEntity> out = new ArrayList<dev.aurora.client.common.map.MapEntity>();
		if (mc().world == null || player() == null) return out;
		ClientPlayerEntity me = player();
		double r2 = range * range;
		for (Object o : new ArrayList<Object>(mc().world.loadedEntities)) {
			if (o == me || !(o instanceof LivingEntity) || o instanceof net.minecraft.entity.decoration.ArmorStandEntity) continue;
			LivingEntity e = (LivingEntity) o;
			if (e.isInvisible() || !e.isAlive()) continue;
			double dx = e.x - me.x, dz = e.z - me.z;
			if (dx * dx + dz * dz > r2) continue;
			int kind;
			Object skin = null;
			String type;
			if (e instanceof net.minecraft.client.network.AbstractClientPlayerEntity) {
				kind = dev.aurora.client.common.map.MapEntity.PLAYER;
				skin = ((net.minecraft.client.network.AbstractClientPlayerEntity) e).getSkinId();
				type = "Player";
			} else {
				kind = e instanceof net.minecraft.entity.mob.Monster ? dev.aurora.client.common.map.MapEntity.HOSTILE
						: dev.aurora.client.common.map.MapEntity.PASSIVE;
				type = net.minecraft.entity.EntityType.getEntityName(e);
			}
			out.add(new dev.aurora.client.common.map.MapEntity(kind, type, e.getName().asUnformattedString(), e.x, e.y, e.z, skin));
		}
		return out;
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

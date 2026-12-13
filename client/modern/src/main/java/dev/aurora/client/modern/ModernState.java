package dev.aurora.client.modern;

import dev.aurora.client.common.GameState;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.network.chat.Component;
import net.minecraft.client.multiplayer.PlayerInfo;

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
			out.add(new ArmorPiece(s.getHoverName().getString(), dmg ? s.getDamageValue() : 0, dmg ? s.getMaxDamage() : 0, s));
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

	@Override
	public String worldKey() {
		Minecraft mc = mc();
		if (mc.getSingleplayerServer() != null) {
			var data = mc.getSingleplayerServer().getWorldPath(LevelResource.DATA);
			var world = data.getParent() != null ? data.getParent() : data;
			return "sp:" + world.getFileName();
		}
		ServerData server = mc.getCurrentServer();
		return server != null ? "mp:" + server.ip : "unknown";
	}

	@Override
	public String dimension() {
		return mc().level.dimension().identifier().toString();
	}

	@Override
	public boolean firstPerson() {
		return mc().options.getCameraType() == CameraType.FIRST_PERSON;
	}

	@Override
	public int topY(int x, int z) {
		var level = mc().level;
		if (level == null || !level.hasChunk(x >> 4, z >> 4)) return Integer.MIN_VALUE;
		return level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
	}

	@Override
	public int mapColor(int x, int y, int z) {
		var level = mc().level;
		if (level == null) return 0;
		return level.getBlockState(new BlockPos(x, y, z)).getBlock().defaultMapColor().col;
	}

	// ---------- minimap and world map ----------

	@Override
	public int blockColor(int x, int y, int z) {
		var level = mc().level;
		if (level == null) return 0;
		// See-through blocks (glass, barriers) have no map color: show what's under them.
		for (int i = 0; i < 6; i++) {
			BlockPos pos = new BlockPos(x, y - i, z);
			var st = level.getBlockState(pos);
			if (st.isAir()) return 0;
			net.minecraft.world.level.material.MapColor mc = st.getMapColor(level, pos);
			if (mc == net.minecraft.world.level.material.MapColor.NONE) continue;
			// Biome tints, like the game draws them (a touch darker to sit with the other colors).
			if (mc == net.minecraft.world.level.material.MapColor.GRASS)
				return dim(net.minecraft.client.renderer.BiomeColors.getAverageGrassColor(level, pos), 0.9f);
			if (mc == net.minecraft.world.level.material.MapColor.PLANT)
				return dim(net.minecraft.client.renderer.BiomeColors.getAverageFoliageColor(level, pos), 0.82f);
			if (mc == net.minecraft.world.level.material.MapColor.WATER)
				return dim(net.minecraft.client.renderer.BiomeColors.getAverageWaterColor(level, pos), 0.95f);
			return mc.col;
		}
		return 0;
	}

	private static int dim(int rgb, float f) {
		int r = Math.round(((rgb >> 16) & 255) * f), g = Math.round(((rgb >> 8) & 255) * f), b = Math.round((rgb & 255) * f);
		return (r << 16) | (g << 8) | b;
	}

	@Override
	public boolean isWater(int x, int y, int z) {
		var level = mc().level;
		return level != null && level.getBlockState(new BlockPos(x, y, z)).getFluidState().is(net.minecraft.tags.FluidTags.WATER);
	}

	@Override
	public boolean isAir(int x, int y, int z) {
		var level = mc().level;
		return level == null || level.getBlockState(new BlockPos(x, y, z)).isAir();
	}

	@Override
	public boolean chunkLoaded(int chunkX, int chunkZ) {
		var level = mc().level;
		return level != null && level.hasChunk(chunkX, chunkZ);
	}

	@Override
	public boolean hasCeiling() {
		var level = mc().level;
		return level != null && level.dimensionType().hasCeiling();
	}

	@Override
	public java.io.File singleplayerWorldDir() {
		var server = mc().getSingleplayerServer();
		if (server == null) return null;
		return server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().toFile();
	}

	@Override
	public List<dev.aurora.client.common.map.MapEntity> mapEntities(double range) {
		List<dev.aurora.client.common.map.MapEntity> out = new ArrayList<>();
		var level = mc().level;
		LocalPlayer me = player();
		if (level == null || me == null) return out;
		double r2 = range * range;
		for (net.minecraft.world.entity.Entity e : level.entitiesForRendering()) {
			if (e == me || !(e instanceof LivingEntity living) || e instanceof net.minecraft.world.entity.decoration.ArmorStand) continue;
			if (e.isInvisible() || !living.isAlive()) continue;
			double dx = e.getX() - me.getX(), dz = e.getZ() - me.getZ();
			if (dx * dx + dz * dz > r2) continue;
			int kind;
			Object skin = null;
			if (e instanceof net.minecraft.client.player.AbstractClientPlayer p) {
				kind = dev.aurora.client.common.map.MapEntity.PLAYER;
				skin = p.getSkin().body().texturePath();
			} else {
				kind = e.getType().getCategory() == net.minecraft.world.entity.MobCategory.MONSTER
						? dev.aurora.client.common.map.MapEntity.HOSTILE : dev.aurora.client.common.map.MapEntity.PASSIVE;
			}
			String type = net.minecraft.world.entity.EntityType.getKey(e.getType()).toString();
			out.add(new dev.aurora.client.common.map.MapEntity(kind, type, e.getName().getString(), e.getX(), e.getY(), e.getZ(), skin));
		}
		return out;
	}

	// ---------- HUD and PvP pack ----------

	/** Set by the attack hook in {@link AuroraClientMod}. */
	static LivingEntity lastTarget;
	static long lastTargetAt;

	@Override
	public int ping() {
		var conn = mc().getConnection();
		if (conn == null || mc().getSingleplayerServer() != null) return -1;
		PlayerInfo info = conn.getPlayerInfo(player().getUUID());
		return info == null ? -1 : info.getLatency();
	}

	@Override
	public String biome() {
		var key = mc().level.getBiome(player().blockPosition()).unwrapKey();
		if (key.isEmpty()) return null;
		var id = key.get().identifier();
		return Component.translatable("biome." + id.getNamespace() + "." + id.getPath()).getString();
	}

	@Override
	public long dayTime() {
		return mc().level.getDefaultClockTime();
	}

	@Override
	public String serverAddress() {
		if (mc().getSingleplayerServer() != null) return null;
		ServerData server = mc().getCurrentServer();
		return server != null ? server.ip : null;
	}

	@Override
	public ItemCount held() {
		ItemStack h = player().getMainHandItem();
		if (h.isEmpty()) return null;
		final Item item = h.getItem();
		return new ItemCount(h, h.getHoverName().getString(), count(s -> s.is(item)));
	}

	@Override
	public ItemCount arrows() {
		int n = count(s -> s.is(Items.ARROW) || s.is(Items.SPECTRAL_ARROW) || s.is(Items.TIPPED_ARROW));
		return new ItemCount(new ItemStack(Items.ARROW), "Arrows", n);
	}

	@Override
	public ItemCount potions() {
		int n = count(s -> s.is(Items.POTION) || s.is(Items.SPLASH_POTION) || s.is(Items.LINGERING_POTION));
		return new ItemCount(new ItemStack(Items.SPLASH_POTION), "Potions", n);
	}

	private int count(java.util.function.Predicate<ItemStack> match) {
		Inventory inv = player().getInventory();
		int n = 0;
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty() && match.test(s)) n += s.getCount();
		}
		return n;
	}

	@Override public float health() { return player().getHealth(); }
	@Override public float maxHealth() { return player().getMaxHealth(); }
	@Override public float absorption() { return player().getAbsorptionAmount(); }
	@Override public boolean dead() { return player().isDeadOrDying(); }
	@Override public int hurtTime() { return player().hurtTime; }

	@Override
	public Target target() {
		LivingEntity t = lastTarget;
		if (t == null || t.isRemoved() || !t.isAlive() || System.currentTimeMillis() - lastTargetAt > 10_000L) return null;
		double d = player().distanceTo(t);
		if (d > 24) return null;
		return new Target(t.getName().getString(), t.getHealth(), t.getMaxHealth(), d);
	}
}

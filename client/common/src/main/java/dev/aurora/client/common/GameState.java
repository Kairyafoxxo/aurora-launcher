package dev.aurora.client.common;

import java.util.List;

/** What the HUD needs to know about the game. Implemented once per Minecraft version. */
public interface GameState {
	boolean inWorld();

	double x();

	double y();

	double z();

	/** Player yaw in degrees, Minecraft convention (0 = south). */
	float yaw();

	/** Armor, helmet first. Empty slots are skipped. */
	List<ArmorPiece> armor();

	List<Effect> effects();

	boolean forwardDown();

	boolean backDown();

	boolean leftDown();

	boolean rightDown();

	boolean jumpDown();

	boolean attackDown();

	boolean useDown();

	boolean sprinting();

	String minecraftVersion();

	/** Identifies the world for waypoints: server address or singleplayer world. */
	String worldKey();

	/** The current dimension's id, e.g. "minecraft:overworld" or "0". */
	String dimension();

	/** True in first-person view (the crosshair only shows then). */
	boolean firstPerson();

	/** Y of the highest block at this column, or Integer.MIN_VALUE if the chunk isn't loaded. */
	int topY(int x, int z);

	/** Map color (0xRRGGBB) of the block at this position; 0 for air or unknown. */
	int mapColor(int x, int y, int z);

	// ---------- minimap and world map ----------

	/** Map color with the biome's grass, leaf and water tint where the version can; 0 for air. */
	default int blockColor(int x, int y, int z) {
		return mapColor(x, y, z);
	}

	/** True for water (and waterlogged plants like seagrass). */
	boolean isWater(int x, int y, int z);

	boolean isAir(int x, int y, int z);

	boolean chunkLoaded(int chunkX, int chunkZ);

	/** True in dimensions with a roof, like the Nether (the map shows the floor below the player). */
	boolean hasCeiling();

	/** The singleplayer world's save folder, or null on a server. */
	java.io.File singleplayerWorldDir();

	/** Players and mobs within {@code range} blocks, not counting yourself. */
	List<dev.aurora.client.common.map.MapEntity> mapEntities(double range);

	/** Round trip to the server in milliseconds, or -1 when unknown (singleplayer). */
	int ping();

	/** The biome at the player's feet, e.g. "Plains"; null when unknown. */
	String biome();

	/** The world clock in ticks (0 = sunrise, 24000 per day), or -1 when unknown. */
	long dayTime();

	/** The server's address, or null in singleplayer. */
	String serverAddress();

	/** The held item and how many of it are in the whole inventory; null for an empty hand. */
	ItemCount held();

	/** Arrows in the inventory (count may be 0). */
	ItemCount arrows();

	/** Potions (drinkable and splash) in the inventory (count may be 0). */
	ItemCount potions();

	float health();

	float maxHealth();

	float absorption();

	boolean dead();

	/** Ticks left of the red damage flash; above 0 right after taking damage. */
	int hurtTime();

	/** The last living thing you hit, while it's alive and nearby; null otherwise. */
	Target target();

	final class ItemCount {
		public final Object stack;
		public final String name;
		public final int count;

		public ItemCount(Object stack, String name, int count) {
			this.stack = stack;
			this.name = name;
			this.count = count;
		}
	}

	final class Target {
		public final String name;
		public final float health;
		public final float maxHealth;
		public final double distance;

		public Target(String name, float health, float maxHealth, double distance) {
			this.name = name;
			this.health = health;
			this.maxHealth = maxHealth;
			this.distance = distance;
		}
	}

	final class ArmorPiece {
		public final String name;
		public final int damage;
		public final int maxDamage;
		/** The version's item stack, for drawing its icon (may be null). */
		public final Object stack;

		public ArmorPiece(String name, int damage, int maxDamage) {
			this(name, damage, maxDamage, null);
		}

		public ArmorPiece(String name, int damage, int maxDamage, Object stack) {
			this.name = name;
			this.damage = damage;
			this.maxDamage = maxDamage;
			this.stack = stack;
		}

		public boolean damageable() {
			return maxDamage > 0;
		}

		public int remaining() {
			return Math.max(0, maxDamage - damage);
		}
	}

	final class Effect {
		public final String name;
		public final int amplifier;
		/** In ticks; negative means infinite. */
		public final int durationTicks;

		public Effect(String name, int amplifier, int durationTicks) {
			this.name = name;
			this.amplifier = amplifier;
			this.durationTicks = durationTicks;
		}
	}
}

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

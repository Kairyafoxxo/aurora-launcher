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

	final class ArmorPiece {
		public final String name;
		public final int damage;
		public final int maxDamage;

		public ArmorPiece(String name, int damage, int maxDamage) {
			this.name = name;
			this.damage = damage;
			this.maxDamage = maxDamage;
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

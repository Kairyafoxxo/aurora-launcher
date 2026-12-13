package dev.aurora.client.common;

/** Combo counter and reach display, fed by the version's attack hook. */
public final class Combat {
	/** A combo ends after this long without landing a hit. */
	private static final long COMBO_TIMEOUT_MS = 2500;
	private static final long REACH_SHOW_MS = 3000;

	private int combo;
	private long lastHitAt;
	private double reach = -1;
	private long reachAt;
	private int lastHurtTime;

	/**
	 * Call when the player attacks a living thing.
	 * @param reach  distance from your eyes to where the attack landed, or -1 if unknown
	 * @param landed true if the target could take damage (not still flashing from a hit)
	 */
	public void onAttack(double reach, boolean landed) {
		long now = System.currentTimeMillis();
		if (reach >= 0) {
			this.reach = reach;
			reachAt = now;
		}
		if (landed) {
			combo++;
			lastHitAt = now;
		}
	}

	/** Call every tick: getting hit or waiting too long ends the combo. */
	public void tick(GameState s) {
		int hurt = s.inWorld() ? s.hurtTime() : 0;
		if (hurt > lastHurtTime) combo = 0;
		lastHurtTime = hurt;
		if (System.currentTimeMillis() - lastHitAt > COMBO_TIMEOUT_MS) combo = 0;
	}

	public int combo() {
		return combo;
	}

	/** The last attack's reach, or -1 once it's a few seconds old. */
	public double reach() {
		return System.currentTimeMillis() - reachAt < REACH_SHOW_MS ? reach : -1;
	}
}

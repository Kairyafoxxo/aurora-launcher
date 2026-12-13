package dev.aurora.client.legacy;

import net.minecraft.entity.LivingEntity;

/** Lets the attack mixin record the target for the target HUD. */
public final class LegacyTargets {
	private LegacyTargets() {
	}

	public static void hit(LivingEntity target) {
		LegacyState.lastTarget = target;
		LegacyState.lastTargetAt = System.currentTimeMillis();
	}
}

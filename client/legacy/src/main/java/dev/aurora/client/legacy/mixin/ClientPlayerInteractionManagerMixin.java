package dev.aurora.client.legacy.mixin;

import dev.aurora.client.common.AuroraCore;
import dev.aurora.client.legacy.LegacyTargets;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.client.particle.ParticleType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Combo, reach, target HUD and hit particles: runs when you attack something. */
@Mixin(ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
	@Inject(method = "attackEntity", at = @At("HEAD"))
	private void aurora$attack(PlayerEntity player, Entity target, CallbackInfo ci) {
		AuroraCore core = AuroraCore.get();
		MinecraftClient mc = MinecraftClient.getInstance();
		if (core == null || player != mc.player || !(target instanceof LivingEntity)) return;
		LivingEntity living = (LivingEntity) target;
		double reach = -1;
		if (mc.result != null && mc.result.pos != null) {
			Vec3d eyes = player.getCameraPosVec(1.0F);
			reach = eyes.distanceTo(mc.result.pos);
		}
		core.combat.onAttack(reach, living.hurtTime == 0);
		LegacyTargets.hit(living);
		if (core.config.pvp.hitParticles) mc.particleManager.addEmitter(target, ParticleType.CRIT);
	}
}

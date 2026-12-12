package dev.aurora.client.legacy.mixin;

import dev.aurora.client.legacy.LegacyCapes;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.util.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts your chosen Aurora cape on your own player (nobody else sees it). */
@Mixin(AbstractClientPlayerEntity.class)
public abstract class AbstractClientPlayerEntityMixin {
	private boolean aurora$isLocal() {
		return (Object) this == MinecraftClient.getInstance().player;
	}

	@Inject(method = "getCapeId", at = @At("RETURN"), cancellable = true)
	private void aurora$cape(CallbackInfoReturnable<Identifier> cir) {
		if (!aurora$isLocal()) return;
		Identifier cape = LegacyCapes.current();
		if (cape != null) cir.setReturnValue(cape);
	}

	// The cape layer only draws for players whose skin has loaded; allow it for our cape.
	@Inject(method = "hasSkinTexture", at = @At("RETURN"), cancellable = true)
	private void aurora$hasSkin(CallbackInfoReturnable<Boolean> cir) {
		if (aurora$isLocal() && LegacyCapes.current() != null) cir.setReturnValue(true);
	}
}

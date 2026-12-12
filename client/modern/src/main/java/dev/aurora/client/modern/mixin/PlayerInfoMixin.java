package dev.aurora.client.modern.mixin;

import com.mojang.authlib.GameProfile;
import dev.aurora.client.modern.ModernCapes;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Puts your chosen Aurora cape on your own player (nobody else sees it). */
@Mixin(PlayerInfo.class)
public abstract class PlayerInfoMixin {
	@Shadow @Final private GameProfile profile;

	@Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
	private void aurora$cape(CallbackInfoReturnable<PlayerSkin> cir) {
		PlayerSkin original = cir.getReturnValue();
		if (original == null || profile == null || !ModernCapes.isLocal(profile.getId())) return;
		ClientAsset.Texture cape = ModernCapes.current();
		if (cape == null) return;
		cir.setReturnValue(new PlayerSkin(original.body(), cape, original.elytra(), original.model(), original.secure()));
	}
}

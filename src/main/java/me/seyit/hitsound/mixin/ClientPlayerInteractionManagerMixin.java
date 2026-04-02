package me.seyit.hitsound.mixin;

import me.seyit.hitsound.manager.HitSoundManager;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.network.ClientPlayerInteractionManager.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attackEntity", at = @At("TAIL"))
    private void hitsound$markPlayerHit(PlayerEntity player, Entity target, CallbackInfo callbackInfo) {
        if (target instanceof PlayerEntity targetPlayer && player != targetPlayer) {
            HitSoundManager.handleOutgoingPlayerHit(targetPlayer);
        }
    }
}

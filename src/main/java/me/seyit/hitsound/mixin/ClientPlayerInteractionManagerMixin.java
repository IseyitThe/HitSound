package me.seyit.hitsound.mixin;

import me.seyit.hitsound.manager.HitSoundManager;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(net.minecraft.client.multiplayer.MultiPlayerGameMode.class)
public abstract class ClientPlayerInteractionManagerMixin {
    @Inject(method = "attack", at = @At("TAIL"))
    private void hitsound$markPlayerHit(Player player, Entity target, CallbackInfo callbackInfo) {
        if (target instanceof Player targetPlayer && player != targetPlayer) {
            HitSoundManager.handleOutgoingPlayerHit(targetPlayer);
        }
    }
}

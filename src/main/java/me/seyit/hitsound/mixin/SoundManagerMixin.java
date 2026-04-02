package me.seyit.hitsound.mixin;

import me.seyit.hitsound.manager.HitSoundManager;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SoundManager.class)
public abstract class SoundManagerMixin {
    @Inject(method = "play(Lnet/minecraft/client/sound/SoundInstance;)V", at = @At("HEAD"), cancellable = true)
    private void hitsound$suppressVanillaSound(SoundInstance sound, CallbackInfo ci) {
        if (HitSoundManager.shouldSuppressVanillaSound(sound)) {
            ci.cancel();
        }
    }
}

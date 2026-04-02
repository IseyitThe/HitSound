package me.seyit.hitsound.audio;

import me.seyit.hitsound.HitSound;
import net.minecraft.client.sound.AbstractSoundInstance;
import net.minecraft.client.sound.AudioStream;
import net.minecraft.client.sound.SoundInstance;
import net.minecraft.client.sound.SoundLoader;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Identifier;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

public final class ExternalHitSoundInstance extends AbstractSoundInstance {
    private static final Identifier SOUND_ID = Identifier.of(HitSound.MOD_ID, "external");
    private final Path path;

    public static boolean canPlay(Path path) {
        return !UnsupportedSoundCache.isBlocked(path);
    }

    public ExternalHitSoundInstance(Path path, double x, double y, double z, float volume, float pitch) {
        super(SOUND_ID, SoundCategory.PLAYERS, SoundInstance.createRandom());
        this.path = path;
        this.volume = volume;
        this.pitch = pitch;
        this.x = x;
        this.y = y;
        this.z = z;
        this.attenuationType = AttenuationType.LINEAR;
    }

    @Override
    public CompletableFuture<AudioStream> getAudioStream(SoundLoader loader, Identifier id, boolean repeatInstantly) {
        try {
            FileAudioStream stream = new FileAudioStream(path);
            UnsupportedSoundCache.clear(path);
            return CompletableFuture.completedFuture(stream);
        } catch (IOException exception) {
            if (UnsupportedSoundCache.mark(path)) {
                HitSound.LOGGER.error("Failed to open selected hit sound {}", path, exception);
            }

            return CompletableFuture.failedFuture(exception);
        }
    }
}

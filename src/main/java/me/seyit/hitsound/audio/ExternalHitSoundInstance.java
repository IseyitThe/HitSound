package me.seyit.hitsound.audio;

import me.seyit.hitsound.HitSound;
import net.minecraft.util.Util;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.FloatControl;
import javax.sound.sampled.LineUnavailableException;
import javax.sound.sampled.SourceDataLine;

public final class ExternalHitSoundInstance {
    private static final int BUFFER_SIZE = 8192;

    public static boolean canPlay(Path path) {
        return !UnsupportedSoundCache.isBlocked(path);
    }

    public static void play(Path path, float volume, float pitch) {
        CompletableFuture.runAsync(() -> playInternal(path, volume, pitch), Util.ioPool());
    }

    private static void playInternal(Path path, float volume, float pitch) {
        SourceDataLine line = null;

        try (FileAudioStream stream = new FileAudioStream(path)) {
            UnsupportedSoundCache.clear(path);
            AudioFormat sourceFormat = stream.getFormat();
            AudioFormat playbackFormat = createPlaybackFormat(sourceFormat, pitch);
            line = openLine(playbackFormat, sourceFormat);
            applyVolume(line, volume);
            line.start();

            while (true) {
                ByteBuffer buffer = stream.read(BUFFER_SIZE);

                if (!buffer.hasRemaining()) {
                    break;
                }

                byte[] bytes = new byte[buffer.remaining()];
                buffer.get(bytes);
                line.write(bytes, 0, bytes.length);
            }

            line.drain();
        } catch (IOException | LineUnavailableException exception) {
            if (UnsupportedSoundCache.mark(path)) {
                HitSound.LOGGER.error("Failed to play selected hit sound {}", path, exception);
            }
        } finally {
            if (line != null) {
                line.stop();
                line.close();
            }
        }
    }

    private static AudioFormat createPlaybackFormat(AudioFormat sourceFormat, float pitch) {
        float safePitch = Float.isFinite(pitch) ? Math.max(0.1F, pitch) : 1.0F;
        float sampleRate = Math.max(1.0F, sourceFormat.getSampleRate() * safePitch);
        float frameRate = sourceFormat.getFrameRate() > 0.0F ? sourceFormat.getFrameRate() * safePitch : sampleRate;
        return new AudioFormat(sourceFormat.getEncoding(), sampleRate, sourceFormat.getSampleSizeInBits(), sourceFormat.getChannels(), sourceFormat.getFrameSize(), frameRate, sourceFormat.isBigEndian());
    }

    private static SourceDataLine openLine(AudioFormat preferredFormat, AudioFormat fallbackFormat) throws LineUnavailableException {
        LineUnavailableException failure = null;

        for (AudioFormat format : new AudioFormat[]{preferredFormat, fallbackFormat}) {
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);

            if (!AudioSystem.isLineSupported(info)) {
                continue;
            }

            try {
                SourceDataLine line = (SourceDataLine) AudioSystem.getLine(info);
                line.open(format);
                return line;
            } catch (LineUnavailableException exception) {
                failure = exception;
            }
        }

        if (failure != null) {
            throw failure;
        }

        throw new LineUnavailableException("No supported audio output line was found");
    }

    private static void applyVolume(SourceDataLine line, float volume) {
        float safeVolume = Float.isFinite(volume) ? Math.max(0.0F, volume) : 1.0F;

        if (line.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
            FloatControl control = (FloatControl) line.getControl(FloatControl.Type.MASTER_GAIN);
            float gain = safeVolume <= 0.0F ? control.getMinimum() : (float) (20.0D * Math.log10(safeVolume));
            control.setValue(Math.max(control.getMinimum(), Math.min(control.getMaximum(), gain)));
            return;
        }

        if (line.isControlSupported(FloatControl.Type.VOLUME)) {
            FloatControl control = (FloatControl) line.getControl(FloatControl.Type.VOLUME);
            control.setValue(Math.max(control.getMinimum(), Math.min(control.getMaximum(), safeVolume)));
        }
    }
}

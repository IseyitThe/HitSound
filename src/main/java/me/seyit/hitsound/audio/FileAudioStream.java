package me.seyit.hitsound.audio;

import net.minecraft.client.sound.AudioStream;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Path;

public final class FileAudioStream implements AudioStream {
    private final AudioInputStream sourceStream;
    private final AudioInputStream decodedStream;
    private final AudioFormat format;
    private final int frameSize;
    private final byte[] pcmData;
    private int pcmOffset;

    public FileAudioStream(Path path) throws IOException {
        AudioInputStream openedSourceStream = null;
        AudioInputStream openedDecodedStream = null;
        AudioFormat resolvedFormat;
        int resolvedFrameSize;
        byte[] resolvedPcmData = null;

        try {
            openedSourceStream = AudioSystem.getAudioInputStream(path.toFile());
            AudioFormat sourceFormat = openedSourceStream.getFormat();
            int channels = Math.max(1, Math.min(sourceFormat.getChannels(), 2));
            float sampleRate = sourceFormat.getSampleRate() > 0.0F ? sourceFormat.getSampleRate() : 44100.0F;

            AudioFormat targetFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, sampleRate, 16, channels, channels * 2, sampleRate, false);
            openedDecodedStream = AudioSystem.isConversionSupported(targetFormat, sourceFormat)
                ? AudioSystem.getAudioInputStream(targetFormat, openedSourceStream)
                : openedSourceStream;
            resolvedFormat = openedDecodedStream.getFormat();

            if (!isSupportedPcmFormat(resolvedFormat)) {
                throw new IOException("Unsupported decoded audio format: " + resolvedFormat);
            }

            resolvedFrameSize = Math.max(1, resolvedFormat.getFrameSize());
        } catch (UnsupportedAudioFileException exception) {
            DecodedAudioData fallback = WaveAudioDecoder.decode(path);
            resolvedFormat = fallback.format();
            resolvedFrameSize = Math.max(1, resolvedFormat.getFrameSize());
            resolvedPcmData = fallback.pcmData();
        } catch (IOException exception) {
            closeQuietly(openedDecodedStream, openedSourceStream);
            throw exception;
        }

        sourceStream = openedSourceStream;
        decodedStream = openedDecodedStream;
        format = resolvedFormat;
        frameSize = resolvedFrameSize;
        pcmData = resolvedPcmData;
    }

    private static boolean isSupportedPcmFormat(AudioFormat format) {
        return format.getChannels() >= 1
            && format.getChannels() <= 2
            && (format.getEncoding() == AudioFormat.Encoding.PCM_SIGNED || format.getEncoding() == AudioFormat.Encoding.PCM_UNSIGNED)
            && (format.getSampleSizeInBits() == 8 || format.getSampleSizeInBits() == 16);
    }

    private static void closeQuietly(AudioInputStream decodedStream, AudioInputStream sourceStream) {
        try {
            if (decodedStream != null && decodedStream != sourceStream) {
                decodedStream.close();
            }
        } catch (IOException ignored) {
        }

        try {
            if (sourceStream != null) {
                sourceStream.close();
            }
        } catch (IOException ignored) {
        }
    }

    @Override
    public AudioFormat getFormat() {
        return format;
    }

    @Override
    public ByteBuffer getBuffer(int size) throws IOException {
        if (pcmData != null) {
            return readFromMemory(size);
        }

        int chunkSize = Math.max(frameSize, size - size % frameSize);
        byte[] bytes = new byte[chunkSize];
        int read = decodedStream.read(bytes, 0, chunkSize);

        if (read <= 0) {
            return ByteBuffer.allocate(0);
        }

        int alignedRead = read - read % frameSize;

        if (alignedRead <= 0) {
            return ByteBuffer.allocate(0);
        }

        ByteBuffer buffer = BufferUtils.createByteBuffer(alignedRead);
        buffer.put(bytes, 0, alignedRead);
        buffer.flip();
        return buffer;
    }

    private ByteBuffer readFromMemory(int size) {
        if (pcmOffset >= pcmData.length) {
            return ByteBuffer.allocate(0);
        }

        int chunkSize = Math.max(frameSize, size - size % frameSize);
        int remaining = pcmData.length - pcmOffset;
        int read = Math.min(remaining, chunkSize);
        int alignedRead = read - read % frameSize;

        if (alignedRead <= 0) {
            return ByteBuffer.allocate(0);
        }

        ByteBuffer buffer = BufferUtils.createByteBuffer(alignedRead);
        buffer.put(pcmData, pcmOffset, alignedRead);
        buffer.flip();
        pcmOffset += alignedRead;
        return buffer;
    }

    @Override
    public void close() throws IOException {
        if (decodedStream == null && sourceStream == null) {
            return;
        }

        try {
            if (decodedStream != sourceStream) {
                decodedStream.close();
            }
        } finally {
            sourceStream.close();
        }
    }
}

package me.seyit.hitsound.audio;

import javax.sound.sampled.AudioFormat;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

final class WaveAudioDecoder {
    private static final int WAVE_FORMAT_PCM = 0x0001;
    private static final int WAVE_FORMAT_MS_ADPCM = 0x0002;
    private static final int[] ADAPTATION_TABLE = {
        230, 230, 230, 230, 307, 409, 512, 614,
        768, 614, 512, 409, 307, 230, 230, 230
    };
    private static final int[] DEFAULT_COEFF1 = {256, 512, 0, 192, 240, 460, 392};
    private static final int[] DEFAULT_COEFF2 = {0, -256, 0, 64, 0, -208, -232};

    private WaveAudioDecoder() {
    }

    static DecodedAudioData decode(Path path) throws IOException {
        ByteBuffer buffer = ByteBuffer.wrap(Files.readAllBytes(path)).order(ByteOrder.LITTLE_ENDIAN);

        if (buffer.remaining() < 12 || !"RIFF".equals(readFourCc(buffer))) {
            throw new IOException("Unsupported wave file header");
        }

        buffer.getInt();

        if (!"WAVE".equals(readFourCc(buffer))) {
            throw new IOException("Unsupported wave file header");
        }

        WaveFormat format = null;
        byte[] data = null;
        Integer sampleCount = null;

        while (buffer.remaining() >= 8) {
            String chunkId = readFourCc(buffer);
            int chunkSize = buffer.getInt();

            if (chunkSize < 0 || chunkSize > buffer.remaining()) {
                throw new IOException("Invalid wave chunk size");
            }

            int chunkStart = buffer.position();
            ByteBuffer chunk = buffer.slice().order(ByteOrder.LITTLE_ENDIAN);
            chunk.limit(chunkSize);

            switch (chunkId) {
                case "fmt " -> format = parseFormat(chunk);
                case "fact" -> {
                    if (chunk.remaining() >= 4) {
                        sampleCount = chunk.getInt();
                    }
                }
                case "data" -> {
                    data = new byte[chunk.remaining()];
                    chunk.get(data);
                }
                default -> {
                }
            }

            buffer.position(chunkStart + chunkSize + (chunkSize & 1));
        }

        if (format == null || data == null) {
            throw new IOException("Missing wave format or data chunk");
        }

        return switch (format.formatTag) {
            case WAVE_FORMAT_PCM -> decodePcm(format, data);
            case WAVE_FORMAT_MS_ADPCM -> decodeMsAdpcm(format, data, sampleCount);
            default -> throw new IOException("Unsupported wave format tag: " + format.formatTag);
        };
    }

    private static DecodedAudioData decodePcm(WaveFormat format, byte[] data) throws IOException {
        if (format.channels < 1 || format.channels > 2) {
            throw new IOException("Unsupported PCM channel count: " + format.channels);
        }

        if (format.bitsPerSample != 8 && format.bitsPerSample != 16) {
            throw new IOException("Unsupported PCM bits per sample: " + format.bitsPerSample);
        }

        AudioFormat audioFormat = new AudioFormat(
            format.bitsPerSample == 8 ? AudioFormat.Encoding.PCM_UNSIGNED : AudioFormat.Encoding.PCM_SIGNED,
            format.sampleRate,
            format.bitsPerSample,
            format.channels,
            Math.max(1, format.channels * (format.bitsPerSample / 8)),
            format.sampleRate,
            false
        );

        return new DecodedAudioData(audioFormat, data);
    }

    private static DecodedAudioData decodeMsAdpcm(WaveFormat format, byte[] data, Integer sampleCount) throws IOException {
        if (format.channels < 1 || format.channels > 2) {
            throw new IOException("Unsupported MS ADPCM channel count: " + format.channels);
        }

        if (format.bitsPerSample != 4 || format.blockAlign <= 0 || format.samplesPerBlock <= 0) {
            throw new IOException("Invalid MS ADPCM wave metadata");
        }

        int[] coeff1 = format.coeff1.length == 0 ? DEFAULT_COEFF1 : format.coeff1;
        int[] coeff2 = format.coeff2.length == 0 ? DEFAULT_COEFF2 : format.coeff2;
        ByteBuffer input = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        int targetFrames = sampleCount == null || sampleCount <= 0 ? Integer.MAX_VALUE : sampleCount;
        int framesWritten = 0;
        int headerSize = format.channels * 7;

        while (input.remaining() >= headerSize && framesWritten < targetFrames) {
            int blockSize = Math.min(format.blockAlign, input.remaining());
            int blockEnd = input.position() + blockSize;
            ChannelState[] states = new ChannelState[format.channels];
            int[] predictorIndex = new int[format.channels];

            for (int channel = 0; channel < format.channels; channel++) {
                predictorIndex[channel] = Byte.toUnsignedInt(input.get());
            }

            for (int channel = 0; channel < format.channels; channel++) {
                int predictor = predictorIndex[channel];

                if (predictor < 0 || predictor >= coeff1.length || predictor >= coeff2.length) {
                    throw new IOException("Unsupported MS ADPCM predictor index: " + predictor);
                }

                states[channel] = new ChannelState(coeff1[predictor], coeff2[predictor]);
                states[channel].delta = clampDelta(input.getShort());
            }

            for (int channel = 0; channel < format.channels; channel++) {
                states[channel].sample1 = input.getShort();
            }

            for (int channel = 0; channel < format.channels; channel++) {
                states[channel].sample2 = input.getShort();
            }

            writeFrame(output, states, true);
            framesWritten++;

            if (framesWritten >= targetFrames) {
                break;
            }

            writeFrame(output, states, false);
            framesWritten++;
            int framesInBlock = 2;

            while (input.position() < blockEnd && framesInBlock < format.samplesPerBlock && framesWritten < targetFrames) {
                int packed = Byte.toUnsignedInt(input.get());

                if (format.channels == 1) {
                    writeSample(output, decodeNibble(states[0], packed >>> 4));
                    framesWritten++;
                    framesInBlock++;

                    if (framesInBlock >= format.samplesPerBlock || framesWritten >= targetFrames) {
                        break;
                    }

                    writeSample(output, decodeNibble(states[0], packed & 0x0F));
                    framesWritten++;
                    framesInBlock++;
                    continue;
                }

                short left = decodeNibble(states[0], packed >>> 4);
                short right = decodeNibble(states[1], packed & 0x0F);
                writeSample(output, left);
                writeSample(output, right);
                framesWritten++;
                framesInBlock++;
            }

            input.position(blockEnd);
        }

        AudioFormat audioFormat = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, format.sampleRate, 16, format.channels, format.channels * 2, format.sampleRate, false);
        return new DecodedAudioData(audioFormat, output.toByteArray());
    }

    private static void writeFrame(ByteArrayOutputStream output, ChannelState[] states, boolean useSample2) {
        for (ChannelState state : states) {
            writeSample(output, useSample2 ? state.sample2 : state.sample1);
        }
    }

    private static void writeSample(ByteArrayOutputStream output, short sample) {
        output.write(sample & 0xFF);
        output.write((sample >>> 8) & 0xFF);
    }

    private static short decodeNibble(ChannelState state, int nibble) {
        int signedNibble = nibble >= 8 ? nibble - 16 : nibble;
        int predictor = ((state.sample1 * state.coeff1) + (state.sample2 * state.coeff2)) / 256;
        int nextSample = clampSample(predictor + signedNibble * state.delta);
        state.sample2 = state.sample1;
        state.sample1 = (short) nextSample;
        state.delta = clampDelta((ADAPTATION_TABLE[nibble] * state.delta) / 256);
        return state.sample1;
    }

    private static int clampSample(int value) {
        return Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, value));
    }

    private static int clampDelta(int value) {
        return Math.max(16, value);
    }

    private static WaveFormat parseFormat(ByteBuffer buffer) throws IOException {
        if (buffer.remaining() < 16) {
            throw new IOException("Invalid wave format chunk");
        }

        WaveFormat format = new WaveFormat();
        format.formatTag = Short.toUnsignedInt(buffer.getShort());
        format.channels = Short.toUnsignedInt(buffer.getShort());
        format.sampleRate = buffer.getInt();
        buffer.getInt();
        format.blockAlign = Short.toUnsignedInt(buffer.getShort());
        format.bitsPerSample = Short.toUnsignedInt(buffer.getShort());

        if (buffer.remaining() >= 2) {
            int extraSize = Short.toUnsignedInt(buffer.getShort());

            if (format.formatTag == WAVE_FORMAT_MS_ADPCM && extraSize >= 4 && buffer.remaining() >= 4) {
                format.samplesPerBlock = Short.toUnsignedInt(buffer.getShort());
                int coefficientCount = Short.toUnsignedInt(buffer.getShort());
                int readableCoefficients = Math.min(coefficientCount, buffer.remaining() / 4);
                format.coeff1 = new int[readableCoefficients];
                format.coeff2 = new int[readableCoefficients];

                for (int index = 0; index < readableCoefficients; index++) {
                    format.coeff1[index] = buffer.getShort();
                    format.coeff2[index] = buffer.getShort();
                }
            }
        }

        return format;
    }

    private static String readFourCc(ByteBuffer buffer) throws IOException {
        if (buffer.remaining() < 4) {
            throw new IOException("Unexpected end of wave file");
        }

        byte[] bytes = new byte[4];
        buffer.get(bytes);
        return new String(bytes);
    }

    private static final class ChannelState {
        private final int coeff1;
        private final int coeff2;
        private int delta;
        private short sample1;
        private short sample2;

        private ChannelState(int coeff1, int coeff2) {
            this.coeff1 = coeff1;
            this.coeff2 = coeff2;
        }
    }

    private static final class WaveFormat {
        private int formatTag;
        private int channels;
        private int sampleRate;
        private int blockAlign;
        private int bitsPerSample;
        private int samplesPerBlock;
        private int[] coeff1 = new int[0];
        private int[] coeff2 = new int[0];
    }
}

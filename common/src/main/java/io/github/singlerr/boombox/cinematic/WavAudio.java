package io.github.singlerr.boombox.cinematic;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.OptionalDouble;

/** Small dependency-free RIFF/WAVE PCM reader used for lip-sync analysis and audio duration. */
public final class WavAudio {
    public static final int MAX_FILE_BYTES = 128 * 1024 * 1024;

    public record Pcm(float[] samples, int sampleRate, int channels) {
        public double duration() {
            return sampleRate <= 0 ? 0.0 : samples.length / (double) sampleRate;
        }
    }

    private WavAudio() {
    }

    public static Pcm read(Path path) throws IOException {
        long size = Files.size(path);
        if (size > MAX_FILE_BYTES) {
            throw new IOException("WAV file is too large (" + size + " bytes)");
        }
        byte[] bytes = Files.readAllBytes(path);
        if (bytes.length < 12 || !tag(bytes, 0, "RIFF") || !tag(bytes, 8, "WAVE")) {
            throw new IOException("Not a RIFF/WAVE file: " + path.getFileName());
        }
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int format = -1;
        int channels = 0;
        int sampleRate = 0;
        int bits = 0;
        int blockAlign = 0;
        int dataOffset = -1;
        int dataLength = 0;
        int offset = 12;
        while (offset + 8 <= bytes.length) {
            String id = new String(bytes, offset, 4, StandardCharsets.US_ASCII);
            int chunkSize = buffer.getInt(offset + 4);
            int chunkStart = offset + 8;
            if (chunkSize < 0 || chunkStart + (long) chunkSize > bytes.length) {
                if ("data".equals(id)) {
                    chunkSize = bytes.length - chunkStart;
                } else {
                    throw new IOException("Malformed WAV chunk: " + id);
                }
            }
            if ("fmt ".equals(id)) {
                if (chunkSize < 16) {
                    throw new IOException("WAV fmt chunk is too short");
                }
                format = Short.toUnsignedInt(buffer.getShort(chunkStart));
                channels = Short.toUnsignedInt(buffer.getShort(chunkStart + 2));
                sampleRate = buffer.getInt(chunkStart + 4);
                blockAlign = Short.toUnsignedInt(buffer.getShort(chunkStart + 12));
                bits = Short.toUnsignedInt(buffer.getShort(chunkStart + 14));
                if (format == 0xFFFE && chunkSize >= 40) {
                    format = Short.toUnsignedInt(buffer.getShort(chunkStart + 24));
                }
            } else if ("data".equals(id)) {
                dataOffset = chunkStart;
                dataLength = chunkSize;
            }
            long next = chunkStart + (long) chunkSize + (chunkSize & 1);
            if (next > bytes.length) {
                break;
            }
            offset = (int) next;
        }
        if (format < 0 || dataOffset < 0) {
            throw new IOException("WAV file is missing fmt or data chunk");
        }
        if (channels <= 0 || channels > 32 || sampleRate <= 0) {
            throw new IOException("Unsupported WAV channel count or sample rate");
        }
        int bytesPerSample = bits / 8;
        if (format == 3 && bits == 32) {
            bytesPerSample = 4;
        } else if (format != 1 || (bytesPerSample != 1 && bytesPerSample != 2
                && bytesPerSample != 3 && bytesPerSample != 4)) {
            throw new IOException("Unsupported WAV encoding (format " + format + ", " + bits + "-bit)");
        }
        if (blockAlign <= 0) {
            blockAlign = channels * bytesPerSample;
        }
        if (blockAlign < channels * bytesPerSample) {
            throw new IOException("Invalid WAV block alignment");
        }
        int frames = dataLength / blockAlign;
        float[] mono = new float[frames];
        for (int frame = 0; frame < frames; frame++) {
            int frameOffset = dataOffset + frame * blockAlign;
            double sum = 0.0;
            for (int channel = 0; channel < channels; channel++) {
                int sampleOffset = frameOffset + channel * bytesPerSample;
                sum += readSample(buffer, sampleOffset, format, bytesPerSample);
            }
            float value = (float) (sum / channels);
            mono[frame] = Math.max(-1.0F, Math.min(1.0F, value));
        }
        return new Pcm(mono, sampleRate, channels);
    }

    public static OptionalDouble tryDuration(Path path) {
        try {
            if (path != null && Files.isRegularFile(path)) {
                return OptionalDouble.of(read(path).duration());
            }
        } catch (IOException | RuntimeException ignored) {
            // non-WAV formats are still accepted for ffmpeg export
        }
        return OptionalDouble.empty();
    }

    private static float readSample(ByteBuffer buffer, int offset, int format, int bytesPerSample) {
        if (format == 3) {
            return buffer.getFloat(offset);
        }
        return switch (bytesPerSample) {
            case 1 -> ((buffer.get(offset) & 0xFF) - 128) / 128.0F;
            case 2 -> buffer.getShort(offset) / 32768.0F;
            case 3 -> {
                int value = (buffer.get(offset) & 0xFF)
                        | ((buffer.get(offset + 1) & 0xFF) << 8)
                        | (buffer.get(offset + 2) << 16);
                yield value / 8388608.0F;
            }
            default -> buffer.getInt(offset) / 2147483648.0F;
        };
    }

    private static boolean tag(byte[] bytes, int offset, String expected) {
        return offset + 4 <= bytes.length && expected.equals(new String(bytes, offset, 4, StandardCharsets.US_ASCII));
    }
}

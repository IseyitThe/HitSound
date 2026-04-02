package me.seyit.hitsound.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import me.seyit.hitsound.HitSound;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;

public record HitSoundConfig(String selectedSound, float volume, float pitch, boolean overrideSounds) {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final HitSoundConfig DEFAULT = new HitSoundConfig(HitSound.DEFAULT_SELECTED_SOUND_ID, 1.0F, 1.0F, true);

    public static HitSoundConfig load(Path path) {
        if (!Files.isRegularFile(path)) {
            DEFAULT.save(path);
            return DEFAULT;
        }

        try (Reader reader = Files.newBufferedReader(path)) {
            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            return new HitSoundConfig(
                getString(root, "selectedSound", HitSound.DEFAULT_SELECTED_SOUND_ID),
                getFloat(root, "volume", 1.0F),
                getFloat(root, "pitch", 1.0F),
                getBoolean(root, "overrideSounds", true)
            ).sanitize();
        } catch (IOException exception) {
            HitSound.LOGGER.error("Failed to load hit sound config", exception);
            return DEFAULT;
        } catch (RuntimeException exception) {
            HitSound.LOGGER.error("Failed to parse hit sound config", exception);
            return DEFAULT;
        }
    }

    public HitSoundConfig withSelectedSound(String soundId) {
        return new HitSoundConfig(soundId == null ? "" : soundId.trim(), volume, pitch, overrideSounds).sanitize();
    }

    public HitSoundConfig withVolume(float value) {
        return new HitSoundConfig(selectedSound, value, pitch, overrideSounds).sanitize();
    }

    public HitSoundConfig withPitch(float value) {
        return new HitSoundConfig(selectedSound, volume, value, overrideSounds).sanitize();
    }

    public HitSoundConfig withOverrideSounds(boolean value) {
        return new HitSoundConfig(selectedSound, volume, pitch, value).sanitize();
    }

    public void save(Path path) {
        try {
            Files.createDirectories(path.getParent());

            try (Writer writer = Files.newBufferedWriter(path)) {
                GSON.toJson(sanitize(), writer);
            }
        } catch (IOException exception) {
            HitSound.LOGGER.error("Failed to save hit sound config", exception);
        }
    }

    private HitSoundConfig sanitize() {
        return new HitSoundConfig(
            selectedSound == null ? "" : selectedSound.trim(),
            clamp(volume, 0.0F, 4.0F, 1.0F),
            clamp(pitch, 0.1F, 4.0F, 1.0F),
            overrideSounds
        );
    }

    private static float clamp(float value, float min, float max, float fallback) {
        if (Float.isNaN(value) || Float.isInfinite(value)) {
            return fallback;
        }

        return Math.max(min, Math.min(max, value));
    }

    private static String getString(JsonObject root, String key, String fallback) {
        return root.has(key) && root.get(key).isJsonPrimitive() ? root.get(key).getAsString() : fallback;
    }

    private static float getFloat(JsonObject root, String key, float fallback) {
        try {
            return root.has(key) && root.get(key).isJsonPrimitive() ? root.get(key).getAsFloat() : fallback;
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static boolean getBoolean(JsonObject root, String key, boolean fallback) {
        try {
            return root.has(key) && root.get(key).isJsonPrimitive() ? root.get(key).getAsBoolean() : fallback;
        } catch (RuntimeException exception) {
            return fallback;
        }
    }
}

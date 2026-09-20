package me.seyit.hitsound.manager;

import com.mojang.blaze3d.Blaze3D;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2LongMap;
import me.seyit.hitsound.HitSound;
import me.seyit.hitsound.audio.ExternalHitSoundInstance;
import me.seyit.hitsound.config.HitSoundConfig;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

public final class HitSoundManager {
    private static final Identifier CUSTOM_SOUND_ID = Identifier.fromNamespaceAndPath(HitSound.MOD_ID, "external");
    private static final Set<Identifier> ATTACK_SOUND_IDS = Set.of(
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.attack.crit"),
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.attack.knockback"),
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.attack.nodamage"),
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.attack.strong"),
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.attack.sweep"),
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.attack.weak")
    );
    private static final Set<Identifier> HURT_SOUND_IDS = Set.of(
        Identifier.fromNamespaceAndPath("minecraft", "entity.player.hurt")
    );
    private static final Set<String> SUPPORTED_EXTENSIONS = Set.of(
        ".mp3",
        ".ogg",
        ".wav",
        ".aif",
        ".aiff",
        ".au"
    );
    private static final long HIT_MARK_DURATION_MS = 500L;
    private static long attackSoundSuppressUntilMs;
    private static final Int2LongOpenHashMap PENDING_PLAYER_HITS = new Int2LongOpenHashMap();
    private static HitSoundConfig config;
    private static Path hitSoundDirectory;

    private HitSoundManager() {
    }

    public static void initialize() {
        hitSoundDirectory = FabricLoader.getInstance().getGameDir().resolve("HitSound");

        try {
            Files.createDirectories(hitSoundDirectory);
            extractBundledSounds();
        } catch (IOException exception) {
            HitSound.LOGGER.error("Failed to create HitSound directory", exception);
        }

        config = HitSoundConfig.load(getConfigPath());
    }

    public static Path getHitSoundDirectory() {
        return hitSoundDirectory;
    }

    public static Path getConfigPath() {
        return hitSoundDirectory.resolve("config.json");
    }

    public static List<String> getAvailableSoundIds() {
        if (hitSoundDirectory == null || !Files.isDirectory(hitSoundDirectory)) {
            return List.of();
        }

        try (Stream<Path> stream = Files.walk(hitSoundDirectory)) {
            return stream
                .filter(Files::isRegularFile)
                .filter(HitSoundManager::isSupportedSoundFile)
                .map(path -> hitSoundDirectory.relativize(path).toString().replace('\\', '/'))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        } catch (IOException exception) {
            HitSound.LOGGER.error("Failed to list hit sounds", exception);
            return List.of();
        }
    }

    public static String getSelectedSoundId() {
        return config.selectedSound();
    }

    public static void setSelectedSoundId(String selectedSound) {
        config = config.withSelectedSound(selectedSound);
    }

    public static float getVolume() {
        return config.volume();
    }

    public static void setVolume(float volume) {
        config = config.withVolume(volume);
    }

    public static float getPitch() {
        return config.pitch();
    }

    public static void setPitch(float pitch) {
        config = config.withPitch(pitch);
    }

    public static boolean isOverrideSounds() {
        return config.overrideSounds();
    }

    public static void setOverrideSounds(boolean overrideSounds) {
        config = config.withOverrideSounds(overrideSounds);
    }

    public static void saveConfig() {
        config.save(getConfigPath());
    }

    public static void openHitSoundFolder() {
        if (hitSoundDirectory == null) {
            return;
        }

        Blaze3D.openPath(hitSoundDirectory);
    }

    public static boolean hasSelectedSound() {
        return resolveSelectedSoundPath() != null;
    }

    public static void handleOutgoingPlayerHit(Player player) {
        Path selectedSound = resolveSelectedSoundPath();

        if (selectedSound == null || !ExternalHitSoundInstance.canPlay(selectedSound)) {
            return;
        }

        Minecraft client = Minecraft.getInstance();

        if (client.getSoundManager() == null) {
            return;
        }

        clearExpiredHits();
        long expiresAt = Util.getMillis() + HIT_MARK_DURATION_MS;

        if (config.overrideSounds()) {
            PENDING_PLAYER_HITS.put(player.getId(), expiresAt);
            attackSoundSuppressUntilMs = Math.max(attackSoundSuppressUntilMs, expiresAt);
        }

        ExternalHitSoundInstance.play(selectedSound, config.volume(), config.pitch());
    }

    public static boolean shouldSuppressVanillaSound(SoundInstance sound) {
        if (!config.overrideSounds()) {
            return false;
        }

        Identifier soundId = sound.getIdentifier();

        if (soundId == null || CUSTOM_SOUND_ID.equals(soundId)) {
            return false;
        }

        Minecraft client = Minecraft.getInstance();

        if (client.player == null) {
            return false;
        }

        long now = Util.getMillis();
        clearExpiredHits();

        if (ATTACK_SOUND_IDS.contains(soundId)) {
            return attackSoundSuppressUntilMs >= now && isNear(sound, client.player.getX(), client.player.getY(), client.player.getZ(), 4.0D);
        }

        if (!HURT_SOUND_IDS.contains(soundId) || client.level == null) {
            return false;
        }

        for (Int2LongMap.Entry entry : PENDING_PLAYER_HITS.int2LongEntrySet()) {
            if (entry.getLongValue() < now) {
                continue;
            }

            Entity entity = client.level.getEntity(entry.getIntKey());

            if (entity instanceof Player && isNear(sound, entity.getX(), entity.getY(), entity.getZ(), 4.0D)) {
                return true;
            }
        }

        return false;
    }

    public static boolean isValidSelection(String soundId) {
        if (soundId == null || soundId.isBlank()) {
            return false;
        }

        return resolveSoundPath(soundId) != null;
    }

    private static void clearExpiredHits() {
        long now = Util.getMillis();
        PENDING_PLAYER_HITS.int2LongEntrySet().removeIf(entry -> entry.getLongValue() < now);
    }

    private static void extractBundledSounds() {
        for (String soundId : HitSound.BUNDLED_SOUND_IDS) {
            Path targetPath = hitSoundDirectory.resolve(soundId);

            if (Files.isRegularFile(targetPath)) {
                continue;
            }

            try (InputStream inputStream = HitSound.class.getResourceAsStream("/assets/" + HitSound.MOD_ID + "/" + soundId)) {
                if (inputStream == null) {
                    HitSound.LOGGER.warn("Bundled hit sound {} was not found in the mod resources", soundId);
                    continue;
                }

                Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException exception) {
                HitSound.LOGGER.error("Failed to extract bundled hit sound {}", soundId, exception);
            }
        }
    }

    private static boolean isNear(SoundInstance sound, double x, double y, double z, double maxDistance) {
        double dx = sound.getX() - x;
        double dy = sound.getY() - y;
        double dz = sound.getZ() - z;
        return dx * dx + dy * dy + dz * dz <= maxDistance * maxDistance;
    }

    private static Path resolveSelectedSoundPath() {
        String selectedSound = getSelectedSoundId();

        if (selectedSound == null || selectedSound.isBlank()) {
            return null;
        }

        return resolveSoundPath(selectedSound);
    }

    private static Path resolveSoundPath(String soundId) {
        if (hitSoundDirectory == null || soundId == null || soundId.isBlank()) {
            return null;
        }

        Path resolvedPath = hitSoundDirectory.resolve(soundId).normalize();

        if (!resolvedPath.startsWith(hitSoundDirectory) || !Files.isRegularFile(resolvedPath) || !isSupportedSoundFile(resolvedPath)) {
            return null;
        }

        return resolvedPath;
    }

    private static boolean isSupportedSoundFile(Path path) {
        String fileName = path.getFileName().toString().toLowerCase(Locale.ROOT);

        return SUPPORTED_EXTENSIONS.stream().anyMatch(fileName::endsWith);
    }
}

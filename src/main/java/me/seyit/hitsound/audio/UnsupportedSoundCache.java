package me.seyit.hitsound.audio;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;

final class UnsupportedSoundCache {
    private static final ConcurrentHashMap<Path, FileStamp> BLOCKED_FILES = new ConcurrentHashMap<>();

    private UnsupportedSoundCache() {
    }

    static boolean isBlocked(Path path) {
        Path normalizedPath = normalize(path);
        FileStamp currentStamp = FileStamp.read(normalizedPath);
        FileStamp blockedStamp = BLOCKED_FILES.get(normalizedPath);

        if (blockedStamp == null) {
            return false;
        }

        if (blockedStamp.equals(currentStamp)) {
            return true;
        }

        BLOCKED_FILES.remove(normalizedPath, blockedStamp);
        return false;
    }

    static boolean mark(Path path) {
        Path normalizedPath = normalize(path);
        FileStamp currentStamp = FileStamp.read(normalizedPath);
        FileStamp previousStamp = BLOCKED_FILES.put(normalizedPath, currentStamp);
        return !currentStamp.equals(previousStamp);
    }

    static void clear(Path path) {
        BLOCKED_FILES.remove(normalize(path));
    }

    private static Path normalize(Path path) {
        return path.toAbsolutePath().normalize();
    }

    private record FileStamp(long size, long lastModified) {
        private static FileStamp read(Path path) {
            try {
                return new FileStamp(Files.size(path), Files.getLastModifiedTime(path).toMillis());
            } catch (IOException exception) {
                return new FileStamp(-1L, -1L);
            }
        }
    }
}

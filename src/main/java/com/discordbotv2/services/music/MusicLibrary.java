package com.discordbotv2.services.music;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Stream;

public final class MusicLibrary {

    private static final Set<String> AUDIO_EXTENSIONS =
            Set.of(".aac", ".flac", ".m4a", ".mp3", ".ogg", ".opus", ".wav");

    private final Path directory;

    public MusicLibrary(Path directory) throws IOException {
        this.directory = directory.toAbsolutePath().normalize();
        Files.createDirectories(this.directory);
    }

    public Path directory() {
        return directory;
    }

    public List<Path> tracks() throws IOException {
        try (Stream<Path> files = Files.list(directory)) {
            return files
                    .filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .filter(MusicLibrary::isAudioFile)
                    .sorted(Comparator.comparing(path ->
                            path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
        }
    }

    public Match resolve(String query) throws IOException {
        String normalizedQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (normalizedQuery.isEmpty()) {
            return new Match(null, List.of());
        }

        List<Path> available = tracks();
        List<Path> exactMatches = available.stream()
                .filter(path -> nameWithoutExtension(path).equals(normalizedQuery)
                        || path.getFileName().toString().equalsIgnoreCase(normalizedQuery))
                .toList();
        if (exactMatches.size() == 1) {
            return new Match(exactMatches.get(0), List.of());
        }
        if (exactMatches.size() > 1) {
            return new Match(null, exactMatches);
        }

        List<Path> partialMatches = available.stream()
                .filter(path -> path.getFileName().toString()
                        .toLowerCase(Locale.ROOT).contains(normalizedQuery))
                .toList();
        if (partialMatches.size() == 1) {
            return new Match(partialMatches.get(0), List.of());
        }
        return new Match(null, partialMatches);
    }

    private static boolean isAudioFile(Path path) {
        String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
        return AUDIO_EXTENSIONS.stream().anyMatch(name::endsWith);
    }

    private static String nameWithoutExtension(Path path) {
        String name = path.getFileName().toString();
        int extensionIndex = name.lastIndexOf('.');
        return (extensionIndex < 0 ? name : name.substring(0, extensionIndex))
                .toLowerCase(Locale.ROOT);
    }

    public record Match(Path file, List<Path> candidates) {
        public boolean found() {
            return file != null;
        }

        public boolean ambiguous() {
            return file == null && !candidates.isEmpty();
        }
    }
}

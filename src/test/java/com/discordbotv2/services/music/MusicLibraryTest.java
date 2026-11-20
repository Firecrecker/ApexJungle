package com.discordbotv2.services.music;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MusicLibraryTest {

    @TempDir
    Path musicDirectory;

    @Test
    void resolvesAudioFilesByExactOrUniquePartialFilename() throws IOException {
        Path song = Files.createFile(musicDirectory.resolve("La Giungla.mp3"));
        Files.createFile(musicDirectory.resolve("readme.txt"));
        MusicLibrary library = new MusicLibrary(musicDirectory);

        assertEquals(song, library.resolve("la giungla").file());
        assertEquals(song, library.resolve("giung").file());
        assertFalse(library.resolve("missing").found());
    }

    @Test
    void reportsAmbiguousMatchesWithoutAllowingDirectoryTraversal() throws IOException {
        Files.createFile(musicDirectory.resolve("track-one.mp3"));
        Files.createFile(musicDirectory.resolve("track-two.mp3"));
        MusicLibrary library = new MusicLibrary(musicDirectory);

        assertTrue(library.resolve("track").ambiguous());
        assertFalse(library.resolve("../track-one.mp3").found());
    }
}

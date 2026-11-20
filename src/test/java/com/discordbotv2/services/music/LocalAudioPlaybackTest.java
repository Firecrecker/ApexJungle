package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.local.LocalAudioSourceManager;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.AudioFileFormat;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LocalAudioPlaybackTest {

    @TempDir
    Path musicDirectory;

    @Test
    void loadsALocalWavWithoutConnectingToAnExternalAudioNode() throws IOException, InterruptedException {
        Path wavFile = musicDirectory.resolve("silent-test.wav");
        writeSilentWaveFile(wavFile);

        AudioPlayerManager manager = new DefaultAudioPlayerManager();
        manager.registerSourceManager(new LocalAudioSourceManager());

        CountDownLatch loaded = new CountDownLatch(1);
        AtomicReference<AudioTrack> track = new AtomicReference<>();
        AtomicReference<FriendlyException> failure = new AtomicReference<>();

        try {
            manager.loadItemOrdered(1L, wavFile.toString(), new AudioLoadResultHandler() {
                @Override
                public void trackLoaded(AudioTrack loadedTrack) {
                    track.set(loadedTrack);
                    loaded.countDown();
                }

                @Override
                public void playlistLoaded(AudioPlaylist playlist) {
                    loaded.countDown();
                }

                @Override
                public void noMatches() {
                    loaded.countDown();
                }

                @Override
                public void loadFailed(FriendlyException exception) {
                    failure.set(exception);
                    loaded.countDown();
                }
            });

            assertTrue(loaded.await(10, TimeUnit.SECONDS));
            assertNull(failure.get(), failure.get() == null ? "" : failure.get().getMessage());
            assertNotNull(track.get());
        } finally {
            manager.shutdown();
        }
    }

    private static void writeSilentWaveFile(Path file) throws IOException {
        AudioFormat format = new AudioFormat(8_000, 16, 1, true, false);
        byte[] samples = new byte[8_000 * 2];
        try (AudioInputStream audio = new AudioInputStream(
                new ByteArrayInputStream(samples), format, samples.length / 2L)) {
            AudioSystem.write(audio, AudioFileFormat.Type.WAVE, file.toFile());
        }
    }
}

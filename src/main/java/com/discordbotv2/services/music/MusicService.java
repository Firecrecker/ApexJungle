package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.local.LocalAudioSourceManager;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import net.dv8tion.jda.api.managers.AudioManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public final class MusicService {

    private static final Logger log = LoggerFactory.getLogger(MusicService.class);

    private final AudioPlayerManager playerManager = new DefaultAudioPlayerManager();
    private final MusicLibrary library;
    private final ConcurrentMap<Long, GuildMusicManager> guildManagers = new ConcurrentHashMap<>();
    private final ConcurrentMap<Long, AtomicLong> playbackEpochs = new ConcurrentHashMap<>();

    public MusicService(String musicDirectory) throws IOException {
        this.library = new MusicLibrary(Path.of(musicDirectory));
        playerManager.registerSourceManager(new LocalAudioSourceManager());
    }

    public Path libraryDirectory() {
        return library.directory();
    }

    public List<String> availableFiles() throws IOException {
        return library.tracks().stream()
                .map(path -> path.getFileName().toString())
                .toList();
    }

    public GuildMusicManager forGuild(Guild guild) {
        return guildManagers.computeIfAbsent(
                guild.getIdLong(),
                ignored -> new GuildMusicManager(playerManager.createPlayer(), guild)
        );
    }

    public void play(Guild guild,
                     Member requester,
                     AudioChannel requestedChannel,
                     String query,
                     MessageChannel feedbackChannel,
                     Consumer<PlayResult> callback) {
        MusicLibrary.Match match;
        try {
            match = library.resolve(query);
        } catch (IOException error) {
            log.error("Impossibile leggere la libreria musicale {}", library.directory(), error);
            callback.accept(new PlayResult(PlayStatus.FAILED, null,
                    "Non riesco a leggere la cartella musicale del server.", List.of()));
            return;
        }

        if (!match.found()) {
            List<String> candidates = match.candidates().stream()
                    .limit(5)
                    .map(path -> path.getFileName().toString())
                    .toList();
            callback.accept(new PlayResult(
                    match.ambiguous() ? PlayStatus.AMBIGUOUS : PlayStatus.NOT_FOUND,
                    null,
                    match.ambiguous()
                            ? "Il nome corrisponde a più file; specifica il nome completo."
                            : "File non trovato. Carica un file audio nella cartella "
                            + library.directory().getFileName() + " e usa il suo nome.",
                    candidates
            ));
            return;
        }

        long guildId = guild.getIdLong();
        long epoch = currentEpoch(guildId);
        playerManager.loadItemOrdered(guildId, match.file().toString(), new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                if (currentEpoch(guildId) != epoch) {
                    callback.accept(new PlayResult(PlayStatus.CANCELLED, null,
                            "La richiesta è stata annullata perché la musica è stata fermata.", List.of()));
                    return;
                }

                AudioChannel requesterChannel = requester.getVoiceState().getChannel();
                if (requesterChannel == null
                        || !requesterChannel.getId().equals(requestedChannel.getId())) {
                    callback.accept(new PlayResult(PlayStatus.FAILED, null,
                            "Rimani nel canale vocale mentre carico il file.", List.of()));
                    return;
                }

                boolean connected;
                try {
                    connected = connect(guild, requestedChannel);
                } catch (IllegalStateException error) {
                    log.warn("Connessione vocale JDA fallita per guild {}", guildId, error);
                    callback.accept(new PlayResult(PlayStatus.FAILED, null,
                            "Discord non mi ha permesso di entrare nel canale vocale.", List.of()));
                    return;
                }
                if (!connected) {
                    callback.accept(new PlayResult(PlayStatus.FAILED, null,
                            "Sono già collegato a un altro canale vocale in questo server.", List.of()));
                    return;
                }

                GuildMusicManager manager = forGuild(guild);
                manager.setFeedbackChannel(feedbackChannel);
                boolean started = manager.scheduler().queue(track);
                callback.accept(new PlayResult(
                        started ? PlayStatus.STARTED : PlayStatus.QUEUED,
                        track.getInfo().title,
                        started
                                ? "🎶 In riproduzione: **" + track.getInfo().title + "**"
                                : "➕ Aggiunto alla coda: **" + track.getInfo().title + "**",
                        List.of()
                ));
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                callback.accept(new PlayResult(PlayStatus.FAILED, null,
                        "La cartella musicale accetta file singoli, non playlist.", List.of()));
            }

            @Override
            public void noMatches() {
                callback.accept(new PlayResult(PlayStatus.NOT_FOUND, null,
                        "Il file non è in un formato audio supportato.", List.of()));
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                log.warn("Lettura del file audio fallita in guild {}", guildId, exception);
                callback.accept(new PlayResult(PlayStatus.FAILED, null,
                        "Non riesco a leggere quel file audio. Verifica che sia un file supportato e integro.",
                        List.of()));
            }
        });
    }

    public boolean connect(Guild guild, AudioChannel channel) {
        AudioManager audioManager = guild.getAudioManager();
        if (audioManager.isConnected()) {
            AudioChannel connectedChannel = audioManager.getConnectedChannel();
            return connectedChannel != null && connectedChannel.getId().equals(channel.getId());
        }

        audioManager.setSendingHandler(forGuild(guild).sendHandler());
        audioManager.setSelfDeafened(true);
        audioManager.openAudioConnection(channel);
        return true;
    }

    public QueueSnapshot queue(Guild guild) {
        GuildMusicManager manager = guildManagers.get(guild.getIdLong());
        if (manager == null) {
            return new QueueSnapshot(null, List.of(), 0);
        }
        return new QueueSnapshot(
                manager.scheduler().currentTrack(),
                new ArrayList<>(manager.scheduler().queuedTracks(10)),
                manager.scheduler().queuedTrackCount()
        );
    }

    public boolean stop(Guild guild) {
        long guildId = guild.getIdLong();
        playbackEpochs.computeIfAbsent(guildId, ignored -> new AtomicLong()).incrementAndGet();
        GuildMusicManager manager = guildManagers.get(guildId);
        if (manager != null) {
            manager.scheduler().clear();
        }
        AudioManager audioManager = guild.getAudioManager();
        boolean wasConnected = audioManager.isConnected();
        audioManager.closeAudioConnection();
        return manager != null || wasConnected;
    }

    private long currentEpoch(long guildId) {
        return playbackEpochs.computeIfAbsent(guildId, ignored -> new AtomicLong()).get();
    }

    public void shutdown() {
        guildManagers.values().forEach(GuildMusicManager::shutdown);
        guildManagers.clear();
        playerManager.shutdown();
    }

    public enum PlayStatus {
        STARTED,
        QUEUED,
        NOT_FOUND,
        AMBIGUOUS,
        FAILED,
        CANCELLED
    }

    public record PlayResult(PlayStatus status, String title, String message, List<String> candidates) {}

    public record QueueSnapshot(AudioTrack current, List<AudioTrack> upcoming, int upcomingCount) {}
}

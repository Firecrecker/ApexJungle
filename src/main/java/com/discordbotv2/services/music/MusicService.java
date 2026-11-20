package com.discordbotv2.services.music;

import com.discordbotv2.config.LavalinkConfig;
import dev.arbjerg.lavalink.client.FunctionalLoadResultHandler;
import dev.arbjerg.lavalink.client.Helpers;
import dev.arbjerg.lavalink.client.LavalinkClient;
import dev.arbjerg.lavalink.client.Link;
import dev.arbjerg.lavalink.client.NodeOptions;
import dev.arbjerg.lavalink.client.event.ReadyEvent;
import dev.arbjerg.lavalink.client.event.TrackEndEvent;
import dev.arbjerg.lavalink.client.event.TrackExceptionEvent;
import dev.arbjerg.lavalink.client.player.Track;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

public final class MusicService {

    private static final Logger log = LoggerFactory.getLogger(MusicService.class);
    private static final int MAX_PLAYLIST_TRACKS = 100;

    private final LavalinkClient client;
    private final String unavailableReason;
    private final ConcurrentMap<Long, GuildQueue> queues = new ConcurrentHashMap<>();
    private final ConcurrentMap<Long, AtomicLong> playbackEpochs = new ConcurrentHashMap<>();

    public MusicService(String discordToken, LavalinkConfig config) {
        LavalinkClient configuredClient = null;
        String configurationProblem = null;

        if (!config.isConfigured()) {
            configurationProblem = config.isPartiallyConfigured()
                    ? "Configura sia LAVALINK_URI sia LAVALINK_PASSWORD."
                    : "Lavalink non configurato: imposta LAVALINK_URI e LAVALINK_PASSWORD.";
            log.warn(configurationProblem);
        } else {
            try {
                URI serverUri = URI.create(config.uri());
                String scheme = serverUri.getScheme();
                if (serverUri.getHost() == null
                        || scheme == null
                        || serverUri.getPort() < 1
                        || serverUri.getRawUserInfo() != null
                        || (serverUri.getPath() != null
                        && !serverUri.getPath().isBlank()
                        && !"/".equals(serverUri.getPath()))
                        || serverUri.getRawQuery() != null
                        || serverUri.getRawFragment() != null
                        || !(scheme.equalsIgnoreCase("ws") || scheme.equalsIgnoreCase("wss"))) {
                    throw new IllegalArgumentException(
                            "LAVALINK_URI deve usare ws:// o wss:// con host e porta, senza credenziali, path o query.");
                }

                configuredClient = new LavalinkClient(Helpers.getUserIdFromToken(discordToken));
                configuredClient.on(ReadyEvent.class).subscribe(
                        event -> log.info("Nodo Lavalink pronto: {}", event.getNode().getName()),
                        error -> log.error("Errore nel flusso eventi Lavalink", error)
                );
                configuredClient.on(TrackEndEvent.class).subscribe(
                        this::onTrackEnd,
                        error -> log.error("Errore nel flusso eventi di fine traccia Lavalink", error)
                );
                configuredClient.on(TrackExceptionEvent.class).subscribe(
                        this::onTrackException,
                        error -> log.error("Errore nel flusso eventi di playback Lavalink", error)
                );
                configuredClient.addNode(new NodeOptions.Builder()
                        .setName("discordbotv2")
                        .setServerUri(serverUri)
                        .setPassword(config.password())
                        .build());
                log.info("Connessione al nodo Lavalink configurata.");
            } catch (IllegalArgumentException error) {
                configurationProblem = "Configurazione Lavalink non valida: " + error.getMessage();
                log.error(configurationProblem);
                if (configuredClient != null) {
                    configuredClient.close();
                    configuredClient = null;
                }
            }
        }

        this.client = configuredClient;
        this.unavailableReason = configurationProblem;
    }

    public LavalinkClient client() {
        return client;
    }

    public String availabilityError() {
        if (client == null) {
            return unavailableReason;
        }
        boolean hasAvailableNode = client.getNodes().stream().anyMatch(node -> node.getAvailable());
        return hasAvailableNode
                ? null
                : "Il nodo Lavalink non è connesso. Verifica LAVALINK_URI, LAVALINK_PASSWORD e che il server sia v4.";
    }

    public void play(Guild guild,
                     Member requester,
                     AudioChannel requestedChannel,
                     String identifier,
                     MessageChannel feedbackChannel,
                     Consumer<PlayResult> callback) {
        String availabilityError = availabilityError();
        if (availabilityError != null) {
            callback.accept(new PlayResult(PlayStatus.UNAVAILABLE, null, 0, availabilityError));
            return;
        }

        long guildId = guild.getIdLong();
        long epoch = currentEpoch(guildId);
        Link link = client.getOrCreateLink(guildId);
        link.loadItem(identifier).subscribe(new FunctionalLoadResultHandler(
                loaded -> queueLoaded(guild, requester, requestedChannel, feedbackChannel, epoch,
                        link, List.of(loaded.getTrack()), null, callback),
                playlist -> {
                    List<Track> tracks = playlist.getTracks();
                    if (tracks.isEmpty()) {
                        callback.accept(new PlayResult(PlayStatus.NOT_FOUND, null, 0,
                                "La playlist non contiene tracce riproducibili."));
                        return;
                    }
                    int count = Math.min(tracks.size(), MAX_PLAYLIST_TRACKS);
                    queueLoaded(guild, requester, requestedChannel, feedbackChannel, epoch,
                            link, tracks.subList(0, count), playlist.getInfo().getName(), callback);
                },
                search -> {
                    if (search.getTracks().isEmpty()) {
                        callback.accept(new PlayResult(PlayStatus.NOT_FOUND, null, 0,
                                "Non ho trovato tracce corrispondenti."));
                    } else {
                        queueLoaded(guild, requester, requestedChannel, feedbackChannel, epoch,
                                link, List.of(search.getTracks().get(0)), null, callback);
                    }
                },
                () -> callback.accept(new PlayResult(PlayStatus.NOT_FOUND, null, 0,
                        "Non ho trovato tracce corrispondenti.")),
                failure -> {
                    log.warn("Il nodo Lavalink non ha caricato una traccia per guild {}", guildId);
                    callback.accept(new PlayResult(PlayStatus.FAILED, null, 0,
                            "Il nodo non è riuscito a caricare il contenuto. Verifica che una sorgente autorizzata sia configurata."));
                }
        ),
                error -> {
                    log.warn("Richiesta di caricamento Lavalink fallita per guild {}", guildId, error);
                    callback.accept(new PlayResult(PlayStatus.FAILED, null, 0,
                            "Non riesco a raggiungere la sorgente audio dal nodo Lavalink."));
                }
        );
    }

    private void queueLoaded(Guild guild,
                             Member requester,
                             AudioChannel requestedChannel,
                             MessageChannel feedbackChannel,
                             long epoch,
                             Link link,
                             List<Track> tracks,
                             String playlistName,
                             Consumer<PlayResult> callback) {
        long guildId = guild.getIdLong();
        if (currentEpoch(guildId) != epoch) {
            callback.accept(new PlayResult(PlayStatus.CANCELLED, null, 0,
                    "Richiesta annullata: la riproduzione è stata fermata."));
            return;
        }

        AudioChannel requesterChannel = requester.getVoiceState().getChannel();
        if (requesterChannel == null || !requesterChannel.getId().equals(requestedChannel.getId())) {
            callback.accept(new PlayResult(PlayStatus.FAILED, null, 0,
                    "Rimani nel canale vocale mentre carico il contenuto."));
            return;
        }

        AudioChannel botChannel = guild.getSelfMember().getVoiceState().getChannel();
        if (botChannel != null && !botChannel.getId().equals(requestedChannel.getId())) {
            callback.accept(new PlayResult(PlayStatus.FAILED, null, 0,
                    "Sono già collegato a un altro canale vocale in questo server."));
            return;
        }
        if (botChannel == null) {
            try {
                guild.getJDA().getDirectAudioController().connect(requestedChannel);
            } catch (IllegalStateException error) {
                log.warn("Connessione vocale JDA fallita per guild {}", guildId, error);
                callback.accept(new PlayResult(PlayStatus.FAILED, null, 0,
                        "Discord non mi ha permesso di entrare nel canale vocale."));
                return;
            }
        }

        GuildQueue queue = queues.computeIfAbsent(guildId, ignored -> new GuildQueue(guild));
        queue.feedbackChannel = feedbackChannel;
        Track firstTrack;
        boolean queued;
        synchronized (queue) {
            queued = queue.current != null;
            if (queued) {
                queue.upcoming.addAll(tracks);
                firstTrack = tracks.get(0);
            } else {
                firstTrack = tracks.get(0);
                queue.current = firstTrack;
                for (int i = 1; i < tracks.size(); i++) {
                    queue.upcoming.offer(tracks.get(i));
                }
            }
        }

        if (queued) {
            PlayStatus status = playlistName == null ? PlayStatus.QUEUED : PlayStatus.PLAYLIST_QUEUED;
            callback.accept(new PlayResult(status, playlistName == null
                    ? firstTrack.getInfo().getTitle() : playlistName, tracks.size(), null));
            return;
        }

        link.createOrUpdatePlayer().setTrack(firstTrack).subscribe(
                player -> {
                    PlayStatus status = playlistName == null
                            ? PlayStatus.STARTED : PlayStatus.PLAYLIST_STARTED;
                    callback.accept(new PlayResult(status, playlistName == null
                            ? firstTrack.getInfo().getTitle() : playlistName, tracks.size(), null));
                },
                error -> {
                    log.warn("Lavalink non ha avviato la traccia per guild {}", guildId, error);
                    failPlayback(guild, queue, "Il nodo Lavalink non è riuscito ad avviare lo stream.");
                    callback.accept(new PlayResult(PlayStatus.FAILED, null, 0,
                            "Il nodo Lavalink non è riuscito ad avviare lo stream."));
                }
        );
    }

    public QueueSnapshot queue(Guild guild) {
        GuildQueue queue = queues.get(guild.getIdLong());
        if (queue == null) {
            return new QueueSnapshot(null, List.of());
        }
        synchronized (queue) {
            return new QueueSnapshot(queue.current, new ArrayList<>(queue.upcoming));
        }
    }

    public void skip(Guild guild, Consumer<ControlResult> callback) {
        String availabilityError = availabilityError();
        if (availabilityError != null) {
            callback.accept(new ControlResult(ControlStatus.UNAVAILABLE, null, availabilityError));
            return;
        }

        GuildQueue queue = queues.get(guild.getIdLong());
        if (queue == null) {
            callback.accept(new ControlResult(ControlStatus.NOTHING_PLAYING, null, null));
            return;
        }

        Track next;
        synchronized (queue) {
            if (queue.current == null) {
                callback.accept(new ControlResult(ControlStatus.NOTHING_PLAYING, null, null));
                return;
            }
            next = queue.upcoming.poll();
            queue.current = next;
        }

        Link link = client.getOrCreateLink(guild.getIdLong());
        link.updatePlayer(update -> {
            if (next == null) {
                update.stopTrack();
            } else {
                update.setTrack(next);
            }
        }).subscribe(
                player -> callback.accept(next == null
                        ? new ControlResult(ControlStatus.SKIPPED_LAST, null, null)
                        : new ControlResult(ControlStatus.SKIPPED, next.getInfo().getTitle(), null)),
                error -> {
                    log.warn("Salto traccia Lavalink fallito per guild {}", guild.getId(), error);
                    failPlayback(guild, queue, "Errore durante il salto della traccia.");
                    callback.accept(new ControlResult(ControlStatus.FAILED, null,
                            "Il nodo Lavalink non ha completato il comando."));
                }
        );
    }

    public boolean stop(Guild guild) {
        long guildId = guild.getIdLong();
        playbackEpochs.computeIfAbsent(guildId, ignored -> new AtomicLong()).incrementAndGet();
        GuildQueue queue = queues.remove(guildId);
        boolean hadPlayback = queue != null || guild.getSelfMember().getVoiceState().getChannel() != null;
        if (queue != null) {
            synchronized (queue) {
                queue.current = null;
                queue.upcoming.clear();
            }
        }
        disconnect(guild);
        return hadPlayback;
    }

    private void onTrackEnd(TrackEndEvent event) {
        String endReason = event.getEndReason().name();
        if ("LOAD_FAILED".equals(endReason)) {
            handleTrackFailure(event.getGuildId(), event.getTrack(),
                    "Lavalink ha segnalato un errore di caricamento durante il playback.");
            return;
        }
        if (!"FINISHED".equals(endReason)) {
            return;
        }
        GuildQueue queue = queues.get(event.getGuildId());
        if (queue == null) {
            return;
        }

        Track next;
        synchronized (queue) {
            if (queue.current == null
                    || !queue.current.getEncoded().equals(event.getTrack().getEncoded())) {
                return;
            }
            next = queue.upcoming.poll();
            queue.current = next;
        }
        if (next != null) {
            event.getNode().createOrUpdatePlayer(event.getGuildId())
                    .setTrack(next)
                    .subscribe(
                            ignored -> {},
                            error -> failPlayback(queue.guild, queue,
                                    "Il nodo Lavalink non è riuscito ad avviare il brano successivo.")
                    );
        }
    }

    private void onTrackException(TrackExceptionEvent event) {
        handleTrackFailure(event.getGuildId(), event.getTrack(), event.getException().getMessage());
    }

    private void handleTrackFailure(long guildId, Track track, String details) {
        GuildQueue queue = queues.get(guildId);
        if (queue == null) {
            return;
        }
        synchronized (queue) {
            if (queue.current == null
                    || !queue.current.getEncoded().equals(track.getEncoded())) {
                return;
            }
            queue.current = null;
            queue.upcoming.clear();
        }
        log.warn("Lavalink non è riuscito a riprodurre la traccia in guild {}: {}", guildId, details);
        MessageChannel feedbackChannel = queue.feedbackChannel;
        disconnect(queue.guild);
        if (feedbackChannel != null) {
            feedbackChannel.sendMessage("⚠️ Il nodo Lavalink non è riuscito a riprodurre il contenuto. "
                    + "Ho svuotato la coda e lasciato il canale vocale.")
                    .queue(
                            success -> {},
                            error -> log.warn("Impossibile inviare l'avviso di errore playback", error)
                    );
        }
    }

    private void failPlayback(Guild guild, GuildQueue queue, String reason) {
        queues.remove(guild.getIdLong(), queue);
        synchronized (queue) {
            queue.current = null;
            queue.upcoming.clear();
        }
        disconnect(guild);
        log.warn("{} (guild={})", reason, guild.getId());
    }

    private void disconnect(Guild guild) {
        if (client != null) {
            Link link = client.getLinkIfCached(guild.getIdLong());
            if (link != null) {
                link.destroy().subscribe(
                        ignored -> {},
                        error -> log.debug("Player Lavalink già disconnesso per guild {}", guild.getId(), error)
                );
            }
        }
        guild.getJDA().getDirectAudioController().disconnect(guild);
    }

    private long currentEpoch(long guildId) {
        return playbackEpochs.computeIfAbsent(guildId, ignored -> new AtomicLong()).get();
    }

    public void shutdown() {
        queues.clear();
        if (client != null) {
            client.close();
        }
    }

    public enum PlayStatus {
        STARTED,
        QUEUED,
        PLAYLIST_STARTED,
        PLAYLIST_QUEUED,
        NOT_FOUND,
        FAILED,
        CANCELLED,
        UNAVAILABLE
    }

    public enum ControlStatus {
        SKIPPED,
        SKIPPED_LAST,
        NOTHING_PLAYING,
        FAILED,
        UNAVAILABLE
    }

    public record PlayResult(PlayStatus status, String title, int count, String message) {}

    public record ControlResult(ControlStatus status, String nextTitle, String message) {}

    public record QueueSnapshot(Track current, List<Track> upcoming) {}

    private static final class GuildQueue {
        private final Guild guild;
        private final Queue<Track> upcoming = new ArrayDeque<>();
        private Track current;
        private MessageChannel feedbackChannel;

        private GuildQueue(Guild guild) {
            this.guild = guild;
        }
    }
}

package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import net.dv8tion.jda.api.audio.AudioSendHandler;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.MessageChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class GuildMusicManager {

    private static final Logger log = LoggerFactory.getLogger(GuildMusicManager.class);

    private final AudioPlayer player;
    private final TrackScheduler scheduler;
    private final AudioSendHandler sendHandler;
    private final Guild guild;
    private volatile MessageChannel feedbackChannel;

    GuildMusicManager(AudioPlayer player, Guild guild) {
        this.player = player;
        this.guild = guild;
        this.scheduler = new TrackScheduler(player, this::handlePlaybackFailure);
        this.sendHandler = new AudioPlayerSendHandler(player);
    }

    public AudioPlayer player() {
        return player;
    }

    public TrackScheduler scheduler() {
        return scheduler;
    }

    public AudioSendHandler sendHandler() {
        return sendHandler;
    }

    public void setFeedbackChannel(MessageChannel channel) {
        feedbackChannel = channel;
    }

    private void handlePlaybackFailure() {
        guild.getAudioManager().closeAudioConnection();
        MessageChannel channel = feedbackChannel;
        if (channel != null) {
            channel.sendMessage("⚠️ Non sono riuscito a riprodurre il file audio; ho svuotato la coda "
                    + "e lasciato il canale vocale. Verifica che il file sia integro e supportato.")
                    .queue(
                            success -> {},
                            error -> log.warn("Impossibile inviare l'avviso di errore playback", error)
                    );
        }
    }

    void shutdown() {
        scheduler.clear();
        player.destroy();
    }
}

package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import net.dv8tion.jda.api.audio.AudioSendHandler;

public final class GuildMusicManager {

    private final AudioPlayer player;
    private final TrackScheduler scheduler;
    private final AudioSendHandler sendHandler;

    GuildMusicManager(AudioPlayer player) {
        this.player = player;
        this.scheduler = new TrackScheduler(player);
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

    void shutdown() {
        scheduler.clear();
        player.destroy();
    }
}

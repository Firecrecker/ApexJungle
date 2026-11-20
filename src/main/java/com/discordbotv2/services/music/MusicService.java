package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.managers.AudioManager;

import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class MusicService {

    private final AudioPlayerManager playerManager = new DefaultAudioPlayerManager();
    private final ConcurrentMap<Long, GuildMusicManager> guildManagers = new ConcurrentHashMap<>();
    private final ConcurrentMap<Long, AtomicLong> playbackEpochs = new ConcurrentHashMap<>();

    public MusicService() {
        playerManager.registerSourceManager(new YoutubeAudioSourceManager());
    }

    public GuildMusicManager forGuild(Guild guild) {
        return guildManagers.computeIfAbsent(
                guild.getIdLong(),
                ignored -> new GuildMusicManager(playerManager.createPlayer(), guild)
        );
    }

    public void loadItem(Guild guild, String identifier, AudioLoadResultHandler resultHandler) {
        playerManager.loadItemOrdered(guild.getIdLong(), identifier, resultHandler);
    }

    public long playbackEpoch(Guild guild) {
        return playbackEpochs.computeIfAbsent(guild.getIdLong(), ignored -> new AtomicLong()).get();
    }

    public boolean isPlaybackEpochCurrent(Guild guild, long epoch) {
        return playbackEpoch(guild) == epoch;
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

    public boolean stop(Guild guild) {
        playbackEpochs.computeIfAbsent(guild.getIdLong(), ignored -> new AtomicLong()).incrementAndGet();
        GuildMusicManager manager = guildManagers.get(guild.getIdLong());
        if (manager != null) {
            manager.scheduler().clear();
        }
        AudioManager audioManager = guild.getAudioManager();
        boolean wasConnected = audioManager.isConnected();
        audioManager.closeAudioConnection();
        return manager != null || wasConnected;
    }

    public void shutdown() {
        guildManagers.values().forEach(GuildMusicManager::shutdown);
        guildManagers.clear();
        playerManager.shutdown();
    }
}

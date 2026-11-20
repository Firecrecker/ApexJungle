package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.managers.AudioManager;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

public final class MusicService {

    private final AudioPlayerManager playerManager = new DefaultAudioPlayerManager();
    private final ConcurrentMap<Long, GuildMusicManager> guildManagers = new ConcurrentHashMap<>();

    public MusicService() {
        playerManager.registerSourceManager(new YoutubeAudioSourceManager());
    }

    public GuildMusicManager forGuild(Guild guild) {
        return guildManagers.computeIfAbsent(
                guild.getIdLong(),
                ignored -> new GuildMusicManager(playerManager.createPlayer())
        );
    }

    public void loadItem(Guild guild, String identifier, AudioLoadResultHandler resultHandler) {
        playerManager.loadItemOrdered(guild.getIdLong(), identifier, resultHandler);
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

    public void shutdown() {
        guildManagers.values().forEach(GuildMusicManager::shutdown);
        guildManagers.clear();
        playerManager.shutdown();
    }
}

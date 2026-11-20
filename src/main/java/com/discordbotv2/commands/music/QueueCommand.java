package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import com.discordbotv2.services.music.GuildMusicManager;
import com.discordbotv2.services.music.TrackScheduler;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

import java.util.List;

public final class QueueCommand extends AbstractMusicCommand {

    private static final int DISPLAY_LIMIT = 10;

    @Override
    public String name() {
        return "queue";
    }

    @Override
    public String description() {
        return "Mostra il brano in riproduzione e la coda";
    }

    @Override
    public String category() {
        return "Musica";
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Guild guild = requireMusicRole(event);
        if (guild == null) {
            return;
        }

        GuildMusicManager manager = Bot.get().music().forGuild(guild);
        TrackScheduler scheduler = manager.scheduler();
        StringBuilder message = new StringBuilder();
        AudioTrack current = scheduler.currentTrack();
        if (current == null) {
            message.append("🎵 Nessun brano in riproduzione.\n");
        } else {
            message.append("🎵 Ora: **").append(current.getInfo().title).append("**\n");
        }

        int queuedCount = scheduler.queuedTrackCount();
        message.append("📜 Brani in coda: ").append(queuedCount);
        List<AudioTrack> queuedTracks = scheduler.queuedTracks(DISPLAY_LIMIT);
        for (int i = 0; i < queuedTracks.size(); i++) {
            message.append("\n").append(i + 1).append(". **")
                    .append(queuedTracks.get(i).getInfo().title).append("**");
        }
        if (queuedCount > DISPLAY_LIMIT) {
            message.append("\n…e altri ").append(queuedCount - DISPLAY_LIMIT).append(" brani.");
        }
        reply(event, message.toString());
    }
}

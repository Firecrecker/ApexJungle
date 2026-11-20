package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import com.discordbotv2.services.music.MusicService;
import dev.arbjerg.lavalink.client.player.Track;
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

        MusicService music = Bot.get().music();
        String availabilityError = music.availabilityError();
        if (availabilityError != null) {
            error(event, availabilityError);
            return;
        }

        MusicService.QueueSnapshot snapshot = music.queue(guild);
        StringBuilder message = new StringBuilder();
        Track current = snapshot.current();
        if (current == null) {
            message.append("🎵 Nessun brano in riproduzione.\n");
        } else {
            message.append("🎵 Ora: **").append(current.getInfo().getTitle()).append("**\n");
        }

        int queuedCount = snapshot.upcoming().size();
        message.append("📜 Brani in coda: ").append(queuedCount);
        List<Track> queuedTracks = snapshot.upcoming().stream().limit(DISPLAY_LIMIT).toList();
        for (int i = 0; i < queuedTracks.size(); i++) {
            message.append("\n").append(i + 1).append(". **")
                    .append(queuedTracks.get(i).getInfo().getTitle()).append("**");
        }
        if (queuedCount > DISPLAY_LIMIT) {
            message.append("\n…e altri ").append(queuedCount - DISPLAY_LIMIT).append(" brani.");
        }
        reply(event, message.toString());
    }
}

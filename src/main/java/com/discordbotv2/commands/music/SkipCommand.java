package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import com.discordbotv2.services.music.GuildMusicManager;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public final class SkipCommand extends AbstractMusicCommand {

    @Override
    public String name() {
        return "skip";
    }

    @Override
    public String description() {
        return "Salta al prossimo brano in coda";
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
        if (!manager.scheduler().isPlaying()) {
            error(event, "Non c'è nessun brano da saltare.");
            return;
        }

        AudioTrack next = manager.scheduler().skip();
        if (next == null) {
            success(event, "Brano saltato. La coda è vuota.");
        } else {
            success(event, "Brano saltato. Ora: **" + next.getInfo().title + "**");
        }
    }
}

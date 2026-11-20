package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import com.discordbotv2.services.music.MusicService;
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

        MusicService music = Bot.get().music();
        String availabilityError = music.availabilityError();
        if (availabilityError != null) {
            error(event, availabilityError);
            return;
        }

        music.skip(guild, result -> {
            switch (result.status()) {
                case SKIPPED -> success(event, "Brano saltato. Ora: **" + result.nextTitle() + "**");
                case SKIPPED_LAST -> success(event, "Brano saltato. La coda è vuota.");
                case NOTHING_PLAYING -> error(event, "Non c'è nessun brano da saltare.");
                case FAILED, UNAVAILABLE -> error(event, result.message());
            }
        });
    }
}

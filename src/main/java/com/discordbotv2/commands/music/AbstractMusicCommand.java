package com.discordbotv2.commands.music;

import com.discordbotv2.commands.AbstractCommand;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

abstract class AbstractMusicCommand extends AbstractCommand {

    private static final String REQUIRED_ROLE_ID = "1573423791399370772";

    protected Guild requireMusicRole(SlashCommandInteractionEvent event) {
        if (event.getGuild() == null || event.getMember() == null) {
            error(event, "Questo comando può essere usato solo in un server.");
            return null;
        }
        boolean hasRole = event.getMember().getRoles().stream()
                .anyMatch(role -> role.getId().equals(REQUIRED_ROLE_ID));
        if (!hasRole) {
            error(event, "Ti serve il ruolo <@&" + REQUIRED_ROLE_ID + "> per usare i comandi musica.");
            return null;
        }
        return event.getGuild();
    }
}

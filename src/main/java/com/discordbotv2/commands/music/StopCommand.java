package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

public final class StopCommand extends AbstractMusicCommand {

    @Override
    public String name() {
        return "stop";
    }

    @Override
    public String description() {
        return "Ferma la musica, svuota la coda e fa uscire il bot dal canale vocale";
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
        if (Bot.get().music().stop(guild)) {
            success(event, "Musica fermata, coda svuotata e canale vocale lasciato.");
        } else {
            success(event, "Non c'era musica in riproduzione; il bot ha lasciato il canale vocale.");
        }
    }
}

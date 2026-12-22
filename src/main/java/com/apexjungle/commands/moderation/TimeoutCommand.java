package com.apexjungle.commands.moderation;

import com.apexjungle.services.DurationParser;
import com.apexjungle.services.ModerationService.ModerationException;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.sql.SQLException;
import java.time.Duration;

public class TimeoutCommand extends ModerationCommand {

    public TimeoutCommand() { super(Permission.MODERATE_MEMBERS); }

    @Override public String name() { return "timeout"; }
    @Override public String description() { return "Mette un utente in timeout"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(
                userOption("Utente da mettere in timeout", true),
                new OptionData(OptionType.STRING, "durata", "Es. 30s, 10m, 2h, 7d, 1d12h (massimo 28 giorni)", true)
                        .setMaxLength(50),
                reasonOption());
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        Duration duration = DurationParser.parse(event.getOption("durata", OptionMapping::getAsString))
                .orElseThrow(() -> new ModerationException(
                        "Durata non valida. Usa ad esempio `10m`, `2h`, `7d` o `1d12h`, fino a 28 giorni."));
        confirm(event, "Timeout applicato", "Utente: " + target.getAsMention()
                        + "\nDurata: **" + DurationParser.format(duration.toSeconds()) + "**",
                service().timeout(moderator, target, duration, reason(event)));
    }
}

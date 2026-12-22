package com.apexjungle.commands.moderation;

import com.apexjungle.services.ModerationService;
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

public class BanCommand extends ModerationCommand {

    public BanCommand() { super(Permission.BAN_MEMBERS); }

    @Override public String name() { return "ban"; }
    @Override public String description() { return "Banna un utente, anche se non è nel server"; }

    @Override
    public SlashCommandData build() {
        return super.build().addOptions(
                userOption("Utente da bannare (anche tramite ID)", true),
                reasonOption(),
                new OptionData(OptionType.INTEGER, "giorni_messaggi_da_cancellare",
                        "Giorni di messaggi da cancellare, da 0 a 7 (predefinito 0)")
                        .setRequiredRange(0, ModerationService.MAX_BAN_DELETE_DAYS));
    }

    @Override
    void run(SlashCommandInteractionEvent event, Member moderator) throws ModerationException, SQLException {
        User target = user(event);
        int days = event.getOption("giorni_messaggi_da_cancellare", 0, OptionMapping::getAsInt);
        confirm(event, "Utente bannato", "Utente: " + target.getAsMention(),
                service().ban(moderator, target, reason(event), days));
    }
}

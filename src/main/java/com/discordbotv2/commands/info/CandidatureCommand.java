package com.discordbotv2.commands.info;

import com.discordbotv2.commands.AbstractCommand;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

public class CandidatureCommand extends AbstractCommand {

    @Override public String name() { return "candidature"; }
    @Override public String description() { return "Invia il pannello delle candidature staff (solo admin)"; }
    @Override public String category() { return "Info"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("📋 Candidature Staff")
                .setColor(BOT_COLOR)
                .setDescription("Vuoi entrare nello staff?\nScegli una delle piattaforme e clicca sul pulsante corrispondente:")
                .setFooter("by DiscordBotV2");

        Button chatModBtn = Button.link("https://forms.gle/mGW9hbGUUrNviBER8", "Chat-Mod (Discord)");
        Button helperBtn  = Button.link("https://forms.gle/Q1ww1T5W1TFfpVXaA", "Helper (Supporter)");
        Button mediaBtn   = Button.link("https://forms.gle/gcaWhWLtL2EZnwYo7", "Media");

        event.getChannel().sendMessageEmbeds(eb.build())
                .addActionRow(chatModBtn, helperBtn, mediaBtn)
                .queue();
        success(event, "Pannello candidature inviato.");
    }
}
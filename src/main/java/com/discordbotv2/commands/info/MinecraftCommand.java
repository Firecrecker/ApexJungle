package com.discordbotv2.commands.info;

import com.discordbotv2.commands.AbstractCommand;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.DefaultMemberPermissions;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.components.buttons.Button;

public class MinecraftCommand extends AbstractCommand {

    @Override public String name() { return "minecraft"; }
    @Override public String description() { return "Invia info su come entrare nel server Minecraft (solo admin)"; }
    @Override public String category() { return "Info"; }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .setDefaultPermissions(DefaultMemberPermissions.enabledFor(Permission.ADMINISTRATOR));
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("⛏️ Come entrare sul server Minecraft")
                .setColor(BOT_COLOR)
                .setDescription(
                        "ECCO L'IP E LA PORTA PER ENTRARE SUL SERVER MINECRAFT SIA DA JAVA CHE DA BEDROCK\n\n" +
                        "**JAVA** lagiungla.it\n" +
                        "**BEDROCK** lagiungla.it PORTA 23430\n\n" +
                        "**VERSIONE: 1.21.11**"
                )
                .setFooter("by DiscordBotV2");

        Button regBtn = Button.link("https://lagiungla.com/", "📖 Regolamento Minecraft");

        event.getChannel().sendMessageEmbeds(eb.build())
                .addActionRow(regBtn)
                .queue();
        success(event, "Info Minecraft inviate.");
    }
}
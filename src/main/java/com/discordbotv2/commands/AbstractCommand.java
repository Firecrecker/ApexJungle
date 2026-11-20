package com.discordbotv2.commands;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.awt.Color;

public abstract class AbstractCommand implements Command {

    protected static final Color PRIMARY = new Color(0x5865F2);
    protected static final Color BOT_COLOR = new Color(0x029602);
    protected static final Color SUCCESS = new Color(0x57F287);
    protected static final Color WARNING = new Color(0xFEE75C);
    protected static final Color DANGER  = new Color(0xED4245);

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description());
    }

    protected void replyEphemeral(SlashCommandInteractionEvent event, String content) {
        if (event.isAcknowledged()) {
            event.getHook().sendMessage(content).setEphemeral(true).queue();
        } else {
            event.reply(content).setEphemeral(true).queue();
        }
    }

    protected void replyEphemeral(SlashCommandInteractionEvent event, EmbedBuilder eb) {
        if (event.isAcknowledged()) {
            event.getHook().sendMessageEmbeds(eb.build()).setEphemeral(true).queue();
        } else {
            event.replyEmbeds(eb.build()).setEphemeral(true).queue();
        }
    }

    protected void reply(SlashCommandInteractionEvent event, String content) {
        if (event.isAcknowledged()) {
            event.getHook().sendMessage(content).queue();
        } else {
            event.reply(content).queue();
        }
    }

    protected void error(SlashCommandInteractionEvent event, String message) {
        replyEphemeral(event, "❌ " + message);
    }

    protected void success(SlashCommandInteractionEvent event, String message) {
        replyEphemeral(event, "✅ " + message);
    }
}
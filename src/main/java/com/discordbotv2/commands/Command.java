package com.discordbotv2.commands;

import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

public interface Command {

    String name();

    String description();

    default String category() {
        return "Generale";
    }

    SlashCommandData build();

    void execute(SlashCommandInteractionEvent event);
}
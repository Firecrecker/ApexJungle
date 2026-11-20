package com.discordbotv2.listeners;

import com.discordbotv2.commands.CommandManager;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SlashCommandListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(SlashCommandListener.class);

    private final CommandManager commandManager;

    public SlashCommandListener(CommandManager commandManager) {
        this.commandManager = commandManager;
    }

    @Override
    public void onSlashCommandInteraction(SlashCommandInteractionEvent event) {
        log.info("Evento slash ricevuto: /{} | user={}",
                event.getName(), event.getUser().getName());
        try {
            commandManager.dispatch(event);
        } catch (Exception e) {
            log.error("Errore nel dispatch del comando /{}", event.getName(), e);
        }
    }
}
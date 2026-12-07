package com.apexjungle.commands;

import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class CommandManager {

    private static final Logger log = LoggerFactory.getLogger(CommandManager.class);
    private static final Set<String> REMOVED_MUSIC_COMMANDS =
            Set.of("music-list", "play", "queue", "skip", "stop");

    private final Map<String, Command> commands = new HashMap<>();

    public void register(Command cmd) {
        commands.put(cmd.name().toLowerCase(), cmd);
        log.debug("Registrato comando: /{}", cmd.name());
    }

    private List<SlashCommandData> buildAll() {
        List<SlashCommandData> dataList = new ArrayList<>();
        for (Command cmd : commands.values()) {
            dataList.add(cmd.build());
        }
        return dataList;
    }

    public void publishGlobal(JDA jda) {
        jda.updateCommands().addCommands(buildAll())
                .addCommands(
                        Commands.message("Create a ticket from message"),
                        Commands.message("Pin message"),
                        Commands.user("Create a ticket for user"))
                .queue(
                ok -> {
                    log.info("Comandi pubblicati GLOBALMENTE: {}", commands.size());
                    removeLegacyMusicCommands(jda);
                },
                err -> log.error("Errore pubblicazione globale", err)
        );
    }

    private void removeLegacyMusicCommands(JDA jda) {
        jda.retrieveCommands().queue(
                remoteCommands -> remoteCommands.stream()
                        .filter(command -> REMOVED_MUSIC_COMMANDS.contains(
                                command.getName().toLowerCase(Locale.ROOT)))
                        .forEach(command -> command.delete().queue(
                                ignored -> log.info("Rimosso comando musica obsoleto: /{}",
                                        command.getName()),
                                error -> log.error("Errore rimozione comando musica obsoleto /{}",
                                        command.getName(), error))),
                error -> log.error("Errore controllo dei comandi globali obsoleti", error)
        );
    }

    public void publishToGuild(Guild guild) {
        guild.updateCommands().addCommands(buildAll()).queue(
                ok -> log.info("Comandi pubblicati su GUILD '{}' ({}): {}",
                        guild.getName(), guild.getId(), commands.size()),
                err -> log.error("Errore pubblicazione guild", err)
        );
    }

    public void clearGuildCommands(Guild guild) {
        guild.updateCommands().queue(
                ok -> log.info("Comandi locali rimossi da GUILD '{}' ({})",
                        guild.getName(), guild.getId()),
                err -> log.error("Errore rimozione comandi locali dalla guild '{}'",
                        guild.getId(), err)
        );
    }

    public void dispatch(SlashCommandInteractionEvent event) {
        Command cmd = commands.get(event.getName().toLowerCase());
        if (cmd == null) {
            event.reply("❌ Comando non trovato.").setEphemeral(true).queue();
            return;
        }
        try {
            cmd.execute(event);
        } catch (Exception e) {
            log.error("Errore eseguendo /{}", event.getName(), e);
            String msg = "❌ Errore: " + e.getMessage();
            if (event.isAcknowledged()) {
                event.getHook().sendMessage(msg).setEphemeral(true).queue();
            } else {
                event.reply(msg).setEphemeral(true).queue();
            }
        }
    }

    public Map<String, Command> getCommands() {
        return commands;
    }
}
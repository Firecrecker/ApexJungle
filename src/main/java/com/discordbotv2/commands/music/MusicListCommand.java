package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;

public final class MusicListCommand extends AbstractMusicCommand {

    private static final Logger log = LoggerFactory.getLogger(MusicListCommand.class);
    private static final int DISPLAY_LIMIT = 20;

    @Override
    public String name() {
        return "music-list";
    }

    @Override
    public String description() {
        return "Mostra i file audio caricati sul server";
    }

    @Override
    public String category() {
        return "Musica";
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        if (requireMusicRole(event) == null) {
            return;
        }

        List<String> files;
        try {
            files = Bot.get().music().availableFiles();
        } catch (IOException error) {
            log.error("Impossibile leggere la libreria musicale", error);
            this.error(event, "Non riesco a leggere la cartella musicale.");
            return;
        }

        if (files.isEmpty()) {
            reply(event, "La cartella musicale è vuota. Carica i file audio nella cartella `music` del server.");
            return;
        }

        StringBuilder message = new StringBuilder("🎵 File disponibili:\n");
        int displayed = 0;
        for (String file : files) {
            if (displayed == DISPLAY_LIMIT) {
                break;
            }
            String entry = "• `" + file.replace("`", "\\`") + "`\n";
            if (message.length() + entry.length() > 1_800) {
                break;
            }
            message.append(entry);
            displayed++;
        }
        if (files.size() > displayed) {
            message.append("… e altri ").append(files.size() - displayed).append(" file.");
        }
        reply(event, message.toString());
    }
}

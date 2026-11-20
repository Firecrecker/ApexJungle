package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import com.discordbotv2.services.music.MusicService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;

import java.util.stream.Collectors;

public final class PlayCommand extends AbstractMusicCommand {

    @Override
    public String name() {
        return "play";
    }

    @Override
    public String description() {
        return "Riproduce un file audio caricato sul server";
    }

    @Override
    public String category() {
        return "Musica";
    }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "query", "Nome completo o parte del nome del file audio", true);
    }

    @Override
    public void execute(SlashCommandInteractionEvent event) {
        Guild guild = requireMusicRole(event);
        if (guild == null) {
            return;
        }

        Member member = event.getMember();
        AudioChannel channel = member.getVoiceState().getChannel();
        if (channel == null) {
            error(event, "Entra prima in un canale vocale.");
            return;
        }
        if (!guild.getSelfMember().hasPermission(channel, Permission.VOICE_CONNECT, Permission.VOICE_SPEAK)) {
            error(event, "Non ho i permessi per entrare e parlare in quel canale.");
            return;
        }

        String query = event.getOption("query").getAsString().trim();
        if (query.isEmpty()) {
            error(event, "Scrivi il nome di un file audio presente nella cartella music.");
            return;
        }

        event.deferReply(false).queue();
        Bot.get().music().play(guild, member, channel, query, event.getChannel(), result -> {
            String message = result.message();
            if (result.status() == MusicService.PlayStatus.AMBIGUOUS) {
                String suggestions = result.candidates().stream()
                        .map(filename -> "`" + filename + "`")
                        .collect(Collectors.joining(", "));
                message += " File corrispondenti: " + suggestions + ".";
            }
            reply(event, message);
        });
    }
}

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

public final class PlayCommand extends AbstractMusicCommand {

    private static final String YOUTUBE_SEARCH_PREFIX = "ytsearch:";

    @Override
    public String name() {
        return "play";
    }

    @Override
    public String description() {
        return "Riproduce una traccia o una playlist tramite il nodo Lavalink";
    }

    @Override
    public String category() {
        return "Musica";
    }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "query", "Titolo o URL supportato dal nodo Lavalink", true);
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

        MusicService music = Bot.get().music();
        String availabilityError = music.availabilityError();
        if (availabilityError != null) {
            error(event, availabilityError);
            return;
        }
        AudioChannel botChannel = guild.getSelfMember().getVoiceState().getChannel();
        if (botChannel != null && !botChannel.getId().equals(channel.getId())) {
            error(event, "Sono già collegato a un altro canale vocale in questo server.");
            return;
        }

        String query = event.getOption("query").getAsString().trim();
        if (query.isEmpty()) {
            error(event, "Inserisci il titolo di un brano o un URL supportato dal nodo Lavalink.");
            return;
        }
        String identifier = query.startsWith("https://") || query.startsWith("http://")
                ? query
                : YOUTUBE_SEARCH_PREFIX + query;

        event.deferReply(false).queue();
        music.play(guild, member, channel, identifier, event.getChannel(), result -> {
            switch (result.status()) {
                case STARTED -> reply(event, "🎶 In riproduzione: **" + result.title() + "**");
                case QUEUED -> reply(event, "➕ Aggiunto alla coda: **" + result.title() + "**");
                case PLAYLIST_STARTED -> reply(event, "🎶 Avvio playlist: **" + result.title()
                        + "** (" + result.count() + " brani)");
                case PLAYLIST_QUEUED -> reply(event, "➕ Playlist aggiunta alla coda: **" + result.title()
                        + "** (" + result.count() + " brani)");
                case NOT_FOUND -> reply(event, "❌ " + result.message());
                case CANCELLED, UNAVAILABLE, FAILED -> reply(event, "❌ " + result.message());
            }
        });
    }
}

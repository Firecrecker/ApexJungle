package com.discordbotv2.commands.music;

import com.discordbotv2.Bot;
import com.discordbotv2.services.music.GuildMusicManager;
import com.discordbotv2.services.music.MusicService;
import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.channel.middleman.AudioChannel;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import net.dv8tion.jda.api.interactions.commands.build.Commands;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

public final class PlayCommand extends AbstractMusicCommand {

    private static final Logger log = LoggerFactory.getLogger(PlayCommand.class);
    private static final int MAX_PLAYLIST_TRACKS = 100;

    @Override
    public String name() {
        return "play";
    }

    @Override
    public String description() {
        return "Riproduce una canzone o una playlist da YouTube";
    }

    @Override
    public String category() {
        return "Musica";
    }

    @Override
    public SlashCommandData build() {
        return Commands.slash(name(), description())
                .addOption(OptionType.STRING, "query", "Titolo, URL o playlist YouTube", true);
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
        if (!music.connect(guild, channel)) {
            error(event, "Sono già collegato a un altro canale vocale in questo server.");
            return;
        }

        String query = event.getOption("query").getAsString().trim();
        String identifier = query.startsWith("https://") || query.startsWith("http://")
                ? query
                : YoutubeAudioSourceManager.SEARCH_PREFIX + query;

        event.deferReply().queue();
        music.loadItem(guild, identifier, new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                announceQueued(event, music.forGuild(guild), track);
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                List<AudioTrack> tracks = playlist.getTracks();
                if (tracks.isEmpty()) {
                    replyEphemeral(event, "❌ La playlist non contiene brani riproducibili.");
                    return;
                }
                if (playlist.isSearchResult()) {
                    announceQueued(event, music.forGuild(guild), tracks.get(0));
                    return;
                }

                int tracksToQueue = Math.min(tracks.size(), MAX_PLAYLIST_TRACKS);
                boolean started = false;
                GuildMusicManager manager = music.forGuild(guild);
                for (int i = 0; i < tracksToQueue; i++) {
                    started |= manager.scheduler().queue(tracks.get(i));
                }
                String message = (started ? "🎶 Avvio playlist" : "➕ Playlist aggiunta alla coda")
                        + ": **" + playlist.getName() + "** (" + tracksToQueue + " brani)";
                if (tracksToQueue < tracks.size()) {
                    message += ". Ho limitato la coda ai primi " + MAX_PLAYLIST_TRACKS + " brani.";
                }
                reply(event, message);
            }

            @Override
            public void noMatches() {
                reply(event, "❌ Non ho trovato brani corrispondenti su YouTube.");
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                log.warn("Caricamento brano fallito in guild {}", guild.getId(), exception);
                replyEphemeral(event, "❌ Non sono riuscito a caricare il brano. Prova con un altro titolo o URL.");
            }
        });
    }

    private void announceQueued(SlashCommandInteractionEvent event,
                                GuildMusicManager manager,
                                AudioTrack track) {
        boolean started = manager.scheduler().queue(track);
        String message = (started ? "🎶 In riproduzione" : "➕ Aggiunto alla coda")
                + ": **" + track.getInfo().title + "**";
        reply(event, message);
    }
}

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
        if (guild.getAudioManager().isConnected()
                && !guild.getAudioManager().getConnectedChannel().getId().equals(channel.getId())) {
            error(event, "Sono già collegato a un altro canale vocale in questo server.");
            return;
        }

        String query = event.getOption("query").getAsString().trim();
        if (query.isEmpty()) {
            error(event, "Inserisci il titolo di un brano o un URL YouTube.");
            return;
        }
        String identifier = query.startsWith("https://") || query.startsWith("http://")
                ? query
                : YoutubeAudioSourceManager.SEARCH_PREFIX + query;

        long playbackEpoch = music.playbackEpoch(guild);
        event.deferReply().queue();
        music.loadItem(guild, identifier, new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                announceQueued(event, guild, channel, playbackEpoch, music, track);
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                List<AudioTrack> tracks = playlist.getTracks();
                if (tracks.isEmpty()) {
                    replyEphemeral(event, "❌ La playlist non contiene brani riproducibili.");
                    return;
                }
                if (playlist.isSearchResult()) {
                    announceQueued(event, guild, channel, playbackEpoch, music, tracks.get(0));
                    return;
                }

                if (!connectForPlayback(event, guild, channel, playbackEpoch, music)) {
                    return;
                }
                int tracksToQueue = Math.min(tracks.size(), MAX_PLAYLIST_TRACKS);
                boolean started = false;
                GuildMusicManager manager = music.forGuild(guild);
                manager.setFeedbackChannel(event.getChannel());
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
                replyEphemeral(event, "❌ Questo contenuto non è accessibile: potrebbe richiedere l'accesso a YouTube "
                        + "o non essere disponibile. Prova con un brano pubblico o un altro URL.");
            }
        });
    }

    private void announceQueued(SlashCommandInteractionEvent event,
                                Guild guild,
                                AudioChannel channel,
                                long playbackEpoch,
                                MusicService music,
                                AudioTrack track) {
        if (!connectForPlayback(event, guild, channel, playbackEpoch, music)) {
            return;
        }
        GuildMusicManager manager = music.forGuild(guild);
        manager.setFeedbackChannel(event.getChannel());
        boolean started = manager.scheduler().queue(track);
        String message = (started ? "🎶 In riproduzione" : "➕ Aggiunto alla coda")
                + ": **" + track.getInfo().title + "**";
        reply(event, message);
    }

    private boolean connectForPlayback(SlashCommandInteractionEvent event,
                                       Guild guild,
                                       AudioChannel requestedChannel,
                                       long playbackEpoch,
                                       MusicService music) {
        if (!music.isPlaybackEpochCurrent(guild, playbackEpoch)) {
            replyEphemeral(event, "La richiesta è stata annullata perché la musica è stata fermata.");
            return false;
        }
        AudioChannel currentChannel = event.getMember().getVoiceState().getChannel();
        if (currentChannel == null || !currentChannel.getId().equals(requestedChannel.getId())) {
            replyEphemeral(event, "Rimani nel canale vocale mentre carico il brano.");
            return false;
        }
        if (!guild.getSelfMember().hasPermission(requestedChannel,
                Permission.VOICE_CONNECT, Permission.VOICE_SPEAK)) {
            replyEphemeral(event, "Non ho i permessi per entrare e parlare in quel canale.");
            return false;
        }
        if (!music.connect(guild, requestedChannel)) {
            replyEphemeral(event, "Sono già collegato a un altro canale vocale in questo server.");
            return false;
        }
        return true;
    }
}

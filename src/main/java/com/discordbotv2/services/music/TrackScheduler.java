package com.discordbotv2.services.music;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;

public final class TrackScheduler extends AudioEventAdapter {

    private final AudioPlayer player;
    private final LinkedBlockingQueue<AudioTrack> queue = new LinkedBlockingQueue<>();

    TrackScheduler(AudioPlayer player) {
        this.player = player;
        player.addListener(this);
    }

    public synchronized boolean queue(AudioTrack track) {
        if (player.startTrack(track, true)) {
            return true;
        }
        queue.offer(track);
        return false;
    }

    public synchronized boolean isPlaying() {
        return player.getPlayingTrack() != null;
    }

    public synchronized AudioTrack skip() {
        if (player.getPlayingTrack() == null) {
            return null;
        }
        AudioTrack next = queue.poll();
        if (next == null) {
            player.stopTrack();
        } else {
            player.startTrack(next, false);
        }
        return next;
    }

    public synchronized AudioTrack currentTrack() {
        return player.getPlayingTrack();
    }

    public synchronized int queuedTrackCount() {
        return queue.size();
    }

    public synchronized List<AudioTrack> queuedTracks(int limit) {
        List<AudioTrack> tracks = new ArrayList<>(limit);
        for (AudioTrack track : queue) {
            if (tracks.size() == limit) {
                break;
            }
            tracks.add(track);
        }
        return tracks;
    }

    @Override
    public synchronized void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason endReason) {
        if (endReason.mayStartNext) {
            AudioTrack next = queue.poll();
            if (next != null) {
                player.startTrack(next, false);
            }
        }
    }

    void clear() {
        queue.clear();
        player.stopTrack();
    }
}

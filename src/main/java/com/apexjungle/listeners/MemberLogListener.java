package com.apexjungle.listeners;

import com.apexjungle.services.EventLogService;
import net.dv8tion.jda.api.events.guild.GuildAuditLogEntryCreateEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberJoinEvent;
import net.dv8tion.jda.api.events.guild.member.GuildMemberRemoveEvent;
import net.dv8tion.jda.api.events.guild.voice.GuildVoiceUpdateEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

/** Ban, timeout, nickname e ruoli arrivano dal registro di controllo, che indica anche l'autore. */
public class MemberLogListener extends ListenerAdapter {

    private final EventLogService eventLog;

    public MemberLogListener(EventLogService eventLog) {
        this.eventLog = eventLog;
    }

    @Override
    public void onGuildMemberJoin(GuildMemberJoinEvent event) {
        eventLog.memberJoined(event.getMember());
    }

    @Override
    public void onGuildMemberRemove(GuildMemberRemoveEvent event) {
        eventLog.memberLeft(event.getGuild(), event.getUser());
    }

    @Override
    public void onGuildAuditLogEntryCreate(GuildAuditLogEntryCreateEvent event) {
        eventLog.auditEntry(event.getGuild(), event.getEntry());
    }

    @Override
    public void onGuildVoiceUpdate(GuildVoiceUpdateEvent event) {
        eventLog.voiceChanged(event.getMember(), event.getChannelLeft(), event.getChannelJoined());
    }
}

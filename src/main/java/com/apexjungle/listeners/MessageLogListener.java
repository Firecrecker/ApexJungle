package com.apexjungle.listeners;

import com.apexjungle.services.EventLogService;
import net.dv8tion.jda.api.events.message.MessageBulkDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.events.message.MessageUpdateEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class MessageLogListener extends ListenerAdapter {

    private final EventLogService eventLog;

    public MessageLogListener(EventLogService eventLog) {
        this.eventLog = eventLog;
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (event.isFromGuild()) eventLog.remember(event.getGuildChannel(), event.getMessage());
    }

    @Override
    public void onMessageUpdate(MessageUpdateEvent event) {
        if (event.isFromGuild()) eventLog.messageEdited(event.getGuildChannel(), event.getMessage());
    }

    @Override
    public void onMessageDelete(MessageDeleteEvent event) {
        if (event.isFromGuild()) eventLog.messageDeleted(event.getGuildChannel(), event.getMessageId());
    }

    @Override
    public void onMessageBulkDelete(MessageBulkDeleteEvent event) {
        eventLog.messagesBulkDeleted(event.getChannel(), event.getMessageIds());
    }
}

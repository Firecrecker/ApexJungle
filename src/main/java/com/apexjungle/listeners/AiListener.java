package com.apexjungle.listeners;

import com.apexjungle.services.AiService;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;

public class AiListener extends ListenerAdapter {

    private final AiService ai;

    public AiListener(AiService ai) {
        this.ai = ai;
    }

    @Override
    public void onMessageReceived(MessageReceivedEvent event) {
        if (event.isFromGuild()) ai.messageReceived(event.getGuildChannel(), event.getMessage());
    }
}

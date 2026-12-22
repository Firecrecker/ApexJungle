package com.apexjungle.services;

import com.apexjungle.database.dao.TicketDAO;
import net.dv8tion.jda.api.entities.channel.Channel;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.ThreadChannel;
import net.dv8tion.jda.api.entities.channel.middleman.GuildMessageChannel;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.function.Predicate;

/** Riconosce i canali ticket (e i loro thread), le cui conversazioni private non vanno nei log. */
public class TicketChannelFilter implements Predicate<GuildMessageChannel> {

    private static final Logger log = LoggerFactory.getLogger(TicketChannelFilter.class);

    private final TicketDAO ticketDAO;
    private final Predicate<TextChannel> unregisteredTicket;

    /** @param unregisteredTicket riconosce i ticket senza una riga nel database */
    public TicketChannelFilter(TicketDAO ticketDAO, Predicate<TextChannel> unregisteredTicket) {
        this.ticketDAO = ticketDAO;
        this.unregisteredTicket = unregisteredTicket;
    }

    @Override
    public boolean test(GuildMessageChannel channel) {
        Channel base = channel instanceof ThreadChannel thread ? thread.getParentChannel() : channel;
        try {
            if (ticketDAO.findByChannel(base.getId()).isPresent()) return true;
        } catch (SQLException error) {
            log.error("Impossibile verificare il canale {}: evento non registrato", base.getId(), error);
            return true;
        }
        return base instanceof TextChannel text && unregisteredTicket.test(text);
    }
}

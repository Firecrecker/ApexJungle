package com.apexjungle.services;

import com.apexjungle.database.Database;
import com.apexjungle.database.dao.TicketDAO;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.entities.channel.concrete.ThreadChannel;
import net.dv8tion.jda.api.entities.channel.unions.IThreadContainerUnion;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicketChannelFilterTest {

    @TempDir
    Path tempDirectory;

    private static TextChannel channel(String id) {
        return FakeDiscord.stub(TextChannel.class, Map.of("getId", args -> id));
    }

    private static ThreadChannel threadIn(String parentId) {
        IThreadContainerUnion parent = FakeDiscord.stub(IThreadContainerUnion.class,
                Map.of("getId", args -> parentId));
        return FakeDiscord.stub(ThreadChannel.class, Map.of("getId", args -> "999",
                "getParentChannel", args -> parent));
    }

    @Test
    void ticketsTheirThreadsAndClosedTicketsAreRecognised() throws Exception {
        Database database = new Database(tempDirectory.resolve("tickets.db").toString());
        TicketDAO tickets = new TicketDAO(database.getDataSource());
        TicketChannelFilter filter = new TicketChannelFilter(tickets, legacy -> legacy.getId().equals("30"));
        try {
            tickets.create("guild", "10", "user", "altro");
            tickets.create("guild", "20", "user", "altro");
            tickets.closeTicket("20", "staff");

            assertTrue(filter.test(channel("10")));
            assertTrue(filter.test(channel("20")));
            assertTrue(filter.test(threadIn("10")));
            assertTrue(filter.test(channel("30")));
            assertFalse(filter.test(channel("40")));
            assertFalse(filter.test(threadIn("40")));
        } finally {
            database.close();
        }
        assertTrue(filter.test(channel("40")), "Se il database non risponde il contenuto non va esposto");
    }
}

package com.apexjungle.database.dao;

import com.apexjungle.database.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;

class GuildDAOTest {

    @TempDir
    Path tempDirectory;

    @Test
    void concurrentFirstAccessCreatesTheGuildOnce() throws Exception {
        Database database = new Database(tempDirectory.resolve("guilds.db").toString());
        var pool = Executors.newFixedThreadPool(4);
        try {
            GuildDAO guilds = new GuildDAO(database.getDataSource());
            for (int round = 0; round < 25; round++) {
                String guildId = "guild-" + round;
                CyclicBarrier start = new CyclicBarrier(4);
                List<Future<String>> futures = new ArrayList<>();
                for (int i = 0; i < 4; i++) {
                    futures.add(pool.submit(() -> {
                        start.await();
                        return guilds.getOrCreate(guildId).id();
                    }));
                }
                for (Future<String> future : futures) assertEquals(guildId, future.get());
            }
        } finally {
            pool.shutdownNow();
            database.close();
        }
    }
}

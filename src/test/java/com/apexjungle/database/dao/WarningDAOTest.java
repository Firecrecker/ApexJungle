package com.apexjungle.database.dao;

import com.apexjungle.database.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.sqlite.SQLiteDataSource;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

class WarningDAOTest {

    @TempDir
    Path tempDirectory;

    @Test
    void addReturnsTheIdOfTheInsertedRowEvenWhenConnectionsAreNotReused() throws Exception {
        String databasePath = tempDirectory.resolve("warnings.db").toString();
        new Database(databasePath).close();
        // Apre una connessione nuova a ogni richiesta, come può fare il pool sotto carico.
        SQLiteDataSource dataSource = new SQLiteDataSource();
        dataSource.setUrl("jdbc:sqlite:" + databasePath);

        WarningDAO warnings = new WarningDAO(dataSource);
        long id = warnings.add("guild", "user", "mod", "motivo");

        assertEquals(warnings.listActive("guild", "user").get(0).id(), id);
    }
}

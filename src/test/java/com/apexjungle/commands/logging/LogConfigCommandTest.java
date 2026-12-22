package com.apexjungle.commands.logging;

import com.apexjungle.database.model.LogEventType;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.interactions.commands.Command;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LogConfigCommandTest {

    @Test
    void everyEventTypeCanBeConfiguredByAdministratorsOnly() {
        var data = new LogConfigCommand().build();
        assertEquals("logconfig", data.getName());
        assertTrue(data.isGuildOnly());
        assertEquals(Permission.ADMINISTRATOR.getRawValue(), data.getDefaultPermissions().getPermissionsRaw());
        assertEquals(List.of("canale", "evento", "contenuti", "mostra", "disattiva"),
                data.getSubcommands().stream().map(SubcommandData::getName).toList());
        assertEquals(Arrays.stream(LogEventType.values()).map(Enum::name).toList(),
                data.getSubcommands().get(1).getOptions().get(0).getChoices().stream()
                        .map(Command.Choice::getAsString).toList());
    }
}

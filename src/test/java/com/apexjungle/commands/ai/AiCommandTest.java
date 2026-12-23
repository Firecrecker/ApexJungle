package com.apexjungle.commands.ai;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AiCommandTest {

    @Test
    void subcommandsAreForAdministratorsOnly() {
        var data = new AiCommand().build();
        assertEquals("ai", data.getName());
        assertTrue(data.isGuildOnly());
        assertEquals(Permission.ADMINISTRATOR.getRawValue(), data.getDefaultPermissions().getPermissionsRaw());
        assertEquals(List.of("attiva", "disattiva", "canale", "limite", "mostra"),
                data.getSubcommands().stream().map(SubcommandData::getName).toList());
    }
}

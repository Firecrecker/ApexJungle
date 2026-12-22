package com.apexjungle.commands.welcome;

import com.apexjungle.database.model.WelcomeFeature;
import com.apexjungle.services.WelcomeService;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.interactions.commands.Command;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import net.dv8tion.jda.api.interactions.components.text.TextInput;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WelcomeCommandTest {

    @Test
    void subcommandsAreForAdministratorsOnly() {
        var data = new WelcomeCommand().build();
        assertEquals("welcome", data.getName());
        assertTrue(data.isGuildOnly());
        assertEquals(Permission.ADMINISTRATOR.getRawValue(), data.getDefaultPermissions().getPermissionsRaw());
        assertEquals(List.of("canale", "messaggio", "ruolo", "attiva", "disattiva", "test", "mostra"),
                data.getSubcommands().stream().map(SubcommandData::getName).toList());

        var type = data.getSubcommands().get(1).getOptions().get(0);
        assertFalse(type.isRequired());
        assertEquals(List.of("WELCOME", "GOODBYE"),
                type.getChoices().stream().map(Command.Choice::getAsString).toList());
        assertEquals(List.of("WELCOME", "GOODBYE", "AUTOROLE"),
                data.getSubcommands().get(3).getOptions().get(0).getChoices().stream()
                        .map(Command.Choice::getAsString).toList());
    }

    @Test
    void theMessageWindowStartsFromTheCurrentText() {
        assertEquals("Ciao", input("Ciao").getValue());
        assertFalse(input(null).getValue().isBlank());
        assertEquals(WelcomeService.MAX_MESSAGE_LENGTH, input("x".repeat(3000)).getValue().length());
        assertEquals("welcome:message:GOODBYE",
                WelcomeCommand.messageModal(WelcomeFeature.GOODBYE, "a").getId());
    }

    private static TextInput input(String current) {
        return (TextInput) WelcomeCommand.messageModal(WelcomeFeature.WELCOME, current)
                .getComponents().get(0).getComponents().get(0);
    }
}

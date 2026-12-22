package com.apexjungle.commands.giveaway;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GiveawayCommandTest {

    @Test
    void subcommandsRequireManageServer() {
        var data = new GiveawayCommand().build();
        assertEquals("giveaway", data.getName());
        assertTrue(data.isGuildOnly());
        assertEquals(Permission.MANAGE_SERVER.getRawValue(), data.getDefaultPermissions().getPermissionsRaw());
        assertEquals(List.of("create", "end", "reroll"),
                data.getSubcommands().stream().map(SubcommandData::getName).toList());
        assertEquals(List.of("premio", "durata", "vincitori", "canale"),
                data.getSubcommands().get(0).getOptions().stream().map(OptionData::getName).toList());
    }
}

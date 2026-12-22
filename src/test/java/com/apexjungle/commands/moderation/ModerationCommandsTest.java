package com.apexjungle.commands.moderation;

import com.apexjungle.commands.Command;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.interactions.commands.build.OptionData;
import net.dv8tion.jda.api.interactions.commands.build.SlashCommandData;
import net.dv8tion.jda.api.interactions.commands.build.SubcommandData;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ModerationCommandsTest {

    private static final List<Command> COMMANDS = List.of(new WarnCommand(), new WarningsCommand(),
            new ClearWarnsCommand(), new TimeoutCommand(), new KickCommand(), new BanCommand(),
            new UnbanCommand(), new PurgeCommand(), new ModLogsCommand(), new CaseCommand(),
            new ModConfigCommand());

    private static SlashCommandData data(String name) {
        return COMMANDS.stream().filter(command -> command.name().equals(name))
                .findFirst().orElseThrow().build();
    }

    private static String options(String name) {
        return data(name).getOptions().stream()
                .map(option -> option.getName() + (option.isRequired() ? "!" : "?"))
                .collect(Collectors.joining(" "));
    }

    @Test
    void publishedSignaturesMatchTheSpecification() {
        Map.ofEntries(
                Map.entry("warn", "utente! motivo?"),
                Map.entry("warnings", "utente!"),
                Map.entry("clearwarns", "utente!"),
                Map.entry("timeout", "utente! durata! motivo?"),
                Map.entry("kick", "utente! motivo?"),
                Map.entry("ban", "utente! motivo? giorni_messaggi_da_cancellare?"),
                Map.entry("unban", "utente!"),
                Map.entry("purge", "quantità! utente?"),
                Map.entry("modlogs", "utente!"),
                Map.entry("case", "id!"),
                Map.entry("modconfig", "")
        ).forEach((name, expected) -> assertEquals(expected, options(name), name));
        assertEquals(List.of("canale", "mostra", "disattiva"), data("modconfig").getSubcommands().stream()
                .map(SubcommandData::getName).toList());
    }

    @Test
    void commandsAreHiddenFromMembersWithoutTheRightPermission() {
        Map<String, Permission> special = Map.of("kick", Permission.KICK_MEMBERS,
                "ban", Permission.BAN_MEMBERS, "unban", Permission.BAN_MEMBERS,
                "purge", Permission.MESSAGE_MANAGE, "modconfig", Permission.ADMINISTRATOR);
        for (Command command : COMMANDS) {
            SlashCommandData data = command.build();
            Permission expected = special.getOrDefault(command.name(), Permission.MODERATE_MEMBERS);
            assertEquals(expected.getRawValue(),
                    data.getDefaultPermissions().getPermissionsRaw(), command.name());
            assertTrue(data.isGuildOnly(), command.name());
        }
    }

    @Test
    void numericLimitsAreEnforcedByDiscord() {
        OptionData amount = data("purge").getOptions().get(0);
        assertEquals(1L, amount.getMinValue().longValue());
        assertEquals(100L, amount.getMaxValue().longValue());
        OptionData days = data("ban").getOptions().get(2);
        assertEquals(0L, days.getMinValue().longValue());
        assertEquals(7L, days.getMaxValue().longValue());
    }
}

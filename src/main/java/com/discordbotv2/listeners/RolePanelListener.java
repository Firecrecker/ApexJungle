package com.discordbotv2.listeners;

import com.discordbotv2.Bot;
import com.discordbotv2.panels.PanelOption;
import com.discordbotv2.panels.PanelRepository;
import com.discordbotv2.panels.PanelService;
import com.discordbotv2.panels.RolePanel;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.events.interaction.ModalInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.components.ActionRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class RolePanelListener extends ListenerAdapter {

    private static final Logger log = LoggerFactory.getLogger(RolePanelListener.class);
    private final PanelService service = new PanelService();

    @Override
    public void onModalInteraction(ModalInteractionEvent event) {
        if (!event.getModalId().equals("setup:colors")
                && !event.getModalId().equals("setup:games")) return;

        if (event.getGuild() == null || event.getMember() == null) {
            event.reply("❌ Questo pannello può essere configurato solo in un server.")
                    .setEphemeral(true).queue();
            return;
        }
        if (!event.getMember().hasPermission(Permission.ADMINISTRATOR)
                && !event.getMember().hasPermission(Permission.MANAGE_ROLES)) {
            event.reply("❌ Permessi insufficienti per configurare il pannello.")
                    .setEphemeral(true).queue();
            return;
        }

        event.deferReply(true).queue();

        String type = event.getModalId().equals("setup:colors")
                ? PanelService.TYPE_COLORS
                : PanelService.TYPE_GAMES;
        String inputId = type.equals(PanelService.TYPE_COLORS) ? "color_options" : "game_options";
        String input = event.getValue(inputId) != null
                ? event.getValue(inputId).getAsString()
                : "";

        CompletableFuture.runAsync(() -> {
            List<PanelOption> options = new ArrayList<>();
            List<String> errors = service.validateAndParse(event.getGuild(), type, input, options);
            if (!errors.isEmpty()) {
                event.getHook().sendMessage("❌ Configurazione non valida:\n• "
                                + String.join("\n• ", errors))
                        .setEphemeral(true).queue();
                return;
            }

            String title = type.equals(PanelService.TYPE_COLORS)
                    ? "🎨 Scegli il tuo colore"
                    : "🎮 Scegli i tuoi giochi";
            String description = type.equals(PanelService.TYPE_COLORS)
                    ? "Seleziona un solo colore dal menu. Scegliendone uno nuovo, il colore precedente verrà rimosso."
                    : "Premi un pulsante per aggiungere o rimuovere il ruolo del gioco.";
            try {
                PanelRepository repository = Bot.get().panels();
                RolePanel panel = repository.savePanel(
                        event.getGuild().getId(),
                        event.getChannel().getId(),
                        type,
                        title,
                        description,
                        options
                );
                publishSetupPanel(event, panel);
            } catch (SQLException e) {
                log.error("Errore salvataggio pannello {}", type, e);
                event.getHook().sendMessage("❌ Database non disponibile. La configurazione non è stata salvata.")
                        .setEphemeral(true).queue();
            }
        });
    }

    private void publishSetupPanel(ModalInteractionEvent event, RolePanel panel) {
        TextChannel channel = event.getGuild().getTextChannelById(
                panel.channelId() != null ? panel.channelId() : event.getChannel().getId());
        if (channel == null) {
            event.getHook().sendMessage("❌ Il canale per il pannello non è disponibile.")
                    .setEphemeral(true).queue();
            return;
        }

        var embed = service.buildEmbed(panel).build();
        List<ActionRow> components = service.buildComponents(panel);

        if (panel.messageId() != null && !panel.messageId().isBlank()) {
            channel.retrieveMessageById(panel.messageId()).queue(
                    message -> message.editMessageEmbeds(embed)
                            .setComponents(components)
                            .queue(
                                    edited -> event.getHook()
                                            .sendMessage("✅ Pannello " +
                                                    (panel.type().equals(PanelService.TYPE_COLORS)
                                                            ? "colori" : "giochi") +
                                                    " aggiornato.")
                                            .setEphemeral(true).queue(),
                                    error -> event.getHook()
                                            .sendMessage("❌ Impossibile aggiornare il pannello esistente.")
                                            .setEphemeral(true).queue()
                            ),
                    error -> sendNewSetupPanel(channel, panel, event)
            );
        } else {
            sendNewSetupPanel(channel, panel, event);
        }
    }

    private void sendNewSetupPanel(TextChannel channel, RolePanel panel,
                                   ModalInteractionEvent event) {
        channel.sendMessageEmbeds(service.buildEmbed(panel).build())
                .setComponents(service.buildComponents(panel))
                .queue(
                        sent -> {
                            try {
                                Bot.get().panels().updateMessage(panel.id(), channel.getId(), sent.getId());
                                event.getHook().sendMessage("✅ Pannello " +
                                                (panel.type().equals(PanelService.TYPE_COLORS)
                                                        ? "colori" : "giochi") +
                                                " creato.")
                                        .setEphemeral(true).queue();
                            } catch (SQLException e) {
                                log.error("Errore salvataggio riferimento messaggio pannello", e);
                                event.getHook().sendMessage("❌ Pannello inviato, ma il riferimento non è stato salvato.")
                                        .setEphemeral(true).queue();
                            }
                        },
                        error -> event.getHook()
                                .sendMessage("❌ Impossibile inviare il pannello.")
                                .setEphemeral(true).queue()
                );
    }

    @Override
    public void onStringSelectInteraction(StringSelectInteractionEvent event) {
        String componentId = event.getComponentId();
        if (!componentId.startsWith("panel:colors:")) return;
        if (event.getGuild() == null || event.getMember() == null) return;

        event.deferReply(true).queue();

        String panelId = componentId.substring("panel:colors:".length());
        String selectedRoleId = event.getValues().isEmpty() ? null : event.getValues().get(0);

        CompletableFuture.runAsync(() -> {
            try {
                RolePanel panel = Bot.get().panels().findById(panelId);
                if (panel == null || !panel.guildId().equals(event.getGuild().getId())
                        || !panel.type().equals(PanelService.TYPE_COLORS)) {
                    event.getHook().sendMessage("❌ Configurazione pannello non trovata.")
                            .setEphemeral(true).queue();
                    return;
                }
                PanelOption selected = panel.options().stream()
                        .filter(option -> option.roleId().equals(selectedRoleId))
                        .findFirst().orElse(null);
                if (selected == null) {
                    event.getHook().sendMessage("❌ Il colore selezionato non appartiene a questa configurazione.")
                            .setEphemeral(true).queue();
                    return;
                }

                Guild guild = event.getGuild();
                Role selectedRole = guild.getRoleById(selected.roleId());
                if (selectedRole == null) {
                    event.getHook().sendMessage("❌ Il ruolo colore non è più disponibile.")
                            .setEphemeral(true).queue();
                    return;
                }
                if (!service.canManageRole(guild, selectedRole)) {
                    event.getHook().sendMessage("❌ Il bot non può gestire questo ruolo.")
                            .setEphemeral(true).queue();
                    return;
                }

                Member member = event.getMember();
                if (member.getRoles().contains(selectedRole)
                        && panel.options().stream()
                        .filter(option -> member.getRoles().stream()
                                .anyMatch(role -> role.getId().equals(option.roleId())))
                        .count() == 1) {
                    event.getHook().sendMessage("ℹ️ Hai già il colore " + selected.label() + ".")
                            .setEphemeral(true).queue();
                    return;
                }

                List<Role> removeRoles = new ArrayList<>();
                for (PanelOption option : panel.options()) {
                    Role role = guild.getRoleById(option.roleId());
                    if (role != null && member.getRoles().contains(role)
                            && !role.getId().equals(selectedRole.getId())) {
                        removeRoles.add(role);
                    }
                }

                guild.modifyMemberRoles(member,
                                Collections.singletonList(selectedRole),
                                removeRoles)
                        .queue(
                                success -> event.getHook()
                                        .sendMessage("✅ Colore cambiato in " + selected.label() + ".")
                                        .setEphemeral(true).queue(),
                                error -> {
                                    log.warn("Errore cambio colore per {}: {}", member.getId(), error.getMessage());
                                    event.getHook().sendMessage("❌ Impossibile modificare i ruoli.")
                                            .setEphemeral(true).queue();
                                }
                        );
            } catch (SQLException e) {
                log.error("Errore lettura pannello colori", e);
                event.getHook().sendMessage("❌ Database non disponibile.")
                        .setEphemeral(true).queue();
            }
        });
    }

    @Override
    public void onButtonInteraction(ButtonInteractionEvent event) {
        String componentId = event.getComponentId();
        if (!componentId.startsWith("panel:games:")) return;
        if (event.getGuild() == null || event.getMember() == null) return;

        event.deferReply(true).queue();

        String[] parts = componentId.split(":", -1);
        if (parts.length != 4) {
            event.getHook().sendMessage("❌ Interazione pannello non valida.")
                    .setEphemeral(true).queue();
            return;
        }
        String panelId = parts[2];
        String roleId = parts[3];

        CompletableFuture.runAsync(() -> {
            try {
                RolePanel panel = Bot.get().panels().findById(panelId);
                if (panel == null || !panel.guildId().equals(event.getGuild().getId())
                        || !panel.type().equals(PanelService.TYPE_GAMES)) {
                    event.getHook().sendMessage("❌ Configurazione pannello non trovata.")
                            .setEphemeral(true).queue();
                    return;
                }
                PanelOption option = panel.options().stream()
                        .filter(item -> item.roleId().equals(roleId))
                        .findFirst().orElse(null);
                if (option == null) {
                    event.getHook().sendMessage("❌ Questo ruolo non appartiene al pannello.")
                            .setEphemeral(true).queue();
                    return;
                }

                Guild guild = event.getGuild();
                Role role = guild.getRoleById(roleId);
                if (role == null) {
                    event.getHook().sendMessage("❌ Il ruolo gioco non è più disponibile.")
                            .setEphemeral(true).queue();
                    return;
                }
                if (!service.canManageRole(guild, role)) {
                    event.getHook().sendMessage("❌ Il bot non può gestire questo ruolo.")
                            .setEphemeral(true).queue();
                    return;
                }

                Member member = event.getMember();
                boolean hasRole = member.getRoles().contains(role);
                guild.modifyMemberRoles(
                                member,
                                hasRole ? Collections.emptyList() : Collections.singletonList(role),
                                hasRole ? Collections.singletonList(role) : Collections.emptyList())
                        .queue(
                                success -> event.getHook()
                                        .sendMessage(hasRole
                                                ? "✅ Ruolo rimosso: " + option.label() + "."
                                                : "✅ Ruolo assegnato: " + option.label() + ".")
                                        .setEphemeral(true).queue(),
                                error -> {
                                    log.warn("Errore toggle ruolo gioco {} per {}: {}",
                                            roleId, member.getId(), error.getMessage());
                                    event.getHook().sendMessage("❌ Impossibile modificare il ruolo.")
                                            .setEphemeral(true).queue();
                                }
                        );
            } catch (SQLException e) {
                log.error("Errore lettura pannello giochi", e);
                event.getHook().sendMessage("❌ Database non disponibile.")
                        .setEphemeral(true).queue();
            }
        });
    }
}

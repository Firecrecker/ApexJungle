package com.discordbotv2.services;

import com.discordbotv2.Bot;
import com.discordbotv2.config.BotConfig;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.channel.concrete.Category;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.utils.FileUpload;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.Color;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.TimeUnit;

public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    public enum CategoryType {
        SUPPORT("supporto_generale", "📩 Supporto Generale", "ticket-supporto-generale"),
        REPORT("report_user", "⚠️ Report User", "ticket-report-user"),
        MINECRAFT("supporto_minecraft", "⛏️ Supporto Minecraft", "ticket-supporto-minecraft"),
        OTHER("altro", "❓ Altro", "ticket-altro");

        public final String key;
        public final String label;
        public final String discordCategoryName;

        CategoryType(String key, String label, String discordCategoryName) {
            this.key = key;
            this.label = label;
            this.discordCategoryName = discordCategoryName;
        }
    }

    public record CategoryInfo(String categoryId, String transcriptChannelId) {}

    public static CategoryInfo getInfo(BotConfig cfg, CategoryType type) {
        return switch (type) {
            case SUPPORT -> new CategoryInfo(cfg.ticketCategorySupport(), cfg.transcriptChannelSupport());
            case REPORT -> new CategoryInfo(cfg.ticketCategoryReport(), cfg.transcriptChannelReport());
            case MINECRAFT -> new CategoryInfo(cfg.ticketCategoryMinecraft(), cfg.transcriptChannelMinecraft());
            case OTHER -> new CategoryInfo(cfg.ticketCategoryOther(), cfg.transcriptChannelOther());
        };
    }

    public TextChannel createTicket(Guild guild, User user, CategoryType type) {
        BotConfig cfg = Bot.get().config().bot();

        try {
            var existing = Bot.get().tickets().findOpenByUser(guild.getId(), user.getId());
            if (existing.isPresent()) {
                TextChannel existingChannel = guild.getTextChannelById(existing.get().channelId());
                if (existingChannel != null) return existingChannel;
            }
        } catch (Exception e) {
            log.warn("Errore controllo ticket esistenti", e);
        }

        CategoryInfo info = getInfo(cfg, type);
        try {
            Category category = resolveCategory(guild, type, info.categoryId());
            if (category == null) return null;

            Role staffRole = (cfg.staffRoleId() != null && !cfg.staffRoleId().isBlank())
                    ? guild.getRoleById(cfg.staffRoleId()) : null;

            String sanitized = user.getName().toLowerCase().replaceAll("[^a-z0-9-]", "-");
            if (sanitized.length() > 90) sanitized = sanitized.substring(0, 90);

            var action = guild.createTextChannel("ticket-" + sanitized, category)
                    .addPermissionOverride(guild.getPublicRole(),
                            null,
                            EnumSet.of(Permission.VIEW_CHANNEL))
                    .addPermissionOverride(guild.getMember(user),
                            EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                                    Permission.MESSAGE_HISTORY, Permission.MESSAGE_ATTACH_FILES),
                            null);

            if (staffRole != null) {
                action = action.addPermissionOverride(staffRole,
                        EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                                Permission.MESSAGE_HISTORY, Permission.MANAGE_CHANNEL),
                        null);
            }

            TextChannel channel = action
                    .setTopic("Ticket di " + user.getName() + " | Categoria: " + type.label)
                    .complete();

            try {
                Bot.get().tickets().create(guild.getId(), channel.getId(), user.getId(), type.key);
            } catch (Exception e) {
                log.warn("Impossibile salvare ticket nel DB", e);
            }

            return channel;
        } catch (Exception e) {
            log.error("Errore creazione ticket", e);
            return null;
        }
    }

    private Category resolveCategory(Guild guild, CategoryType type, String configuredCategoryId) {
        if (configuredCategoryId != null && !configuredCategoryId.isBlank()) {
            Category category = guild.getCategoryById(configuredCategoryId);
            if (category == null) {
                log.error("Categoria ticket {} non trovata nella guild {}: {}",
                        type.key, guild.getId(), configuredCategoryId);
            }
            return category;
        }

        if (!guild.getSelfMember().hasPermission(Permission.MANAGE_CHANNEL)) {
            log.error("Categoria ticket {} non configurata e il bot non ha MANAGE_CHANNELS nella guild {}",
                    type.key, guild.getId());
            return null;
        }

        return guild.getCategoriesByName(type.discordCategoryName, true).stream()
                .findFirst()
                .orElseGet(() -> {
                    log.info("Creo la categoria Discord '{}' per i ticket nella guild {}",
                            type.discordCategoryName, guild.getId());
                    return guild.createCategory(type.discordCategoryName).complete();
                });
    }

    public void sendTranscript(Guild guild, TextChannel channel, CategoryType type) {
        BotConfig cfg = Bot.get().config().bot();
        CategoryInfo info = getInfo(cfg, type);
        if (info.transcriptChannelId() == null || info.transcriptChannelId().isBlank()) return;

        TextChannel transcriptChannel = guild.getTextChannelById(info.transcriptChannelId());
        if (transcriptChannel == null) return;

        StringBuilder sb = new StringBuilder();
        sb.append("=== Transcript del ticket: ").append(channel.getName()).append(" ===\n");
        sb.append("Categoria: ").append(type.label).append("\n");
        sb.append("Generato: ").append(java.time.OffsetDateTime.now()).append("\n\n");

        List<net.dv8tion.jda.api.entities.Message> messages =
                channel.getHistory().retrievePast(100).complete();
        Collections.reverse(messages);
        for (var m : messages) {
            sb.append("[").append(m.getTimeCreated()).append("] ")
                    .append(m.getAuthor().getName()).append(": ")
                    .append(m.getContentDisplay()).append("\n");
            for (var att : m.getAttachments()) {
                sb.append("    [allegato] ").append(att.getUrl()).append("\n");
            }
        }

        byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
        transcriptChannel.sendMessage("📄 Transcript del ticket " + channel.getName())
                .addFiles(FileUpload.fromData(bytes, "transcript-" + channel.getName() + ".txt"))
                .queue();
    }

    public void logTicketOpen(Guild guild, User user, CategoryType type, TextChannel channel) {
        BotConfig cfg = Bot.get().config().bot();
        if (cfg.ticketLogChannel() == null || cfg.ticketLogChannel().isBlank()) return;
        TextChannel logChannel = guild.getTextChannelById(cfg.ticketLogChannel());
        if (logChannel == null) return;

        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("📥 Ticket Aperto")
                .setColor(new Color(0x57F287))
                .addField("Utente", user.getAsMention(), true)
                .addField("Categoria", type.label, true)
                .addField("Canale", channel.getAsMention(), true)
                .setTimestamp(java.time.Instant.now());
        logChannel.sendMessageEmbeds(eb.build()).queue();
    }

    public void closeTicket(Guild guild, TextChannel channel, User closer, CategoryType type) {
        sendTranscript(guild, channel, type);

        BotConfig cfg = Bot.get().config().bot();
        if (cfg.ticketLogChannel() != null && !cfg.ticketLogChannel().isBlank()) {
            TextChannel logChannel = guild.getTextChannelById(cfg.ticketLogChannel());
            if (logChannel != null) {
                EmbedBuilder eb = new EmbedBuilder()
                        .setTitle("📤 Ticket Chiuso")
                        .setColor(new Color(0xED4245))
                        .addField("Canale", channel.getName(), true)
                        .addField("Chiuso da", closer.getAsMention(), true)
                        .addField("Categoria", type.label, false)
                        .setTimestamp(java.time.Instant.now());
                logChannel.sendMessageEmbeds(eb.build()).queue();
            }
        }

        try {
            Bot.get().tickets().closeTicket(channel.getId(), closer.getId());
        } catch (Exception e) {
            log.warn("Errore chiusura ticket nel DB", e);
        }
    }

    public CategoryType resolveType(TextChannel channel) {
        try {
            var opt = Bot.get().tickets().findByChannel(channel.getId());
            if (opt.isPresent()) {
                String key = opt.get().category();
                for (CategoryType t : CategoryType.values()) {
                    if (t.key.equals(key)) return t;
                }
            }
        } catch (Exception ignored) {}

        BotConfig cfg = Bot.get().config().bot();
        if (channel.getParentCategory() != null) {
            String parentId = channel.getParentCategory().getId();
            for (CategoryType t : CategoryType.values()) {
                if (parentId.equals(getInfo(cfg, t).categoryId())) return t;
            }
        }

        return CategoryType.SUPPORT;
    }

    public void scheduleDelete(TextChannel channel, int seconds) {
        channel.delete().queueAfter(seconds, TimeUnit.SECONDS,
                ok -> {},
                err -> log.warn("Errore cancellazione canale ticket", err));
    }
}
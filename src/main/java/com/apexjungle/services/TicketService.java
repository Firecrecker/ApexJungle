package com.apexjungle.services;

import com.apexjungle.Bot;
import com.apexjungle.config.BotConfig;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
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
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private static final int MAX_TRANSCRIPT_BYTES = 8 * 1024 * 1024;
    private static final int TICKET_CREATION_LOCK_COUNT = 64;

    private static final Object[] ticketCreationLocks = new Object[TICKET_CREATION_LOCK_COUNT];

    static {
        for (int i = 0; i < ticketCreationLocks.length; i++) {
            ticketCreationLocks[i] = new Object();
        }
    }

    /** Canali in chiusura o già chiusi in questa sessione. */
    private static final Set<String> closingTickets = ConcurrentHashMap.newKeySet();

    public enum CloseResult { CLOSED, FAILED, ALREADY_CLOSING }

    public enum CategoryType {
        SUPPORT("supporto_generale", "📩 Supporto Generale"),
        REPORT("report_user", "⚠️ Report User"),
        MINECRAFT("supporto_minecraft", "⛏️ Supporto Minecraft"),
        OTHER("altro", "❓ Altro");

        public final String key;
        public final String label;

        CategoryType(String key, String label) {
            this.key = key;
            this.label = label;
        }
    }

    public record CategoryInfo(String categoryId, String transcriptChannelId) {}
    public record TicketCreationResult(TextChannel channel, boolean created) {}

    public static boolean isStaff(Member member) {
        if (member == null) return false;
        if (member.hasPermission(Permission.ADMINISTRATOR)) return true;
        String staffRoleId = getConfiguredStaffRoleId(member.getGuild().getId());
        return staffRoleId != null && !staffRoleId.isBlank()
                && member.getRoles().stream().anyMatch(role -> role.getId().equals(staffRoleId));
    }

    public static String getConfiguredStaffRoleId(String guildId) {
        try {
            var setting = Bot.get().tickets().getSetting(guildId, "staff_role_id");
            if (setting.isPresent() && !setting.get().isBlank()) return setting.get().trim();
        } catch (Exception ignored) {}
        String configuredRoleId = Bot.get().config().bot().staffRoleId();
        return configuredRoleId == null ? null : configuredRoleId.trim();
    }

    public static String getConfiguredLogChannelId(String guildId) {
        try {
            var setting = Bot.get().tickets().getSetting(guildId, "log_channel_id");
            if (setting.isPresent() && !setting.get().isBlank()) return setting.get();
        } catch (Exception ignored) {}
        return Bot.get().config().bot().ticketLogChannel();
    }

    public static boolean getConfiguredArchiveEnabled(String guildId) {
        try {
            var setting = Bot.get().tickets().getSetting(guildId, "archive_enabled");
            if (setting.isPresent()) return setting.get().equalsIgnoreCase("true");
        } catch (Exception ignored) {}
        return Bot.get().config().bot().ticketArchiveEnabled();
    }

    public static boolean getConfiguredDmEnabled(String guildId) {
        try {
            var setting = Bot.get().tickets().getSetting(guildId, "dm_enabled");
            if (setting.isPresent()) return setting.get().equalsIgnoreCase("true");
        } catch (Exception ignored) {}
        return Bot.get().config().bot().ticketDmEnabled();
    }

    public static int getConfiguredInactiveHours(String guildId) {
        try {
            var setting = Bot.get().tickets().getSetting(guildId, "inactive_hours");
            if (setting.isPresent()) return Integer.parseInt(setting.get());
        } catch (Exception ignored) {}
        return Bot.get().config().bot().ticketInactiveCloseHours();
    }

    public static CategoryInfo getInfo(BotConfig cfg, CategoryType type) {
        return switch (type) {
            case SUPPORT -> new CategoryInfo(cfg.ticketCategorySupport(), cfg.transcriptChannelSupport());
            case REPORT -> new CategoryInfo(cfg.ticketCategoryReport(), cfg.transcriptChannelReport());
            case MINECRAFT -> new CategoryInfo(cfg.ticketCategoryMinecraft(), cfg.transcriptChannelMinecraft());
            case OTHER -> new CategoryInfo(cfg.ticketCategoryOther(), cfg.transcriptChannelOther());
        };
    }

    public static CategoryInfo getInfo(String guildId, BotConfig cfg, CategoryType type) {
        try {
            var category = Bot.get().tickets().findCategory(guildId, type.key);
            if (category.isPresent()) {
                return new CategoryInfo(category.get().discordCategoryId(),
                        category.get().transcriptChannelId());
            }
        } catch (Exception ignored) {}
        return getInfo(cfg, type);
    }

    public static List<String> getCustomQuestions(BotConfig cfg, CategoryType type) {
        String configured = switch (type) {
            case SUPPORT -> cfg.ticketQuestionsSupport();
            case REPORT -> cfg.ticketQuestionsReport();
            case MINECRAFT -> cfg.ticketQuestionsMinecraft();
            case OTHER -> cfg.ticketQuestionsOther();
        };
        if (configured == null || configured.isBlank()) return List.of();
        return java.util.Arrays.stream(configured.split(";"))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .limit(5)
                .toList();
    }

    public static List<String> getCustomQuestions(String guildId, BotConfig cfg, CategoryType type) {
        try {
            var setting = Bot.get().tickets().getSetting(guildId, "questions:" + type.key);
            if (setting.isPresent()) {
                if (setting.get().isBlank()) return List.of();
                return java.util.Arrays.stream(setting.get().split(";"))
                        .map(String::trim)
                        .filter(value -> !value.isBlank())
                        .limit(5)
                        .toList();
            }
        } catch (Exception ignored) {}
        return getCustomQuestions(cfg, type);
    }

    public TicketCreationResult createTicket(Guild guild, Member member, CategoryType type) {
        if (guild == null || member == null || type == null) {
            log.error("Impossibile creare un ticket: guild, membro o categoria mancante");
            return null;
        }

        User user = member.getUser();
        String lockKey = guild.getId() + ":" + user.getId() + ":" + type.key;
        Object lock = ticketCreationLocks[Math.floorMod(lockKey.hashCode(), ticketCreationLocks.length)];
        synchronized (lock) {
            return createTicketLocked(guild, member, type);
        }
    }

    public TicketCreationResult createCustomTicket(Guild guild, Member member,
                                                     String key, String label) {
        if (guild == null || member == null || key == null || key.isBlank()) return null;
        String lockKey = guild.getId() + ":" + member.getId() + ":" + key;
        Object lock = ticketCreationLocks[Math.floorMod(lockKey.hashCode(), ticketCreationLocks.length)];
        synchronized (lock) {
            TextChannel createdChannel = null;
            try {
                var existing = Bot.get().tickets().findOpenByUser(guild.getId(), member.getId(), key);
                if (existing.isPresent()) {
                    TextChannel existingChannel = guild.getTextChannelById(existing.get().channelId());
                    if (existingChannel != null) return new TicketCreationResult(existingChannel, false);
                    Bot.get().tickets().closeTicket(existing.get().channelId(), "system");
                }
                var categoryConfig = Bot.get().tickets().findCategory(guild.getId(), key);
                if (categoryConfig.isEmpty() || !categoryConfig.get().active()) {
                    log.warn("Categoria ticket personalizzata {} non trovata o disattivata nella guild {}",
                            key, guild.getId());
                    return null;
                }
                String categoryId = categoryConfig.get().discordCategoryId();
                if (categoryId == null || categoryId.isBlank()) {
                    log.error("Categoria Discord non configurata per il ticket personalizzato {}", key);
                    return null;
                }
                Category category;
                try {
                    category = guild.getCategoryById(categoryId.trim());
                } catch (IllegalArgumentException error) {
                    log.error("ID categoria Discord non valido per il ticket personalizzato {}", key);
                    return null;
                }
                if (category == null) {
                    log.error("Categoria Discord {} del ticket personalizzato {} non trovata nella guild {}",
                            categoryId, key, guild.getId());
                    return null;
                }

                String staffRoleId = getConfiguredStaffRoleId(guild.getId());
                if (staffRoleId == null || staffRoleId.isBlank()) {
                    log.error("Ruolo staff non configurato per la guild {}. Impostarlo in /ticket-config → Generale.",
                            guild.getId());
                    return null;
                }
                Role staffRole = getRoleIfConfigured(guild, staffRoleId);
                if (staffRole == null) {
                    log.error("Ruolo staff {} non valido o non trovato nella guild {}",
                            staffRoleId, guild.getId());
                    return null;
                }
                String transcriptChannelId = categoryConfig.get().transcriptChannelId();
                if (transcriptChannelId == null || transcriptChannelId.isBlank()) {
                    log.error("Canale transcript non configurato per il ticket personalizzato {}", key);
                    return null;
                }
                try {
                    if (guild.getTextChannelById(transcriptChannelId.trim()) == null) {
                        log.error("Canale transcript {} del ticket personalizzato {} non trovato nella guild {}",
                                transcriptChannelId, key, guild.getId());
                        return null;
                    }
                } catch (IllegalArgumentException error) {
                    log.error("ID canale transcript non valido per il ticket personalizzato {}", key);
                    return null;
                }

                String sanitized = sanitizeUsername(member.getUser().getName(), member.getId());
                var action = guild.createTextChannel("ticket-" + sanitized, category)
                        .addPermissionOverride(guild.getPublicRole(), null, EnumSet.of(Permission.VIEW_CHANNEL))
                        .addPermissionOverride(member,
                                EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                                        Permission.MESSAGE_HISTORY, Permission.MESSAGE_ATTACH_FILES),
                                null);
                action = action.addPermissionOverride(staffRole,
                        EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                                Permission.MESSAGE_HISTORY, Permission.MANAGE_CHANNEL),
                        null);
                createdChannel = action
                        .setTopic("Ticket " + label + " di " + member.getUser().getName())
                        .complete();
                long ticketNumber = Bot.get().tickets().nextTicketNumber(guild.getId());
                createdChannel.getManager().setName(numberedTicketName(sanitized, ticketNumber)).complete();
                Bot.get().tickets().create(guild.getId(), createdChannel.getId(), member.getId(), key);
                return new TicketCreationResult(createdChannel, true);
            } catch (Exception error) {
                log.error("Errore creazione ticket personalizzato {} per {}", key, member.getId(), error);
                if (createdChannel != null) {
                    String failedChannelId = createdChannel.getId();
                    createdChannel.delete().queue(
                            ignored -> {},
                            deleteError -> log.warn("Impossibile rimuovere il canale ticket incompleto {}",
                                    failedChannelId, deleteError));
                }
                return null;
            }
        }
    }

    static Role getRoleIfConfigured(Guild guild, String roleId) {
        if (guild == null || roleId == null || roleId.isBlank()) return null;
        try {
            return guild.getRoleById(roleId.trim());
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    private static Category getCategoryIfConfigured(Guild guild, String categoryId) {
        if (guild == null || categoryId == null || categoryId.isBlank()) return null;
        try {
            return guild.getCategoryById(categoryId.trim());
        } catch (IllegalArgumentException error) {
            return null;
        }
    }

    public boolean claimTicket(TextChannel channel, Member staff) {
        try {
            Bot.get().tickets().claim(channel.getId(), staff.getId());
            return true;
        } catch (Exception error) {
            log.error("Errore claim ticket {}", channel.getId(), error);
            return false;
        }
    }

    public boolean releaseTicket(TextChannel channel) {
        try {
            Bot.get().tickets().release(channel.getId());
            return true;
        } catch (Exception error) {
            log.error("Errore release ticket {}", channel.getId(), error);
            return false;
        }
    }

    public boolean setTicketPriority(TextChannel channel, String priority) {
        try {
            Bot.get().tickets().setPriority(channel.getId(), priority);
            String name = channel.getName().replaceFirst("^(🔴-|🟠-|🟢-)", "");
            String prefix = switch (priority) {
                case "high" -> "🔴-";
                case "medium" -> "🟠-";
                case "low" -> "🟢-";
                default -> "";
            };
            if (!prefix.isEmpty()) {
                // Discord limita le rinomine: l'attesa può durare minuti, quindi non va bloccato il thread.
                channel.getManager().setName(prefix + name).queue(
                        ok -> {},
                        error -> log.warn("Impossibile rinominare il ticket {}", channel.getId(), error));
            }
            return true;
        } catch (Exception error) {
            log.error("Errore priorità ticket {}", channel.getId(), error);
            return false;
        }
    }

    public boolean setTicketTopic(TextChannel channel, String topic) {
        try {
            Bot.get().tickets().setTopic(channel.getId(), topic);
            // Stesso limite delle rinomine: vedi setTicketPriority.
            channel.getManager().setTopic(topic).queue(
                    ok -> {},
                    error -> log.warn("Impossibile aggiornare l'argomento del ticket {}",
                            channel.getId(), error));
            return true;
        } catch (Exception error) {
            log.error("Errore cambio argomento ticket {}", channel.getId(), error);
            return false;
        }
    }

    public boolean moveTicket(TextChannel channel, CategoryType type) {
        try {
            String categoryId = getInfo(channel.getGuild().getId(),
                    Bot.get().config().bot(), type).categoryId();
            Category category = categoryId == null ? null : channel.getGuild().getCategoryById(categoryId);
            if (category == null) return false;
            Bot.get().tickets().move(channel.getId(), type.key);
            channel.getManager().setParent(category).complete();
            return true;
        } catch (Exception error) {
            log.error("Errore spostamento ticket {} nella categoria {}", channel.getId(), type.key, error);
            return false;
        }

    }

    public boolean moveCustomTicket(TextChannel channel, String key) {
        try {
            var categoryConfig = Bot.get().tickets().findCategory(channel.getGuild().getId(), key);
            if (categoryConfig.isEmpty()) return false;
            Category category = channel.getGuild().getCategoryById(
                    categoryConfig.get().discordCategoryId());
            if (category == null) return false;
            Bot.get().tickets().move(channel.getId(), key);
            channel.getManager().setParent(category).complete();
            return true;
        } catch (Exception error) {
            log.error("Errore spostamento ticket personalizzato {}", key, error);
            return false;
        }
    }

    public void sendTicketControls(TextChannel channel) {
        EmbedBuilder embed = new EmbedBuilder()
                .setTitle("🎫 Controlli ticket")
                .setDescription("Usa i pulsanti per gestire questa conversazione.")
                .setColor(new Color(0x5865F2))
                .setFooter("by ApexJungle");
        channel.sendMessageEmbeds(embed.build())
                .addActionRow(
                        net.dv8tion.jda.api.interactions.components.buttons.Button.primary("ticket:claim-button", "Claim"),
                        net.dv8tion.jda.api.interactions.components.buttons.Button.secondary("ticket:release-button", "Release"),
                        net.dv8tion.jda.api.interactions.components.buttons.Button.secondary("ticket:transcript-button", "Transcript"),
                        net.dv8tion.jda.api.interactions.components.buttons.Button.danger("ticket:close-button", "Chiudi")
                ).queue();
    }

    private TicketCreationResult createTicketLocked(Guild guild, Member member, CategoryType type) {
        User user = member.getUser();
        BotConfig cfg = Bot.get().config().bot();

        try {
            var existing = Bot.get().tickets().findOpenByUser(guild.getId(), user.getId(), type.key);
            if (existing.isPresent()) {
                TextChannel existingChannel = guild.getTextChannelById(existing.get().channelId());
                if (existingChannel != null) {
                    return new TicketCreationResult(existingChannel, false);
                }
                Bot.get().tickets().closeTicket(existing.get().channelId(), "system");
                log.warn("Chiuso record ticket {} senza canale Discord per {}",
                        existing.get().channelId(), user.getId());
            }
        } catch (Exception error) {
            log.error("Impossibile verificare i ticket aperti per {} nella categoria {}",
                    user.getId(), type.key, error);
            return null;
        }

        CategoryInfo info = getInfo(guild.getId(), cfg, type);
        if (info.categoryId() == null || info.categoryId().isBlank()) {
            log.error("Categoria ticket non configurata per {}. Impostare TICKET_CATEGORY_{} con l'ID della categoria Discord esistente.",
                    type.key, type.name());
            return null;
        }
        Category category = getCategoryIfConfigured(guild, info.categoryId());
        if (category == null) {
            log.error("Categoria ticket {} non trovata nella guild {}: {}",
                    type.key, guild.getId(), info.categoryId());
            return null;
        }

        String staffRoleId = getConfiguredStaffRoleId(guild.getId());
        if (staffRoleId == null || staffRoleId.isBlank()) {
            log.error("Ruolo staff non configurato. Impostare STAFF_ROLE_ID prima di creare ticket.");
            return null;
        }
        Role staffRole = getRoleIfConfigured(guild, staffRoleId);
        if (staffRole == null) {
            log.error("Ruolo staff {} non trovato nella guild {}",
                    staffRoleId, guild.getId());
            return null;
        }

        TextChannel createdChannel = null;
        try {
            String sanitized = sanitizeUsername(user.getName(), user.getId());

            var action = guild.createTextChannel("ticket-" + sanitized, category)
                    .addPermissionOverride(guild.getPublicRole(),
                            null,
                            EnumSet.of(Permission.VIEW_CHANNEL))
                    .addPermissionOverride(guild.getMember(user),
                            EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                                    Permission.MESSAGE_HISTORY, Permission.MESSAGE_ATTACH_FILES),
                            null);

            action = action.addPermissionOverride(staffRole,
                    EnumSet.of(Permission.VIEW_CHANNEL, Permission.MESSAGE_SEND,
                            Permission.MESSAGE_HISTORY, Permission.MANAGE_CHANNEL),
                    null);

            createdChannel = action
                    .setTopic("Ticket di " + user.getName() + " | Categoria: " + type.label)
                    .complete();

            long ticketNumber = Bot.get().tickets().nextTicketNumber(guild.getId());
            String ticketName = numberedTicketName(sanitized, ticketNumber);
            createdChannel.getManager().setName(ticketName).complete();
            Bot.get().tickets().create(guild.getId(), createdChannel.getId(), user.getId(), type.key);

            return new TicketCreationResult(createdChannel, true);
        } catch (Exception error) {
            log.error("Errore creazione ticket per {} nella categoria {}",
                    user.getId(), type.key, error);
            if (createdChannel != null) {
                String failedChannelId = createdChannel.getId();
                createdChannel.delete().queue(
                        ignored -> {},
                        deleteError -> log.warn("Impossibile rimuovere il canale ticket incompleto {}",
                                failedChannelId, deleteError));
            }
            return null;
        }
    }

    private static String sanitizeUsername(String username, String userId) {
        String sanitized = username.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9-]", "-")
                .replaceAll("-{2,}", "-")
                .replaceAll("^-|-$", "");
        return sanitized.isBlank() ? "user-" + userId : sanitized;
    }

    private static String numberedTicketName(String username, long ticketNumber) {
        String suffix = "-" + ticketNumber;
        int usernameLimit = 100 - suffix.length();
        String safeUsername = username.length() > usernameLimit
                ? username.substring(0, usernameLimit).replaceAll("-+$", "")
                : username;
        return safeUsername + suffix;
    }

    public static String escapeReportMentions(String value) {
        return value.replaceAll("(?i)@(everyone|here)\\b", "@\u200B$1")
                .replaceAll("<(?=[@#&])", "<\u200B");
    }

    public boolean sendTranscript(Guild guild, TextChannel channel, CategoryType type) {
        try {
            var ticket = Bot.get().tickets().findByChannel(channel.getId());
            if (ticket.isPresent()) {
                var category = Bot.get().tickets().findCategory(
                        guild.getId(), ticket.get().category());
                if (category.isPresent()) {
                    return sendCustomTranscript(guild, channel,
                            category.get().key(), category.get().label());
                }
                if (!isBuiltInCategory(ticket.get().category())) {
                    log.error("Categoria personalizzata {} del ticket {} non trovata; transcript non inviato",
                            ticket.get().category(), channel.getId());
                    return false;
                }
            }
        } catch (Exception error) {
            log.error("Impossibile determinare la categoria del ticket {} per il transcript",
                    channel.getId(), error);
            return false;
        }

        BotConfig cfg = Bot.get().config().bot();
        CategoryInfo info = getInfo(guild.getId(), cfg, type);
        if (info.transcriptChannelId() == null || info.transcriptChannelId().isBlank()) {
            log.error("Canale transcript non configurato per {}. Impostare TRANSCRIPT_CHANNEL_{} con l'ID del canale Discord.",
                    type.key, type.name());
            return false;
        }

        TextChannel transcriptChannel;
        try {
            transcriptChannel = guild.getTextChannelById(info.transcriptChannelId().trim());
        } catch (IllegalArgumentException error) {
            log.error("ID canale transcript non valido per {}", type.key);
            return false;
        }
        if (transcriptChannel == null) {
            log.error("Canale transcript {} non trovato nella guild {}.",
                    info.transcriptChannelId(), guild.getId());
            return false;
        }

        try {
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
            if (bytes.length > MAX_TRANSCRIPT_BYTES) {
                log.error("Transcript del ticket {} troppo grande: {} byte (limite {} byte)",
                        channel.getName(), bytes.length, MAX_TRANSCRIPT_BYTES);
                return false;
            }
            transcriptChannel.sendMessage("📄 Transcript del ticket " + channel.getName())
                    .addFiles(FileUpload.fromData(bytes, "transcript-" + channel.getName() + ".txt"))
                    .complete();
            log.info("Transcript del ticket {} inviato in {}",
                    channel.getName(), transcriptChannel.getName());
            return true;
        } catch (Exception error) {
            log.error("Generazione transcript del ticket {} fallita", channel.getName(), error);
            return false;
        }
    }

    private static boolean isBuiltInCategory(String key) {
        for (CategoryType type : CategoryType.values()) {
            if (type.key.equals(key)) return true;
        }
        return false;
    }

    public boolean sendCustomTranscript(Guild guild, TextChannel channel,
                                        String key, String label) {
        try {
            var category = Bot.get().tickets().findCategory(guild.getId(), key);
            if (category.isEmpty() || category.get().transcriptChannelId() == null
                    || category.get().transcriptChannelId().isBlank()) {
                log.error("Canale transcript non configurato per il ticket personalizzato {}", key);
                return false;
            }
            TextChannel transcriptChannel = guild.getTextChannelById(
                    category.get().transcriptChannelId().trim());
            if (transcriptChannel == null) {
                log.error("Canale transcript {} non trovato per il ticket personalizzato {}",
                        category.get().transcriptChannelId(), key);
                return false;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("=== Transcript del ticket: ").append(channel.getName()).append(" ===\n");
            sb.append("Categoria: ").append(label).append("\n");
            sb.append("Generato: ").append(java.time.OffsetDateTime.now()).append("\n\n");
            var messages = channel.getHistory().retrievePast(100).complete();
            Collections.reverse(messages);
            for (var message : messages) {
                sb.append("[").append(message.getTimeCreated()).append("] ")
                        .append(message.getAuthor().getName()).append(": ")
                        .append(message.getContentDisplay()).append("\n");
                for (var attachment : message.getAttachments()) {
                    sb.append("    [allegato] ").append(attachment.getUrl()).append("\n");
                }
            }
            byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
            if (bytes.length > MAX_TRANSCRIPT_BYTES) return false;
            transcriptChannel.sendMessage("📄 Transcript del ticket " + channel.getName())
                    .addFiles(FileUpload.fromData(bytes,
                            "transcript-" + channel.getName() + ".txt"))
                    .complete();
            return true;
        } catch (Exception error) {
            log.error("Transcript personalizzato fallito per {}", channel.getName(), error);
            return false;
        }
    }

    public void logTicketOpen(Guild guild, User user, CategoryType type, TextChannel channel) {
        BotConfig cfg = Bot.get().config().bot();
        String logChannelId = getConfiguredLogChannelId(guild.getId());
        if (logChannelId == null || logChannelId.isBlank()) return;
        TextChannel logChannel = guild.getTextChannelById(logChannelId);
        if (logChannel == null) return;

        EmbedBuilder eb = new EmbedBuilder()
                .setTitle("📥 Ticket Aperto")
                .setColor(new Color(0x57F287))
                .addField("Utente", user.getAsMention(), true)
                .addField("Categoria", type.label, true)
                .addField("Canale", channel.getAsMention(), true)
                .setFooter("by ApexJungle")
                .setTimestamp(java.time.Instant.now());
        logChannel.sendMessageEmbeds(eb.build()).queue();
    }

    public CloseResult closeTicket(Guild guild, TextChannel channel, User closer, CategoryType type) {
        return closeOnce(channel.getId(), () -> performClose(guild, channel, closer, type));
    }

    /**
     * Impedisce che due chiusure simultanee inviino due transcript.
     * Dopo un errore la chiusura può essere ritentata.
     */
    static CloseResult closeOnce(String channelId, BooleanSupplier close) {
        if (!closingTickets.add(channelId)) return CloseResult.ALREADY_CLOSING;
        boolean closed = false;
        try {
            closed = close.getAsBoolean();
            return closed ? CloseResult.CLOSED : CloseResult.FAILED;
        } finally {
            if (!closed) closingTickets.remove(channelId);
        }
    }

    private boolean performClose(Guild guild, TextChannel channel, User closer, CategoryType type) {
        boolean transcriptSent;
        String categoryLabel = type.label;
        try {
            var ticket = Bot.get().tickets().findByChannel(channel.getId());
            if (ticket.isPresent()) {
                var custom = Bot.get().tickets().findCategory(guild.getId(), ticket.get().category());
                if (custom.isPresent()) {
                    categoryLabel = custom.get().label();
                    transcriptSent = sendCustomTranscript(guild, channel,
                            custom.get().key(), custom.get().label());
                } else {
                    transcriptSent = sendTranscript(guild, channel, type);
                }
            } else {
                transcriptSent = sendTranscript(guild, channel, type);
            }
        } catch (Exception error) {
            log.error("Impossibile leggere i dati del ticket {} prima della chiusura",
                    channel.getId(), error);
            return false;
        }
        if (!transcriptSent) {
            return false;
        }

        try {
            Bot.get().tickets().closeTicket(channel.getId(), closer.getId());
        } catch (Exception e) {
            log.error("Errore chiusura ticket {} nel database", channel.getId(), e);
            return false;
        }

        BotConfig cfg = Bot.get().config().bot();
        String logChannelId = getConfiguredLogChannelId(guild.getId());
        if (logChannelId != null && !logChannelId.isBlank()) {
            TextChannel logChannel = guild.getTextChannelById(logChannelId);
            if (logChannel != null) {
                EmbedBuilder eb = new EmbedBuilder()
                        .setTitle("📤 Ticket Chiuso")
                        .setColor(new Color(0xED4245))
                        .addField("Canale", channel.getName(), true)
                        .addField("Chiuso da", closer.getAsMention(), true)
                        .addField("Categoria", categoryLabel, false)
                        .setFooter("by ApexJungle")
                        .setTimestamp(java.time.Instant.now());
                logChannel.sendMessageEmbeds(eb.build()).queue();
            }
        }
        return true;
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
        } catch (Exception error) {
            log.warn("Impossibile risolvere la categoria del ticket {} dal database",
                    channel.getId(), error);
        }

        BotConfig cfg = Bot.get().config().bot();
        if (channel.getParentCategory() != null) {
            String parentId = channel.getParentCategory().getId();
            for (CategoryType t : CategoryType.values()) {
                if (parentId.equals(getInfo(channel.getGuild().getId(), cfg, t).categoryId())) return t;
            }
        }

        return CategoryType.SUPPORT;
    }

    public boolean isOpenTicketChannel(TextChannel channel) {
        try {
            var ticket = Bot.get().tickets().findByChannel(channel.getId());
            if (ticket.isPresent()) {
                return "open".equalsIgnoreCase(ticket.get().status());
            }
        } catch (Exception error) {
            log.warn("Impossibile verificare il ticket {} nel database", channel.getId(), error);
        }

        if (channel.getParentCategory() == null) return false;
        String parentId = channel.getParentCategory().getId();
        BotConfig cfg = Bot.get().config().bot();
        for (CategoryType type : CategoryType.values()) {
            String categoryId = getInfo(channel.getGuild().getId(), cfg, type).categoryId();
            if (categoryId != null && parentId.equals(categoryId)) return true;
        }
        return false;
    }

    public void scheduleDelete(TextChannel channel, int seconds) {
        channel.delete().queueAfter(seconds, TimeUnit.SECONDS,
                ok -> {},
                err -> log.warn("Errore cancellazione canale ticket", err));
    }
}
package com.apexjungle.services;

import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.MessageType;
import net.dv8tion.jda.api.entities.Role;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.entities.UserSnowflake;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.Response;
import net.dv8tion.jda.api.requests.RestAction;
import net.dv8tion.jda.api.requests.restaction.AuditableRestAction;
import net.dv8tion.jda.api.requests.restaction.CacheRestAction;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import net.dv8tion.jda.api.requests.restaction.MessageEditAction;
import net.dv8tion.jda.api.requests.restaction.pagination.MessagePaginationAction;
import net.dv8tion.jda.api.requests.restaction.pagination.PaginationAction;
import net.dv8tion.jda.api.utils.messages.MessageCreateData;
import net.dv8tion.jda.api.utils.messages.MessageEditData;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.ResponseBody;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;

/** Server Discord in memoria: le chiamate JDA non previste fanno fallire il test. */
final class FakeDiscord {

    static final String GUILD_ID = "100";
    static final String LOG_CHANNEL_ID = "500";
    static final String SENT_MESSAGE_ID = "900";

    final Map<String, FakeMember> members = new ConcurrentHashMap<>();
    final Set<String> bans = ConcurrentHashMap.newKeySet();
    /** Richieste eseguite davvero, es. "ban 3 giorni=1". */
    final List<String> requests = new CopyOnWriteArrayList<>();
    final List<String> auditReasons = new CopyOnWriteArrayList<>();
    final List<MessageEmbed> logEmbeds = new CopyOnWriteArrayList<>();
    /** Messaggi inviati con contenuto e menzioni. */
    final List<MessageCreateData> messages = new CopyOnWriteArrayList<>();
    final List<MessageEditData> edits = new CopyOnWriteArrayList<>();
    final Map<String, FakeRole> roles = new ConcurrentHashMap<>();
    String guildName = "Giungla";
    final List<Message> history = new ArrayList<>();
    final FakeMember bot = member("1", 50);
    RuntimeException nextFailure;
    /** Errore degli invii con contenuto. */
    RuntimeException sendFailure;
    boolean logChannelFails;
    /** Se vero, gli invii in coda non ricevono mai risposta. */
    boolean logChannelStalls;

    final Guild guild = stub(Guild.class, with(Map.of(
            "getName", args -> guildName,
            "getRoleById", args -> roles.containsKey(args[0]) ? roles.get(args[0]).proxy : null,
            "addRoleToMember", args -> request("role " + ((UserSnowflake) args[0]).getId() + " "
                    + ((Role) args[1]).getId(), () -> {})), Map.of(
            "getId", args -> GUILD_ID,
            "getSelfMember", args -> bot.proxy,
            "retrieveMember", args -> retrieveMember(((UserSnowflake) args[0]).getId()),
            "retrieveBan", args -> action(RestAction.class, () -> {
                if (!bans.contains(((UserSnowflake) args[0]).getId())) throw refused(ErrorResponse.UNKNOWN_BAN, 404);
                return null;
            }),
            "ban", args -> request("ban " + ((UserSnowflake) args[0]).getId() + " giorni=" + args[1],
                    () -> bans.add(((UserSnowflake) args[0]).getId())),
            "unban", args -> request("unban " + ((UserSnowflake) args[0]).getId(),
                    () -> bans.remove(((UserSnowflake) args[0]).getId())),
            "kick", args -> request("kick " + ((UserSnowflake) args[0]).getId(),
                    () -> members.remove(((UserSnowflake) args[0]).getId())),
            "timeoutFor", args -> request("timeout " + ((UserSnowflake) args[0]).getId() + " " + args[1], () -> {}),
            "getMemberCount", args -> 42,
            "getChannelById", args -> LOG_CHANNEL_ID.equals(args[1]) ? logChannel() : null
    )));

    final TextChannel channel = stub(TextChannel.class, Map.of(
            "getId", args -> "600",
            "getGuild", args -> guild(),
            "getIterableHistory", args -> historyAction(),
            "deleteMessageById", args -> request("delete " + args[0], () -> {}),
            "deleteMessagesByIds", args -> request("bulk " + args[0], () -> {})
    ));

    private Guild guild() { return guild; }

    TextChannel logChannel() {
        return stub(TextChannel.class, Map.of(
                "getId", args -> LOG_CHANNEL_ID,
                "getGuild", args -> guild,
                "canTalk", args -> true,
                "getAsMention", args -> "<#" + LOG_CHANNEL_ID + ">",
                "sendMessage", args -> action(MessageCreateAction.class, () -> {
                    if (sendFailure != null) throw sendFailure;
                    if (logChannelFails) throw refused(ErrorResponse.MISSING_ACCESS, 403);
                    messages.add((MessageCreateData) args[0]);
                    return stub(Message.class, Map.of("getId", ignored -> SENT_MESSAGE_ID));
                }),
                "editMessageById", args -> action(MessageEditAction.class, () -> {
                    edits.add((MessageEditData) args[1]);
                    return null;
                }),
                "sendMessageEmbeds", args -> action(MessageCreateAction.class, () -> {
                    if (logChannelFails) throw refused(ErrorResponse.MISSING_ACCESS, 403);
                    logEmbeds.add((MessageEmbed) args[0]);
                    return null;
                })));
    }

    FakeMember member(String id, int position, Permission... permissions) {
        FakeMember member = new FakeMember(id, position, permissions);
        members.put(id, member);
        return member;
    }

    static User user(String id) {
        return user(id, false);
    }

    static User user(String id, boolean bot) {
        return user(id, bot, "utente-" + id);
    }

    static User user(String id, boolean bot, String name) {
        return stub(User.class, Map.of("getId", args -> id, "getIdLong", args -> Long.parseLong(id),
                "isBot", args -> bot, "getName", args -> name));
    }

    static Message message(String id, User author, String content, OffsetDateTime edited, String... attachments) {
        Map<String, Function<Object[], Object>> methods = new HashMap<>();
        methods.put("getId", args -> id);
        methods.put("getAuthor", args -> author);
        methods.put("isWebhookMessage", args -> false);
        methods.put("getContentRaw", args -> content);
        methods.put("getTimeEdited", args -> edited);
        methods.put("getJumpUrl", args -> "https://discord.com/channels/100/600/" + id);
        methods.put("getAttachments", args -> Arrays.stream(attachments).map(name -> new Message.Attachment(
                1, "https://cdn.invalid/" + name, "", name, null, null, 1, 0, 0, false, null, 0, null)).toList());
        return stub(Message.class, methods);
    }

    void message(String id, String authorId, OffsetDateTime created, MessageType type) {
        history.add(stub(Message.class, Map.of(
                "getId", args -> id,
                "getAuthor", args -> user(authorId),
                "getTimeCreated", args -> created,
                "getType", args -> type)));
    }

    final class FakeMember {
        final Set<Permission> permissions;
        final int position;
        final Member proxy;
        User user;
        boolean owner;
        boolean pending;

        FakeMember(String id, int position, Permission... permissions) {
            this.position = position;
            this.permissions = new HashSet<>(Arrays.asList(permissions));
            this.user = user(id);
            this.proxy = stub(Member.class, Map.of(
                    "getId", args -> id,
                    "getIdLong", args -> Long.parseLong(id),
                    "getUser", args -> user,
                    "getGuild", args -> guild(),
                    "isOwner", args -> owner,
                    "isPending", args -> pending,
                    "hasPermission", args -> has((Permission[]) args[args.length - 1]),
                    "canInteract", args -> args[0] instanceof Role target
                            ? owner || position > roles.get(target.getId()).position : owner || (!owner(((Member) args[0]).getId())
                            && position > members.get(((Member) args[0]).getId()).position)));
        }

        private boolean owner(String id) { return members.get(id).owner; }

        private boolean has(Permission... required) {
            return owner || permissions.contains(Permission.ADMINISTRATOR)
                    || permissions.containsAll(Arrays.asList(required));
        }
    }

    FakeRole role(String id, int position, Permission... permissions) {
        FakeRole role = new FakeRole(id, position, permissions);
        roles.put(id, role);
        return role;
    }

    static final class FakeRole {
        final Set<Permission> permissions;
        final int position;
        final Role proxy;
        boolean managed;

        FakeRole(String id, int position, Permission... permissions) {
            this.position = position;
            this.permissions = new HashSet<>(Arrays.asList(permissions));
            this.proxy = stub(Role.class, Map.of(
                    "getId", args -> id,
                    "isManaged", args -> managed,
                    "isPublicRole", args -> false,
                    "getPermissions", args -> {
                        EnumSet<Permission> copy = EnumSet.noneOf(Permission.class);
                        copy.addAll(this.permissions);
                        return copy;
                    }));
        }
    }

    private static Map<String, Function<Object[], Object>> with(
            Map<String, Function<Object[], Object>> first, Map<String, Function<Object[], Object>> second) {
        Map<String, Function<Object[], Object>> all = new HashMap<>(first);
        all.putAll(second);
        return all;
    }

    static ErrorResponseException refused(ErrorResponse error, int httpStatus) {
        okhttp3.Response http = new okhttp3.Response.Builder()
                .request(new Request.Builder().url("https://discord.invalid/").build())
                .protocol(Protocol.HTTP_1_1).code(httpStatus).message("test")
                .body(ResponseBody.create("{}", MediaType.get("application/json"))).build();
        return ErrorResponseException.create(error, new Response(http, -1, Set.of()));
    }

    static ErrorResponseException connectionLost() {
        return ErrorResponseException.create(ErrorResponse.SERVER_ERROR,
                new Response(new IOException("connessione persa"), Set.of()));
    }

    private Object retrieveMember(String id) {
        return action(CacheRestAction.class, () -> {
            FakeMember member = members.get(id);
            if (member == null) throw refused(ErrorResponse.UNKNOWN_MEMBER, 404);
            return member.proxy;
        });
    }

    private Object request(String description, Runnable effect) {
        return action(AuditableRestAction.class, () -> {
            if (nextFailure != null) throw nextFailure;
            requests.add(description);
            effect.run();
            return null;
        });
    }

    private Object historyAction() {
        Map<String, Function<Object[], Object>> methods = new HashMap<>();
        MessagePaginationAction[] self = new MessagePaginationAction[1];
        methods.put("cache", args -> self[0]);
        methods.put("iterator", args -> new PaginationAction.PaginationIterator<>(
                (Collection<Message>) history, List::of));
        self[0] = stub(MessagePaginationAction.class, methods);
        return self[0];
    }

    private <T> T action(Class<T> type, Supplier<Object> complete) {
        Map<String, Function<Object[], Object>> methods = new HashMap<>();
        Object[] self = new Object[1];
        methods.put("complete", args -> complete.get());
        methods.put("useCache", args -> self[0]);
        methods.put("queue", args -> {
            if (type == MessageCreateAction.class && logChannelStalls) return null;
            Object result;
            try {
                result = complete.get();
            } catch (RuntimeException error) {
                accept(args, 1, error);
                return null;
            }
            accept(args, 0, result);
            return null;
        });
        methods.put("reason", args -> { auditReasons.add((String) args[0]); return self[0]; });
        T proxy = stub(type, methods);
        self[0] = proxy;
        return proxy;
    }

    @SuppressWarnings("unchecked")
    private static void accept(Object[] callbacks, int index, Object value) {
        if (callbacks.length > index && callbacks[index] != null) {
            ((Consumer<Object>) callbacks[index]).accept(value);
        }
    }

    static <T> T stub(Class<T> type, Map<String, Function<Object[], Object>> methods) {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    Object[] values = args == null ? new Object[0] : args;
                    Function<Object[], Object> implementation = methods.get(method.getName());
                    if (implementation != null) return implementation.apply(values);
                    return switch (method.getName()) {
                        case "equals" -> proxy == values[0];
                        case "hashCode" -> System.identityHashCode(proxy);
                        case "toString" -> type.getSimpleName();
                        default -> {
                            if (method.isDefault()) yield InvocationHandler.invokeDefault(proxy, method, values);
                            throw new AssertionError("Chiamata JDA inattesa: " + type.getSimpleName()
                                    + "." + method.getName());
                        }
                    };
                }));
    }
}

package com.discordbotv2.config;

import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class Config {

    private static final Logger log = LoggerFactory.getLogger(Config.class);
    private static Config instance;

    private final BotConfig botConfig;
    private final LavalinkConfig lavalinkConfig;

    private Config(BotConfig botConfig, LavalinkConfig lavalinkConfig) {
        this.botConfig = botConfig;
        this.lavalinkConfig = lavalinkConfig;
    }

    public static synchronized Config load() {
        if (instance != null) return instance;

        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

        BotConfig cfg = new BotConfig(
                require(dotenv, "DISCORD_TOKEN"),
                require(dotenv, "OWNER_ID"),
                get(dotenv, "DEFAULT_PREFIX", "!"),
                get(dotenv, "DATABASE_PATH", "./data/DiscordBotV2.db"),
                get(dotenv, "OPENAI_API_KEY", ""),
                get(dotenv, "OPENAI_MODEL", "gpt-4o-mini"),
                get(dotenv, "OPENAI_IMAGE_MODEL", "dall-e-3"),
                get(dotenv, "PERSPECTIVE_API_KEY", ""),
                get(dotenv, "LOG_LEVEL", "INFO"),
                get(dotenv, "TIMEZONE", "Europe/Rome"),
                get(dotenv, "STAFF_ROLE_ID", ""),
                get(dotenv, "TICKET_LOG_CHANNEL", ""),
                get(dotenv, "TICKET_CATEGORY_SUPPORT", ""),
                get(dotenv, "TICKET_CATEGORY_REPORT", ""),
                get(dotenv, "TICKET_CATEGORY_MINECRAFT", ""),
                get(dotenv, "TICKET_CATEGORY_OTHER", ""),
                get(dotenv, "TRANSCRIPT_CHANNEL_SUPPORT", ""),
                get(dotenv, "TRANSCRIPT_CHANNEL_REPORT", ""),
                get(dotenv, "TRANSCRIPT_CHANNEL_MINECRAFT", ""),
                get(dotenv, "TRANSCRIPT_CHANNEL_OTHER", "")
        );

        LavalinkConfig lavalink = new LavalinkConfig(
                get(dotenv, "LAVALINK_URI", ""),
                get(dotenv, "LAVALINK_PASSWORD", "")
        );
        if (lavalink.isPartiallyConfigured()) {
            log.warn("Configurazione Lavalink incompleta: impostare sia LAVALINK_URI sia LAVALINK_PASSWORD");
        }

        instance = new Config(cfg, lavalink);
        log.info("Configurazione caricata (prefix='{}', timezone={})",
                cfg.prefix(), cfg.timezone());
        return instance;
    }

    public static Config get() {
        if (instance == null) throw new IllegalStateException("Config non caricata");
        return instance;
    }

    private static String get(Dotenv dotenv, String key, String def) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank()) return env.trim();
        String v = dotenv.get(key);
        if (v != null && !v.isBlank()) return v.trim();
        return def;
    }

    private static String require(Dotenv dotenv, String key) {
        String env = System.getenv(key);
        if (env != null && !env.isBlank() && !env.startsWith("il_tuo_")) return env.trim();
        String v = dotenv.get(key);
        if (v != null && !v.isBlank() && !v.startsWith("il_tuo_")) return v.trim();
        throw new IllegalStateException("Variabile mancante: " + key);
    }

    public BotConfig bot() {
        return botConfig;
    }

    public LavalinkConfig lavalink() {
        return lavalinkConfig;
    }
}
package com.apexjungle.config;

import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

public final class Config {

    private static final Logger log = LoggerFactory.getLogger(Config.class);
    private static Config instance;

    private final BotConfig botConfig;

    private Config(BotConfig botConfig) {
        this.botConfig = botConfig;
    }

    public static synchronized Config load() {
        if (instance != null) return instance;

        Dotenv dotenv = Dotenv.configure().ignoreIfMissing().load();

        BotConfig cfg = new BotConfig(
                require(dotenv, "DISCORD_TOKEN"),
                require(dotenv, "OWNER_ID"),
                get(dotenv, "DEFAULT_PREFIX", "!"),
                get(dotenv, "DATABASE_PATH", resolveDefaultDatabasePath()),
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
                get(dotenv, "TRANSCRIPT_CHANNEL_OTHER", ""),
                get(dotenv, "TICKET_ARCHIVE_ENABLED", "true").equalsIgnoreCase("true"),
                get(dotenv, "TICKET_DM_ENABLED", "true").equalsIgnoreCase("true"),
                parsePositiveInt(dotenv, "TICKET_INACTIVE_CLOSE_HOURS", 168),
                get(dotenv, "TICKET_QUESTIONS_SUPPORT", ""),
                get(dotenv, "TICKET_QUESTIONS_REPORT", ""),
                get(dotenv, "TICKET_QUESTIONS_MINECRAFT", ""),
                get(dotenv, "TICKET_QUESTIONS_OTHER", ""),
                get(dotenv, "AI_API_KEY", ""),
                get(dotenv, "AI_BASE_URL", "https://api.groq.com/openai/v1"),
                get(dotenv, "AI_MODEL", "openai/gpt-oss-120b")
        );

        instance = new Config(cfg);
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

    private static int parsePositiveInt(Dotenv dotenv, String key, int defaultValue) {
        String value = get(dotenv, key, String.valueOf(defaultValue));
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : defaultValue;
        } catch (NumberFormatException error) {
            return defaultValue;
        }
    }

    private static String resolveDefaultDatabasePath() {
        Path persistentData = Path.of("/data");
        if (Files.isDirectory(persistentData)) {
            return "/data/ApexJungle.db";
        }
        Path persistentVolume = Path.of("/app/data");
        if (Files.isDirectory(persistentVolume)) {
            return "/app/data/ApexJungle.db";
        }
        return "./data/ApexJungle.db";
    }

    public BotConfig bot() {
        return botConfig;
    }

}
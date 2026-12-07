package com.apexjungle.config;

import io.github.cdimascio.dotenv.Dotenv;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
                get(dotenv, "DATABASE_PATH", "./data/ApexJungle.db"),
                get(dotenv, "OPENAI_API_KEY", ""),
                get(dotenv, "OPENAI_MODEL", "gpt-4o-mini"),
                get(dotenv, "OPENAI_IMAGE_MODEL", "dall-e-3"),
                get(dotenv, "PERSPECTIVE_API_KEY", ""),
                get(dotenv, "LOG_LEVEL", "INFO"),
                get(dotenv, "TIMEZONE", "Europe/Rome"),
                get(dotenv, "STAFF_ROLE_ID", "1379188261867749407"),
                get(dotenv, "TICKET_LOG_CHANNEL", ""),
                get(dotenv, "TICKET_CATEGORY_SUPPORT", "1379522737814638754"),
                get(dotenv, "TICKET_CATEGORY_REPORT", "1379522651500052721"),
                get(dotenv, "TICKET_CATEGORY_MINECRAFT", "1379522465340068062"),
                get(dotenv, "TICKET_CATEGORY_OTHER", "1379852660559188028"),
                get(dotenv, "TRANSCRIPT_CHANNEL_SUPPORT", "1382820968287699054"),
                get(dotenv, "TRANSCRIPT_CHANNEL_REPORT", "1382821175968665621"),
                get(dotenv, "TRANSCRIPT_CHANNEL_MINECRAFT", "1382821283309420706"),
                get(dotenv, "TRANSCRIPT_CHANNEL_OTHER", "1382821394135388211"),
                get(dotenv, "TICKET_ARCHIVE_ENABLED", "true").equalsIgnoreCase("true"),
                get(dotenv, "TICKET_DM_ENABLED", "true").equalsIgnoreCase("true"),
                parsePositiveInt(dotenv, "TICKET_INACTIVE_CLOSE_HOURS", 168),
                get(dotenv, "TICKET_QUESTIONS_SUPPORT", ""),
                get(dotenv, "TICKET_QUESTIONS_REPORT", ""),
                get(dotenv, "TICKET_QUESTIONS_MINECRAFT", ""),
                get(dotenv, "TICKET_QUESTIONS_OTHER", "")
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

    public BotConfig bot() {
        return botConfig;
    }

}
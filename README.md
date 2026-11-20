<!-- ===== FILE: DiscordBotV2/README.md ===== -->
# DiscordBotV2

Bot Discord "all-in-one" scritto in Java con JDA 5.x: moderazione, ticket, chat AI (OpenAI),
generazione immagini (DALL-E 3), embed builder, musica, livelli, economia, giveaway, reminder,
automod/anti-raid e utility varie.

## Requisiti

- JDK 17 o superiore installato (testato per compatibilita' bytecode fino a JDK 25)
- Maven 3.9+
- Un'applicazione Discord con bot creata su https://discord.com/developers/applications
  - Intents privilegiati da abilitare nel pannello Discord: **Server Members Intent** e
    **Message Content Intent**
- Una API key OpenAI (usata per `/ai`, `/ai-summarize`, `/translate` e `/imagine`)

## Setup

```bash
# 1. Copia il file di configurazione
cp .env.example .env

# 2. Modifica .env e inserisci:
#    - DISCORD_TOKEN (token del bot)
#    - OWNER_ID (il tuo ID utente Discord)
#    - OPENAI_API_KEY

# 3. Compila il progetto
mvn clean package

# 4. Avvia il bot
java -jar target/DiscordBotV2.jar
```

Al primo avvio viene creato automaticamente il database SQLite nel percorso indicato da
`DATABASE_PATH` (default `./data/DiscordBotV2.db`) e viene applicato lo schema definito in
`src/main/resources/Schema.sql`.

## Configurazione AI

- **Chat**: OpenAI, modello `gpt-4o-mini` (configurabile con `OPENAI_MODEL`)
- **Immagini**: OpenAI, modello `dall-e-3` (configurabile con `OPENAI_IMAGE_MODEL`)
- **Moderazione risposte AI**: opzionale via Perspective API (`PERSPECTIVE_API_KEY`); se non
  impostata, il controllo di tossicita' sulle risposte pubblicate in `ai_channel` viene saltato

## Hosting

Pensato per esecuzione locale (`java -jar target/DiscordBotV2.jar`) o su una VPS Linux con lo stesso
comando all'interno di una sessione `screen`/`tmux` o di un service `systemd`. Sharding
disabilitato (adatto a bot presenti in meno di 2500 server).

## Struttura del progetto

```
DiscordBotV2/
├── pom.xml
├── .env.example
├── config/
│   └── config.json
└── src/main/
    ├── java/com/discordbotv2/
    │   ├── Main.java, Bot.java
    │   ├── config/         → caricamento .env e config.json
    │   ├── database/       → connection pool, DAO, model
    │   ├── commands/       → un package per categoria di comandi
    │   ├── listeners/      → listener eventi JDA
    │   ├── services/       → logica di business (ticket, AI, automod, musica, ...)
    │   ├── panels/         → embed + componenti riutilizzabili (pannelli ticket, config, help)
    │   ├── utils/          → classi di utilita' trasversali
    │   └── exceptions/     → eccezioni custom del bot
    └── resources/
        ├── logback.xml
        └── Schema.sql
```

## Categorie di comandi

| Categoria    | Permesso richiesto          | Esempi |
|--------------|------------------------------|--------|
| Moderazione  | `MODERATE_MEMBERS`           | `/ban`, `/timeout`, `/warn`, `/automod` |
| Ticket       | `MANAGE_CHANNELS`            | `/ticket-panel`, `/ticket-close`, `/ticket-claim` |
| AI           | `USE_APPLICATION_COMMANDS`   | `/ai`, `/imagine`, `/translate` |
| Embed        | `MANAGE_MESSAGES`            | `/embed-create`, `/embed-send` |
| Utility      | —                             | `/userinfo`, `/poll`, `/reminder`, `/ping` |
| Musica       | —                             | `/play`, `/queue`, `/skip` |
| Giochi       | —                             | `/8ball`, `/trivia`, `/slot` |
| Economia     | —                             | `/daily`, `/work`, `/shop` |
| Livelli      | —                             | `/rank`, `/level-reward` |
| Config       | `MANAGE_GUILD`               | `/setup`, `/welcome`, `/starboard` |
| Owner        | solo `OWNER_ID`               | `/eval`, `/broadcast`, `/blacklist` |

## Stato di avanzamento (generazione a blocchi)

- [x] Blocco 1 — pom.xml, .env.example, .gitignore, README.md
- [ ] Blocco 2 — Schema.sql, Database.java, DAO, model
- [ ] Blocco 3 — Main.java, Bot.java, Config.java, BotConfig.java, logback.xml
- [ ] Blocco 4 — Command.java, AbstractCommand.java, CommandManager.java, utils
- [ ] Blocco 5 — Listener (9 file)
- [ ] Blocco 6 — Sistema ticket
- [ ] Blocco 7 — Moderazione, automod, anti-raid, anti-spam
- [ ] Blocco 8 — AI (chat + immagini)
- [ ] Blocco 9 — Embed builder
- [ ] Blocco 10 — Livelli, economia, giveaway, reminder
- [ ] Blocco 11 — Musica
- [ ] Blocco 12 — Utility, giochi, config, owner, panels
- [ ] Blocco 13 — Test JUnit e istruzioni finali

## Note

Il progetto e' stato generato in questo ambiente senza accesso di rete: le coordinate Maven
sono corrette al meglio delle informazioni disponibili, ma la prima `mvn clean package` sulla
tua macchina va considerata come verifica definitiva. Se una dipendenza (in particolare
`jda-chewtils-commons` o `lavaplayer-fork`, entrambe su JitPack) risultasse irraggiungibile o
con coordinate diverse da quelle pubblicate, segnalalo e la correggo nel blocco successivo.

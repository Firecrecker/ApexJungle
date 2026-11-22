<!-- ===== FILE: DiscordBotV2/README.md ===== -->
# DiscordBotV2

Bot Discord "all-in-one" scritto in Java con JDA 5.x: moderazione, ticket, chat AI (OpenAI),
generazione immagini (DALL-E 3), embed builder, livelli, economia, giveaway, reminder,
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

### Hosting

La repository contiene `.env.example` con i nomi delle variabili, non il file `.env` reale:
non caricare token o chiavi segrete su GitHub, anche se la repository è privata. Nel pannello
del servizio imposta almeno `DISCORD_TOKEN` e `OWNER_ID`; aggiungi le chiavi API e gli ID
canale/ruolo che usi per le funzionalità attive.

Per i ticket, gli ID delle categorie Discord e dei canali transcript del server La Giungla sono
gia' preconfigurati in `Config.java` e `.env.example`. Puoi sovrascriverli con le variabili
`TICKET_CATEGORY_SUPPORT`, `TICKET_CATEGORY_REPORT`, `TICKET_CATEGORY_MINECRAFT`,
`TICKET_CATEGORY_OTHER` e i corrispondenti `TRANSCRIPT_CHANNEL_*`. Il bot non crea categorie e
non usa canali di ripiego. Il ruolo staff predefinito per la gestione e chiusura dei ticket è
`1379188261867749407`; gli amministratori possono comunque chiuderli. `TICKET_LOG_CHANNEL` è
facoltativo. Se hai gia' un database, mantieni in `DATABASE_PATH` il percorso esistente.

Ogni utente puo' avere un ticket aperto per categoria. I canali usano il nome
`utente-numero` (ad esempio `firecrecker-1`); la numerazione e' progressiva per server,
condivisa tra le categorie e conservata nel database anche dopo chiusure e riavvii.
Il pannello inviato con `/ticket` resta nel canale Discord dopo un riavvio: i componenti usano
ID stabili gestiti dai listener registrati all'avvio, quindi non occorre reinviare il pannello.
Per conservare i dati SQLite tra i riavvii dell'hosting, configura `DATABASE_PATH` su uno storage
persistente del provider.

Compila il JAR con `mvn clean package`, caricalo nella cartella principale del server e imposta
`STARTUP_FILE=DiscordBotV2.jar`.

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
    │   ├── services/       → logica di business (ticket, AI, automod, ...)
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
| Ticket       | `/ticket`: `ADMINISTRATOR`; `/close`: staff o admin | `/ticket`, `/close` |
| AI           | `USE_APPLICATION_COMMANDS`   | `/ai`, `/imagine`, `/translate` |
| Embed        | `MANAGE_MESSAGES`            | `/embed-create`, `/embed-send` |
| Utility      | —                             | `/userinfo`, `/poll`, `/reminder`, `/ping` |
| Giochi       | —                             | `/8ball`, `/trivia`, `/slot` |
| Economia     | —                             | `/daily`, `/work`, `/shop` |
| Livelli      | —                             | `/rank`, `/level-reward` |
| Config       | `MANAGE_GUILD`               | `/setup`, `/welcome`, `/starboard` |
| Owner        | solo `OWNER_ID`               | `/eval`, `/broadcast`, `/blacklist` |

## Aggiornamenti recenti

- I ticket usano gli ID delle categorie Discord preconfigurati; ogni utente puo' avere un ticket
  aperto per categoria, con numerazione globale persistente e transcript per categoria.
- Aggiunti pannelli persistenti per i ruoli colore e gioco, configurabili con `/setup_colori`
  e `/setup_giochi`; le opzioni sono salvate nello schema SQLite.
- La selezione colore è esclusiva; i ruoli gioco si possono attivare e disattivare singolarmente.
- Rinominata l'identità applicativa in `DiscordBotV2`, inclusi package Java, coordinate Maven,
  log e nome dell'artefatto.
- I comandi slash vengono pubblicati globalmente e le copie locali dei server vengono rimosse
  per evitare duplicati.
- I footer degli embed generati dal bot riportano `by La Giungla`.
- La versione applicativa `1.8.2` viene registrata al completamento della connessione Discord.
- Corretto un errore SQL nello schema SQLite che impediva l'avvio del bot.

## Releases

La versione applicativa riportata dal bot è `1.8.5` (`BOT_VERSION`). Il JAR eseguibile
`DiscordBotV2.jar` viene generato con Maven.

## Packages

Il progetto genera un JAR eseguibile con Maven:

```bash
mvn clean package
```

Il file risultante è `target/DiscordBotV2.jar`; lo stesso artefatto è disponibile nella root
della repository come `DiscordBotV2.jar` per gli hosting collegati direttamente al repository.
Non viene pubblicato un package Maven su GitHub Packages.

## Contributors

La lista dei contributori è generata automaticamente da GitHub sulla base della cronologia
dei commit; consulta il riquadro **Contributors** della repository per la lista aggiornata.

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

### Hosting

La repository contiene `.env.example` con i nomi delle variabili, non il file `.env` reale:
non caricare token o chiavi segrete su GitHub, anche se la repository è privata. Nel pannello
del servizio imposta almeno `DISCORD_TOKEN` e `OWNER_ID`; aggiungi le chiavi API e gli ID
canale/ruolo che usi per le funzionalità attive.

Per la musica configura un nodo **Lavalink v4** che gestisci: imposta `LAVALINK_URI`
(`ws://host:2333` o `wss://host:443`) e `LAVALINK_PASSWORD` come variabili segrete del pannello.
Senza entrambe, il bot si avvia ma i comandi musica segnalano che Lavalink non è configurato.
La ricerca dipende dalle sorgenti/plugin abilitati sul nodo; il bot non aggira restrizioni di
accesso dei provider. Se hai già un database, mantieni in `DATABASE_PATH` il percorso esistente.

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
| Musica       | ruolo `1573423791399370772`    | `/play`, `/queue`, `/skip`, `/stop` |
| Giochi       | —                             | `/8ball`, `/trivia`, `/slot` |
| Economia     | —                             | `/daily`, `/work`, `/shop` |
| Livelli      | —                             | `/rank`, `/level-reward` |
| Config       | `MANAGE_GUILD`               | `/setup`, `/welcome`, `/starboard` |
| Owner        | solo `OWNER_ID`               | `/eval`, `/broadcast`, `/blacklist` |

## Aggiornamenti recenti

- Aggiunti `/play`, `/queue`, `/skip` e `/stop` tramite nodo Lavalink v4; possono usarli solo i membri
  con il ruolo `1573423791399370772`. Il bot deve avere i permessi `VOICE_CONNECT` e
  `VOICE_SPEAK` nel canale vocale. `/stop` svuota la coda e disconnette il bot; errori di stream
  fermano la coda e fanno uscire il bot dalla vocale.
- Aggiunti pannelli persistenti per i ruoli colore e gioco, configurabili con `/setup_colori`
  e `/setup_giochi`; le opzioni sono salvate nello schema SQLite.
- La selezione colore è esclusiva; i ruoli gioco si possono attivare e disattivare singolarmente.
- Rinominata l'identità applicativa in `DiscordBotV2`, inclusi package Java, coordinate Maven,
  log e nome dell'artefatto.
- I comandi slash vengono pubblicati globalmente e le copie locali dei server vengono rimosse
  per evitare duplicati.
- La versione applicativa `1.7.0` viene registrata al completamento della connessione Discord.
- Corretto un errore SQL nello schema SQLite che impediva l'avvio del bot.

## Releases

La versione applicativa riportata dal bot è `1.7.0` (`BOT_VERSION`). Il JAR eseguibile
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

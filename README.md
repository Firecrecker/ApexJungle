# ApexJungle

> **Stato: Beta**

Bot Discord scritto in Java con JDA 5.x. Il repository include ticket con transcript,
pannelli persistenti per ruoli colore e giochi, gestione di embed salvati e comandi informativi
per il server.

## Funzioni disponibili

- Ticket per supporto, report, Minecraft e richieste varie.
- Pannello ticket persistente con duplicati impediti per utente e categoria.
- Transcript salvato prima della chiusura e eliminazione del canale ticket.
- Pannelli persistenti per assegnare ruoli colore o giochi.
- Creazione, modifica, invio ed eliminazione di embed salvati nel database.
- Comandi informativi per regolamento Minecraft, stato/server Minecraft e candidature.
- Database SQLite locale con schema creato automaticamente.

Il bot non contiene al momento comandi slash AI, moderazione completa, economia, livelli,
giveaway, reminder o automod. Le chiavi `OPENAI_*` e `PERSPECTIVE_API_KEY` presenti nel file
`.env.example` non sono utilizzate da alcun comando disponibile.

## Requisiti

- JDK 17 o superiore.
- Maven 3.9 o superiore.
- Un'applicazione Discord con bot creata nel Developer Portal.
- Permesso `Manage Roles` sul ruolo del bot per i pannelli ruolo.
- Permessi `Manage Channels` e `Manage Roles` per la creazione e gestione dei ticket.
- Intent privilegiato `Message Content Intent` necessario per archiviare i messaggi dei ticket.
- Intent `Server Members Intent` necessario per recuperare membri nei ticket e nei menu contestuali.

## Configurazione

```bash
# 1. Copia l'esempio
cp .env.example .env

# 2. Imposta almeno
# DISCORD_TOKEN=token_del_bot
# OWNER_ID=id_utente_discord

# 3. Compila
mvn clean package

# 4. Avvia
java -jar target/ApexJungle.jar
```

Il database SQLite viene creato automaticamente nel percorso `DATABASE_PATH`
(default `./data/ApexJungle.db`). Lo schema iniziale è in `src/main/resources/Schema.sql`.

Le impostazioni principali sono:

| Variabile | Uso |
|---|---|
| `DISCORD_TOKEN` | Token del bot, obbligatorio |
| `OWNER_ID` | ID dell'utente proprietario |
| `DATABASE_PATH` | Percorso del database SQLite |
Non inserire token o chiavi in Git. Il file `.env` reale è escluso da `.gitignore`.

## Configurazione ticket da Discord

L'amministratore può usare `/ticket-config` e scegliere nel pannello:

- **Generali**: ruolo staff, canale log, archivio messaggi, ticket via DM e ore di inattività.
- **Supporto / Report / Minecraft / Altro**: nome, emoji, categoria Discord, canale transcript
  e domande pre-ticket (separate da `;`).
- **Aggiungi categoria**: crea categorie ticket illimitate con chiave, nome, emoji,
  categoria Discord e canale transcript personali.
- **Gestisci categorie**: modifica o disattiva categorie personalizzate già create.

La configurazione viene validata e salvata nel database SQLite. Le ID Discord non sono più
necessarie nel `.env`; il bot usa esclusivamente gli ID salvati dal pannello.
Prima di aprire ticket, configura un ruolo staff in **Generali**; ogni categoria deve puntare
a una categoria Discord e a un canale testuale transcript esistenti. Il bot deve avere il
permesso **Gestisci canali** e poter inviare messaggi nel canale transcript.

## Comandi disponibili

### Ticket

| Comando | Permesso | Descrizione |
|---|---|---|
| `/ticket` | Amministratore | Invia il pannello persistente di apertura ticket |
| `/ticket-config` | Amministratore | Configura categorie, staff, log, DM, archivio e inattività |
| `/close` | Staff o amministratore | Salva il transcript e chiude il ticket corrente |
| `/claim` | Staff o amministratore | Prende in gestione il ticket corrente |
| `/release` | Staff o amministratore | Rilascia il ticket allo staff |
| `/transfer` | Staff o amministratore | Trasferisce il claim a un membro dello staff |
| `/move` | Staff o amministratore | Sposta il ticket tra le categorie |
| `/transcript` | Staff o amministratore | Invia il transcript del ticket senza chiuderlo |
| `/new` | Qualsiasi membro | Apre un ticket con selezione categoria |
| `/add` | Staff o membro autorizzato | Aggiunge un membro al ticket |
| `/remove` | Staff o membro autorizzato | Rimuove un membro dal ticket |
| `/topic` | Staff o membro | Cambia l'argomento tramite modale |
| `/priority` | Staff | Imposta priorità alta, media o bassa |
| `/tickets` | Qualsiasi membro | Elenca i ticket aperti propri |
| `/force-close` | Staff | Chiude immediatamente un ticket con motivo |
| `/tag` | Staff / membri | Invia o salva una risposta rapida |
| `/ticket-help` | Qualsiasi membro | Mostra i comandi ticket |

Ogni utente può avere un ticket aperto per categoria. I ticket si chiamano `utente-numero`,
con numerazione globale per server conservata nel database. Il pannello ticket resta utilizzabile
dopo il riavvio del bot grazie agli ID componenti persistenti.

Le categorie non-report chiedono un argomento tramite modale prima della creazione. Ogni ticket
aperto mostra pulsanti per claim, release, transcript e chiusura. Lo staff può anche usare i
comandi `/transfer` e `/move` per organizzare i ticket tra membri e categorie.
Messaggi, allegati testuali e riferimenti vengono archiviati nel database SQLite.
I ticket possono essere aperti anche tramite DM dalla configurazione generale.
La chiusura automatica degli ticket inattivi è configurabile dal pannello `/ticket-config`.

Il canale viene eliminato solo dopo la chiusura riuscita. Se il transcript non può essere creato,
inviato o supera 8 MiB, il ticket resta aperto.

### Embed

| Comando | Permesso | Descrizione |
|---|---|---|
| `/embed-create` | Gestione messaggi | Crea e salva un embed |
| `/embed-list` | Gestione messaggi | Elenca gli embed salvati nel server |
| `/embed-send` | Gestione messaggi | Invia un embed salvato in un canale |
| `/embed-edit` | Gestione messaggi | Modifica titolo, descrizione, colore, footer, immagine o thumbnail |
| `/embed-delete` | Gestione messaggi | Elimina un embed salvato |
| `/embed-addbutton` | Gestione messaggi | Aggiunge un bottone link a un embed |
| `/embed-removebutton` | Gestione messaggi | Rimuove un bottone da un embed |
| `/embed-buttons` | Gestione messaggi | Elenca i bottoni configurati su un embed |

Gli embed possono usare URL o allegati. Gli identificativi embed sono salvati nel database SQLite
insieme al server in cui sono stati creati.

### Pannelli ruolo

| Comando | Permesso | Descrizione |
|---|---|---|
| `/setup_colori` | Amministratore o Gestione ruoli | Configura il pannello esclusivo dei ruoli colore |
| `/setup_giochi` | Amministratore o Gestione ruoli | Configura il pannello toggle dei ruoli gioco |

Formato da usare nel modale:

```text
ID_RUOLO | Nome visualizzato | Emoji
```

Il bot valida che ogni ruolo esista, non sia integrato o pubblico e possa essere gestito dal bot.
Sono supportate fino a 25 opzioni per pannello. I pannelli possono essere inviati un'unica volta e
vengono aggiornati nelle interazioni successive; la configurazione è salvata nel database.

### Informazioni

| Comando | Permesso | Descrizione |
|---|---|---|
| `/regolamentomc` | Amministratore | Invia il regolamento Minecraft configurato nel codice |
| `/minecraft` | Amministratore | Invia le informazioni del server Minecraft |
| `/candidature` | Amministratore | Invia il pannello informazioni candidature |

## Hosting

Il bot può essere eseguito localmente o su una VPS con il comando:

```bash
java -jar ApexJungle.jar
```

### Aggiornamenti senza perdita della configurazione

La configurazione ticket e il database sono salvati nel file SQLite indicato da `DATABASE_PATH`.
Nelle installazioni Docker è usato `/data/ApexJungle.db` e `/data` è un volume persistente.
Mantieni lo stesso volume quando aggiorni il JAR o fai un nuovo deploy.

Per un deploy Docker:

```bash
docker build -t apexjungle .
docker run -d --name apexjungle \
  --env DISCORD_TOKEN="$DISCORD_TOKEN" \
  --env OWNER_ID="$OWNER_ID" \
  -v apexjungle-data:/data \
  apexjungle
```

Per gli hosting collegati al repository, usa `Dockerfile` come metodo di build e configura
`DATABASE_PATH=/data/ApexJungle.db` solo se il provider monta un disco persistente su `/data`.
Per un hosting JAR, imposta `DATABASE_PATH=./data/ApexJungle.db` su una directory persistente
e usa `ApexJungle.jar` come file di avvio. Non eliminare il servizio/database durante un aggiornamento.

Per hosting persistenti, usa `DATABASE_PATH` su storage persistente. Compila il progetto con:

```bash
mvn clean package
```

Il JAR eseguibile viene generato in `target/ApexJungle.jar`; il file `ApexJungle.jar`
presente nella root è l'artefatto aggiornato utilizzabile dagli hosting.

Lo sharding non è configurato; questa architettura è adatta a bot presenti in meno di 2500 server.

## Struttura del progetto

```text
src/main/java/com/apexjungle/
├── Bot.java
├── Main.java
├── commands/       Comandi slash e gestione pubblicazione
├── config/         Configurazione da environment/.env
├── database/       HikariCP, SQLite, DAO e modelli
├── listeners/      Listener JDA per ticket e pannelli ruolo
├── panels/         Pannelli ruolo e servizi di validazione
└── services/       Logica ticket
src/main/resources/
├── Schema.sql
└── logback.xml
```

## Release

La versione applicativa è `1.5.0`. Le release pubblicano il JAR `ApexJungle.jar` e il relativo
tag Git seguono la convenzione `vMAJOR.MINOR.PATCH`.

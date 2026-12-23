# ApexJungle

> **Stato: Beta**

Bot Discord scritto in Java con JDA 5.x. Il repository include ticket con transcript,
pannelli persistenti per ruoli colore e giochi, gestione di embed salvati e moderazione
con storico dei case.

## Funzioni disponibili

- Ticket per supporto, report, Minecraft e richieste varie.
- Pannello ticket persistente con duplicati impediti per utente e categoria.
- Transcript salvato prima della chiusura e eliminazione del canale ticket.
- Pannelli persistenti per assegnare ruoli colore o giochi.
- Creazione, modifica, invio ed eliminazione di embed salvati nel database.
- Log degli eventi del server configurabili da Discord.
- Messaggi di benvenuto e uscita e ruolo automatico per i nuovi membri.
- Giveaway con iscrizione tramite pulsante, estrazione automatica e reroll.
- Moderazione con warning, timeout, kick, ban, purge e case persistenti per server.
- Risposte dell'IA quando il bot viene taggato.
- Database SQLite locale con schema creato automaticamente.

Il bot non contiene al momento economia, livelli, reminder o automod. Le chiavi `OPENAI_*` e `PERSPECTIVE_API_KEY` presenti nel file
`.env.example` non sono utilizzate da alcun comando disponibile.

## Requisiti

- JDK 17 o superiore.
- Maven 3.9 o superiore.
- Un'applicazione Discord con bot creata nel Developer Portal.
- Permesso `Manage Roles` sul ruolo del bot per i pannelli ruolo e l'autorole.
- Permessi `Manage Channels` e `Manage Roles` per la creazione e gestione dei ticket.
- Permessi `Moderate Members`, `Kick Members`, `Ban Members`, `Manage Messages` e
  `Read Message History` per i comandi di moderazione.
- Intent privilegiato `Message Content Intent` necessario per archiviare i messaggi dei ticket.
- Intent privilegiato `Server Members Intent` **obbligatorio**: se non è attivo nel Developer Portal
  il bot non riesce a connettersi.
- Permesso `View Audit Log` per registrare ban, timeout, nickname e ruoli nei log degli eventi.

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
| `AI_API_KEY` | Chiave del servizio di IA, facoltativa |
| `AI_BASE_URL` | Indirizzo del servizio di IA (predefinito: Groq) |
| `AI_MODEL` | Modello di IA (predefinito: `openai/gpt-oss-120b`) |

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

### Moderazione

| Comando | Permesso | Descrizione |
|---|---|---|
| `/warn <utente> [motivo]` | Metti in timeout i membri | Assegna un warning |
| `/warnings <utente>` | Metti in timeout i membri | Mostra i warning attivi |
| `/clearwarns <utente>` | Metti in timeout i membri | Revoca i warning attivi conservandone lo storico |
| `/timeout <utente> <durata> [motivo]` | Metti in timeout i membri | Timeout da 1 secondo a 28 giorni (`10m`, `2h`, `7d`, `1d12h`) |
| `/kick <utente> [motivo]` | Espelli membri | Espelle un membro |
| `/ban <utente> [motivo] [giorni_messaggi_da_cancellare]` | Banna membri | Banna un utente, anche fuori dal server |
| `/unban <utente>` | Banna membri | Revoca un ban (incolla l'ID dell'utente) |
| `/purge <quantità> [utente]` | Gestisci messaggi | Elimina fino a 100 messaggi recenti del canale |
| `/modlogs <utente>` | Metti in timeout i membri | Mostra gli ultimi 15 case dell'utente |
| `/case <id>` | Metti in timeout i membri | Mostra un case del server |
| `/modconfig canale\|mostra\|disattiva` | Amministratore | Configura il canale dei log di moderazione |

Ogni azione crea un case salvato nel database. L'ID è unico in tutto il bot, quindi la numerazione
di un singolo server può avere salti. Un case con "Esito non confermato" indica che Discord non ha
risposto: verifica nel server prima di ripetere l'azione.

`/clearwarns` non cancella nulla: crea un nuovo case, disattiva i warning attivi e li collega a quel
case. I case originali restano visibili come "Revocato dal case #N".

Nessuno, amministratori compresi, può agire su membri con ruolo pari o superiore al proprio; fa
eccezione il proprietario del server. Anche il ruolo del bot deve essere più alto di quello
dell'utente. Il ruolo staff dei ticket non concede permessi di moderazione.

`/purge` ignora i messaggi più vecchi di 14 giorni e, con il filtro utente, esamina al massimo gli
ultimi 1000 messaggi del canale.

### Log degli eventi

| Comando | Permesso | Descrizione |
|---|---|---|
| `/logconfig canale <canale>` | Amministratore | Imposta il canale dei log e attiva il logging |
| `/logconfig evento <tipo> <attivo>` | Amministratore | Attiva o disattiva un tipo di evento |
| `/logconfig contenuti <attivo>` | Amministratore | Include o esclude testo e nomi degli allegati |
| `/logconfig mostra` | Amministratore | Mostra configurazione e permessi mancanti |
| `/logconfig disattiva` | Amministratore | Disattiva i log conservando le altre impostazioni |

Il logging è spento finché non viene impostato un canale. Sono attivi in partenza messaggi eliminati
e modificati, ingressi e uscite, ban, timeout e nickname; ruoli e canali vocali vanno attivati.

- **Privacy:** testo e allegati sono esclusi finché non si usa `/logconfig contenuti`. I messaggi
  recenti restano solo in memoria (massimo 10.000, per 24 ore) e non vengono salvati nel database.
  Dopo un riavvio il contenuto dei messaggi precedenti risulta "non disponibile".
- **Esclusioni:** canali ticket e relativi thread, messaggi di bot e webhook, azioni di ApexJungle.
  Le azioni di moderazione del bot sono nel canale di `/modconfig`.
- **Limiti di Discord:** non viene indicato chi ha eliminato un messaggio, la scadenza naturale di un
  timeout non genera eventi e un'uscita non è distinguibile da un'espulsione. I timeout applicati
  da AutoMod non vengono registrati.

### Benvenuto e autorole

| Comando | Permesso | Descrizione |
|---|---|---|
| `/welcome canale <canale> [tipo]` | Amministratore | Imposta e attiva il canale di benvenuto o di uscita |
| `/welcome messaggio [tipo]` | Amministratore | Apre una finestra per scrivere il messaggio |
| `/welcome ruolo <ruolo>` | Amministratore | Imposta e attiva il ruolo dei nuovi membri |
| `/welcome attiva <funzione>` | Amministratore | Riattiva una funzione già configurata |
| `/welcome disattiva [funzione]` | Amministratore | Disattiva una funzione, o tutte |
| `/welcome test` | Amministratore | Mostra l'anteprima solo a chi la richiede, con i problemi trovati |
| `/welcome mostra` | Amministratore | Mostra la configurazione attuale |

Segnaposto: `{user}`, `{server}` e `{membercount}`. Nei messaggi di uscita `{user}` è il nome.
Il benvenuto notifica solo il nuovo membro; `@everyone`, `@here` e i ruoli non generano notifiche.

- **Autorole:** il ruolo deve essere inferiore a quello del bot e di chi lo configura, e non può avere
  permessi amministrativi o di moderazione. Se il server richiede di accettare le regole, viene
  assegnato dopo l'accettazione.
- **Limiti:** i bot sono esclusi. Chi entra mentre il bot è spento non riceve né messaggio né ruolo;
  dopo un riavvio, chi doveva ancora accettare le regole può non ricevere il ruolo. Il messaggio di
  uscita viene inviato anche per chi è stato espulso o bannato.

### Giveaway

| Comando | Permesso | Descrizione |
|---|---|---|
| `/giveaway create <premio> <durata> [vincitori] [canale]` | Gestisci server | Pubblica un giveaway con il pulsante **Partecipa** |
| `/giveaway end <id>` | Gestisci server | Conclude subito ed estrae i vincitori |
| `/giveaway reroll <id> [numero]` | Gestisci server | Estrae altri vincitori tra chi non ha ancora vinto |

L'ID è in fondo al messaggio del giveaway. Durata da 1 minuto a 28 giorni, fino a 20 vincitori e
20 giveaway attivi per server. Nel canale il bot deve poter vedere, scrivere e incorporare link.

- Scadenze e contatore dei partecipanti vengono controllati ogni 15 secondi. I giveaway scaduti a bot
  spento vengono conclusi all'avvio.
- Chi non è più nel server non può vincere. Il reroll non annulla i vincitori precedenti.
- Se il bot si spegne subito dopo l'annuncio, questo può essere ripetuto con gli stessi vincitori.

### IA

| Comando | Permesso | Descrizione |
|---|---|---|
| `/ai attiva` | Amministratore | Attiva le risposte a chi tagga il bot |
| `/ai disattiva` | Amministratore | Disattiva le risposte |
| `/ai canale [canale]` | Amministratore | Limita l'IA a un canale; vuoto per tutti |
| `/ai limite <risposte>` | Amministratore | Risposte al giorno nel server (predefinito: 50) |
| `/ai mostra` | Amministratore | Mostra la configurazione e l'uso di oggi |

Richiede `AI_API_KEY`, ad esempio una chiave gratuita di [Groq](https://console.groq.com). L'IA parte spenta.

- **Privacy:** al servizio esterno arrivano solo il messaggio che tagga il bot e quello a cui eventualmente
  risponde, senza nomi utente aggiunti. Le conversazioni non vengono salvate. Avvisa i membri del server e
  verifica che il servizio scelto non usi i messaggi per addestrare modelli: Discord lo vieta.
- **Esclusioni:** bot, webhook, `@everyone`, ruoli e canali ticket.
- **Limiti:** una richiesta ogni 15 secondi per utente. L'IA può sbagliare, non ricorda i messaggi
  precedenti e non esegue comandi. Il piano gratuito è condiviso tra tutti i server del bot.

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
├── listeners/      Listener JDA per ticket, pannelli ruolo, log eventi, benvenuto, giveaway e IA
├── panels/         Pannelli ruolo e servizi di validazione
└── services/       Logica ticket, moderazione, log eventi, benvenuto, giveaway e IA
src/main/resources/
├── Schema.sql
└── logback.xml
```

## Release

La versione applicativa è `1.5.3` (Beta). Le release pubblicano il JAR `ApexJungle.jar` e il relativo
tag Git seguono la convenzione `vMAJOR.MINOR.PATCH`.

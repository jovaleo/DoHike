# DoHike – specifica di progetto

27 dicembre 2026 · bozza da rivedere

## Obiettivo

Un'app Android personale per camminare sui sentieri. La funzione centrale: si tocca sulla mappa un punto di partenza e uno di arrivo, e il percorso passa dai sentieri invece che in linea retta.

Due punti fermi:

- **Solo a piedi.** Niente scelta tra bici, auto e piedi: regole di calcolo e tempi sono sempre quelli di chi cammina.
- **Uso personale.** Si installa dalle release di GitHub, non dal Play Store. Il codice è open source, con licenza MIT.

## Mappe e sentieri

I sentieri vengono da OpenStreetMap, dove li inseriscono i volontari e il CAI.

- **Oggi, con la rete:** la mappa topografica di OpenTopoMap, con curve di livello, e sopra i percorsi segnati di Waymarked Trails. La mappa topografica è schiarita, ma boschi e curve di livello si vedono ancora. Di viola resta solo il percorso calcolato: i sentieri del CAI sono rossi, con il tratto che dice la difficoltà, e tutti gli altri itinerari sono rosso chiaro. Le immagini già viste restano sul telefono; dopo un mese, se c'è la rete, si riscaricano. Quelle arrivate a metà si buttano e si richiedono.
- **Google Maps, con la rete:** dal menu si apre la vista satellite nel punto che si sta guardando, per vedere cosa c'è intorno. Se c'è un percorso si può anche mandare a Google Maps i suoi punti, al massimo 9 oltre a partenza e arrivo, con un tracciato a piedi che ricalcola Google, oppure farsi portare in auto alla partenza. Dentro DoHike le immagini di Google non si usano.
- **Ricerca dei posti, con la rete:** si scrive il nome di una cima, una foce o un paese e lo si sceglie dall'elenco, prima quelli vicini. La mappa si sposta lì, uno spillo segna il punto e il posto si può aggiungere al percorso. Usa Nominatim, il servizio di OpenStreetMap: una ricerca alla volta, solo quando la si chiede.
- **Senza rete:** un file per zona da scaricare una volta, disegnato dal telefono con Mapsforge. Sono le mappe di OpenAndroMaps, con curve di livello ogni 10 metri. Le zone sono due: Italia Nord, fino a 43° di latitudine, che comprende quasi tutta la Toscana, e Italia Sud. Dal menu si passa dalla mappa online a quella salvata.
- **Aggiornare:** la mappa salvata e i dati dei sentieri che servono a calcolare i percorsi non scadono. «Mappe» dice di quando sono e quanto occupano e, se c'è la rete, se è uscita una versione nuova. Si scarica solo se lo si chiede, e quella di prima resta finché la nuova non è completa e controllata. Le mappe escono all'incirca ogni mese; i dati dei sentieri li rifanno molto più spesso, quindi l'elenco lo segnala solo quando quelli sul telefono sono indietro di almeno tre mesi.
- **Stile della mappa salvata:** è dell'app (`core/src/main/resources/tema`): poche cose, e prima di tutto i sentieri. Quelli segnati sono rossi con il loro numero, gli altri grigi. Il tratto dice la difficoltà. Tra i segnati è continuo fino a T2, spezzato per T3 e dove ci sono corde o scale, a puntini da T4 in su e per le ferrate; tra gli altri è a trattini fino a T2 e a puntini da T3 in su. Se OpenStreetMap non dice la difficoltà il tratto è quello dei facili, e la legenda lo ricorda.
- **Nomi e numeri della mappa salvata:** sono grandi come le altre scritte del telefono e stanno sopra alla linea del percorso, che altrimenti copre proprio il numero del sentiero da seguire. Si scelgono tutti insieme per lo schermo intero, così nessuno copre l'altro: se manca il posto vengono prima i rifugi, poi i segni degli impianti, i paesi e le cime. I numeri dei sentieri si ripetono, quindi lasciano il posto ai nomi. Sono scritti dritti, perché seguendo le curve un 1 sembra un 7.
- **Rotazione:** la mappa si gira con due dita. Quando il nord non è in alto compare a destra una bussola: toccandola la mappa si raddrizza. I segni e i numeri restano dritti.
- **Impianti:** funivie, ovovie e seggiovie sono in evidenza su entrambe le mappe, anche senza rete, con un segno per tipo, una freccia che dice da che parte salgono e da vicino il nome. I tracciati sono dentro l'app, ricavati da OpenStreetMap (`strumenti/impianti`): non dicono se un impianto è aperto. Il verso viene dalle quote delle stazioni: dove non è certo, per esempio perché l'impianto è in piano, la freccia non c'è.
- **Legenda:** dalla voce «Mappe» del menu si apre la spiegazione dei segni dell'app, dei colori del profilo e dei segni della mappa in uso: difficoltà dei sentieri, strade, rifugi, funivie, ovovie e seggiovie.

I servizi online sono tenuti da volontari: vanno bene per l'uso personale, non per scaricare intere regioni.

## Schermata

- **In alto:** niente, per lasciare libera la mappa. Solo mentre si registra o si riguarda un'uscita c'è il riquadro con i numeri.
- **Pulsanti:** sulla mappa restano solo quelli che servono spesso: in basso a sinistra il menu e le frecce per annullare e rimettere un cambiamento, che compaiono quando servono, a destra la propria posizione e, se la mappa è girata, la bussola. Il menu ha due sottomenu, «Uscite» per registrarne una o rivedere quelle salvate e «Percorsi» per salvare quello sulla mappa o riaprirne uno, e poi ricerca dei posti, mappe, Google Maps e informazioni. Tenendo premuto un pulsante compare che cosa fa.
- **Fonti della mappa:** la scritta che le dice si vede per sette secondi quando si apre l'app e quando si cambia mappa, poi sparisce e lascia libera la mappa. OpenStreetMap lo permette, purché le fonti si ritrovino facilmente: stanno nel menu, in «Informazioni». Sull'immagine da condividere restano sempre.
- **Colori:** i riquadri (pannello, numeri dell'uscita, menu e finestre) seguono il tema del telefono: bianchi con quello chiaro, neri con quello scuro, che su molti schermi consuma meno batteria. Mappa, pulsanti e immagine da condividere restano chiari. Se il tema cambia mentre si scarica qualcosa, i riquadri lo seguono alla fine.
- **Tasto indietro:** chiude prima i dettagli del percorso o l'uscita che si riguarda, e solo dopo esce dall'app.
- **Spazio:** la posizione, i posti cercati e i percorsi si centrano nella parte di mappa che i riquadri lasciano libera. Se il pannello copre il punto appena toccato, la mappa si sposta.
- **Primo avvio:** si accetta l'avvertenza, che dice che l'app può sbagliare e che ognuno la usa a proprio rischio e pericolo; chi non accetta esce. Poi un messaggio spiega come si sceglie un percorso.
- **Versioni nuove di DoHike:** quando si apre l'app o ci si torna, se c'è la rete, l'app guarda se su GitHub è uscita una release più nuova e chiede se scaricarla. Con «Non ora» non lo richiede fino al giorno dopo, a meno che ne esca un'altra. Finito lo scaricamento si apre la finestra di Android che installa la versione nuova sopra quella di prima, e i dati restano; la prima volta bisogna permettere a DoHike di installare app. Per aggiornarla Android chiude l'app, quindi durante un'uscita o un altro scaricamento non lo chiede.
- **Informazioni:** dal menu si leggono, anche senza rete, la versione dell'app, da dove vengono mappe e dati, l'avvertenza e i testi delle licenze di DoHike e delle parti di cui è fatta.
- **Permessi:** si chiedono quando servono. Se la posizione è spenta, o il permesso è stato negato due volte, l'app lo dice e porta alle impostazioni.

## Calcolo del percorso

- **Motore:** BRouter (licenza MIT), dentro l'app. Calcola sul telefono, senza rete, con i dati scaricati prima per zona. L'app li chiede la prima volta che servono: un quadrato di 5 gradi, circa 80 MB per la Toscana. Se la rete cade, lo scaricamento riprende da dove era.
- **Regole:** il profilo `hiking-mountain`, che preferisce i percorsi segnati e scarta i sentieri oltre una difficoltà massima (scala SAC, da T1 a T6): di partenza T2, che lascia fuori i sentieri per escursionisti esperti (EE) e i tratti con corde o catene. Le ferrate sono sempre vietate, qualunque sia il limite.
- **Grado del CAI:** in Toscana la difficoltà SAC spesso manca. Se il sentiero è segnato, l'app riconosce di quale sentiero del CAI si tratta e ne prende il grado: T ed E di solito non superano T2; EE ed EEA possono superarlo, e lì l'app avvisa. Il grado vale per tutto il sentiero, cioè per il suo punto più difficile: dove ne passa più d'uno conta quindi il più basso. I sentieri vengono da Waymarked Trails, che li ricava da OpenStreetMap. Si chiedono, con la rete, solo per le zone del percorso, in quadrati di circa 7 km; restano sul telefono e dopo un mese si richiedono.
- **Difficoltà non indicata:** i sentieri di cui non si sa né l'una né l'altra restano ammessi, ma l'app avvisa con quanti chilometri sono e fa vedere dove. Lì, e sui sentieri che per il CAI sono da esperti, la linea del percorso dentro è chiara, e di viola restano solo i lati. Strade, strade forestali, piste ciclabili, marciapiedi e vialetti non contano, a meno che il fondo o altre indicazioni dicano che sono sentieri. Accanto ai numeri del percorso compare il grado più alto tra quelli indicati.
- **Correzioni:** un punto intermedio obbliga il percorso a passare di lì. Un punto si mette toccando la mappa o tenendo premuto. I punti si percorrono nell'ordine in cui si toccano: il primo è la partenza, l'ultimo l'arrivo, quelli in mezzo sono i punti intermedi. Sulla mappa sono numerati, con il numero di lato per non coprire il punto. Per spostarne uno si tiene premuto il punto o il suo numero, finché il telefono vibra, e lo si trascina: il punto sta un po' sopra al dito, per vedere dove va, e quando si lascia il percorso si ricalcola. Con un secondo dito si rinuncia.
- **Inverti:** scambia partenza e arrivo. La strada è la stessa; cambiano tempo, salita e discesa. Se c'è il ritorno si parte sempre dallo stesso posto, ma si fa il giro nell'altro verso.
- **Ritorno:** chiude il giro alla partenza, e i numeri diventano quelli di andata e ritorno insieme. Prima si torna per la stessa strada; toccando poi la mappa i punti nuovi valgono solo per il ritorno, e l'arrivo resta alla partenza. Se si sposta la partenza si sposta anche l'arrivo, e viceversa. Premendo di nuovo «Ritorno» si toglie.
- **Quando servono:** «Inverti» è spento se si torna per la stessa strada, «Ritorno» se il percorso finisce già a meno di 100 metri da dove comincia. Valgono anche per un percorso preso da un file, che però torna solo per la stessa strada.
- **Annullare e rimettere:** la freccia indietro annulla l'ultimo cambiamento del percorso e la freccia avanti lo rimette: punti aggiunti o spostati, percorso invertito, ritorno aggiunto o tolto, percorsi importati o riaperti e «Cancella». Un cambiamento nuovo fa dimenticare quelli annullati. Riaperta l'app restano solo i punti, compresi quelli del ritorno, che la freccia indietro toglie uno alla volta.
- **Percorsi salvati:** dal menu, in «Percorsi», si salva con un nome il percorso che è sulla mappa, anche se viene da un file, e si riaprono o si eliminano quelli salvati. Ognuno è un file GPX nella memoria dell'app, con tracciato, punti scelti, compresi quelli del ritorno, e numeri. Se il nome c'è già, l'app chiede se sostituirlo. Riaprendolo, un percorso fatto con i punti si ricalcola con i dati dei sentieri che ci sono sul telefono, quindi ha le difficoltà e si può ancora cambiare; uno importato torna com'era.
- **Pannello:** chiuso mostra distanza, tempo, salita, discesa, i comandi «Inverti» e «Ritorno» e, in breve, gli avvisi su difficoltà e maltempo. Se accanto ai numeri le scritte dei comandi non ci stanno, come con il telefono in orizzontale, restano solo i disegni. Si apre toccando i numeri o trascinandolo in su, anche partendo da un comando, e mostra profilo, chilometri di ogni grado, avviso intero, sentieri del CAI riconosciuti, meteo e pulsanti per condividere, esportare o cancellare. Il profilo ha il colore della difficoltà: verde per T1 e T, arancione per T2 ed E, rosso da T3 in su e per EE ed EEA, a righe dove non si sa, grigio sulle strade. Dove c'è posto c'è scritto anche il grado. Se i testi non ci stanno tutti scorrono, e i pulsanti restano in vista. Sul profilo ci sono i punti scelti, con gli stessi numeri e colori della mappa; se due sono troppo vicini, di uno resta un pallino senza numero.
- **Dove si è:** con il GPS acceso, anche senza registrare, il pannello mostra a che punto del percorso si è e quanta strada e quanto tempo mancano, contando le salite e le discese ancora da fare. Lo segna sul profilo quando è aperto, e su una linea sottile quando è chiuso, così la mappa resta libera. Da fermi lo dice per tutte e due le estremità. Dopo circa 60 metri di cammino, un minuto, l'app capisce da che parte si va: lo dice solo per quella e spegne il resto. Se ci si gira se ne accorge da sola, e dopo tre minuti di sosta dice di nuovo tutte e due. Con il GPS che sbaglia molto ci vuole più strada, e tra tornanti stretti può confondersi. A più di 50 metri dal percorso, al posto dei numeri c'è quanto si è lontani, e un tondino vuoto segna dove lo si è lasciato. Oltre i 4 km non mostra nulla.
- **Condividere:** «Condividi» prepara un'immagine e la manda con le app del telefono: la mappa in uso con tutto il percorso e i punti numerati, più in dettaglio dello schermo, e sotto distanza, tempo, salita, discesa, difficoltà, profilo, chilometri di ogni grado e fonti. Scarica al massimo 36 riquadri di mappa per strato, usando prima quelli già sul telefono. L'immagine non resta nella galleria.
- **Tempi:** `StimaTempi`, con la norma DIN 33466: 4 km/h in piano, 300 m/h in salita, 500 m/h in discesa; al più lungo dei due tempi si somma metà dell'altro. 10 km con 600 m di salita fanno 3 ore e mezza.

## Registrazione dell'uscita

- **Durante:** un pulsante comincia, un riquadro in alto mostra strada, tempo in cammino, salita e discesa. Continua a schermo spento, con una notifica sempre visibile come chiede Android, che dice strada, tempo e quanto manca. Se Android ferma la registrazione, un avviso invita a riprenderla. Ogni punto si salva subito: se l'app si chiude, alla riapertura l'uscita riprende e l'app dice che c'è stata un'interruzione.
- **Batteria:** molti telefoni, per risparmiarla, chiudono le app a schermo spento. Alla prima uscita, e se la registrazione si è interrotta, l'app chiede di poter lavorare senza questo limite.
- **Con un percorso sulla mappa:** il riquadro dice quanta strada e quanta salita mancano, a che ora si arriva e se è dopo il tramonto, calcolato sul telefono senza rete. Nelle andate e ritorno e negli anelli lo stesso posto si incontra due volte: l'app capisce qual è dalla strada fatta fin lì. Dice anche quando si è lontani dal percorso, quando il GPS è spento o senza segnale e quando il risparmio energetico lo fermerebbe a schermo spento.
- **Tornare indietro:** con «Inverti», alla meta o anche prima, il riquadro riparte subito da quanto manca per tornare. Senza toccare nulla lo fa da solo, quando l'app capisce che si cammina verso la partenza. Se il ritorno si aggiunge prima di partire, ora di arrivo e tramonto valgono per tutto il giro.
- **Tocchi involontari:** mentre si registra, o con un percorso importato, un tocco non cambia il percorso: bisogna tenere premuto. Mentre si registra, cancellarlo, invertirlo, aggiungere o togliere il ritorno e annullare o rimettere un cambiamento chiedono conferma.
- **Percorso conservato:** il percorso sulla mappa resta anche se si chiude l'app, e alla riapertura si riprende da lì.
- **Pulizia del segnale:** si scartano le posizioni imprecise, da fermi o impossibili a piedi. Che si è fermi lo dice la velocità misurata dal satellite.
- **Tempo in cammino:** le soste non contano. Su una salita ripida si va piano quasi come da fermi, quindi una sosta si riconosce perché tra due punti è passato più di 2,5 volte il tempo che serve su quella pendenza, e almeno un minuto.
- **Salita e discesa:** in altezza il GPS sbaglia di 5-15 metri, e a sommare gli errori una passeggiata in piano diventerebbe una montagna. Quando si è sul percorso si usa quindi la quota dei sentieri; altrove quella del GPS, che cambia solo oltre il suo errore. I dislivelli sotto gli 8 metri non contano, né qui né nei percorsi calcolati.
- **Foto:** durante l'uscita un pulsante apre la fotocamera. La foto finisce nella galleria e sulla mappa compare dove si era; toccandola si apre.
- **Archivio:** un file GPX per uscita, nella memoria dell'app. Si riguarda sulla mappa o si elimina.

## Meteo

Con la rete, sotto i numeri del percorso compare una riga con il tempo previsto da adesso all'arrivo, nel punto più alto: cielo, temperatura, pioggia, raffiche di vento e ora del tramonto. Toccandola si vedono le ore che restano di oggi e quelle di domani, dalle 5 alle 21. Con temporali, neve o raffiche da 60 km/h in su la riga diventa un avviso, che si legge anche a pannello chiuso. Se in cammino manca la rete restano le ultime previsioni ricevute. Le previsioni sono di Open-Meteo (CC BY 4.0), gratuite e senza chiave.

## File GPX e avviso

- **Importare:** dall'elenco delle uscite si apre un file GPX, che compare come percorso. La difficoltà nel file non c'è: l'app cerca quella dei sentieri del CAI, e il resto lo dà come non indicato, con la linea chiara.
- **Esportare:** sia i percorsi calcolati sia le uscite registrate, dove si vuole.
- **Avviso:** se si registra con un percorso sulla mappa, il telefono suona e vibra quando ci si allontana di oltre 50 metri, più l'errore del GPS, per tre posizioni di fila. Comincia a controllare solo dopo che si è saliti sul percorso.

## Tecnologie

| Parte | Scelta | Perché |
| --- | --- | --- |
| Linguaggio | Kotlin | È quello nativo di Android: GPS a schermo spento, batteria e mappe offline sono più semplici |
| Mappa | Mapsforge | Disegna mappe da internet e da file, senza chiavi né costi |
| Percorsi | BRouter | Funziona senza rete e ha già le regole per l'escursionismo |
| Interfaccia | Viste Android, senza altre librerie | Poche dipendenze da aggiornare e APK leggero |
| Costruzione | GitHub Actions | L'APK si costruisce e si firma senza PC |

Il codice è diviso in due parti: `core` contiene i calcoli e i loro test, `app` contiene schermate, mappa e GPS.

## Fasi di sviluppo

Ogni fase produce una versione da installare e provare.

1. **Impianto:** progetto, flusso «Android», prima versione con la mappa dei sentieri e la posizione.
2. **Percorso sui sentieri:** partenza, arrivo e punti intermedi; distanza, dislivello, tempo e profilo altimetrico.
3. **Mappe offline:** scaricamento e uso delle zone.
4. **Registrazione dell'uscita:** traccia a schermo spento, statistiche e archivio.
5. **File GPX:** importazione, esportazione e avviso quando si esce dal percorso.
6. **Rifiniture:** meteo e foto lungo il percorso.

## Da decidere

Per ora nulla.

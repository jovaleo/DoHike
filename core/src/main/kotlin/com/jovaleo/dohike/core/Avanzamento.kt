package com.jovaleo.dohike.core

import kotlin.time.Duration

/** L'estremità del percorso verso cui si cammina. */
enum class Verso { PARTENZA, ARRIVO }

/** Quanta strada manca a un'estremità del percorso, quanta è in salita e quanto tempo ci vuole. */
data class Resto(val metri: Double, val salitaM: Double, val tempo: Duration)

/**
 * A che punto si è: quanto manca, o quanto si è lontani se non si è sul percorso.
 *
 * @property fattiM dove si è lungo il percorso, in metri dalla partenza. Se se ne è usciti, dove lo si è lasciato
 * @property verso da che parte si va, o nulla finché non si è camminato abbastanza per capirlo
 * @property ultimoPasso quando ci si è mossi lungo il percorso l'ultima volta, o nulla se non ci si è mai saliti
 */
data class Situazione(
    val lontanoM: Double,
    val fattiM: Double,
    val allaPartenza: Resto,
    val allArrivo: Resto,
    val verso: Verso?,
    val ultimoPasso: Long?,
) {
    val sulPercorso: Boolean get() = lontanoM <= VICINO_M
    val cominciato: Boolean get() = ultimoPasso != null

    /** Quanto manca a dove si sta andando. Finché non lo si è capito conta l'arrivo. */
    val manca: Resto get() = mancaA(verso ?: Verso.ARRIVO)
    val arrivato: Boolean get() = sulPercorso && manca.metri <= VICINO_M

    fun mancaA(estremita: Verso): Resto = if (estremita == Verso.PARTENZA) allaPartenza else allArrivo

    /**
     * Le estremità di cui dire quanto manca: solo quella verso cui si cammina, o tutte e due se non si sa.
     * Dopo una sosta si dicono di nuovo tutte e due, perché si può anche decidere di tornare indietro.
     *
     * @param adesso l'ora, in millisecondi dal 1970
     */
    fun daDire(adesso: Long): List<Verso> {
        if (!sulPercorso || arrivato) return emptyList()
        val inCammino = ultimoPasso != null && adesso - ultimoPasso < SOSTA_MS
        if (verso != null && inCammino) return listOf(verso)
        // A un'estremità resta solo l'altra.
        return Verso.entries.filter { mancaA(it).metri > VICINO_M }
    }

    internal companion object {
        const val VICINO_M = 50.0

        /** Su una salita ripida, con il GPS che sbaglia molto, tra due passi sicuri può passare qualche minuto. */
        private const val SOSTA_MS = 3 * 60_000L
    }
}

/**
 * Segue chi cammina lungo il percorso, e capisce da che parte va.
 *
 * Un anello passa due volte dalla partenza, e un'andata e ritorno due volte da ogni punto. Dalla
 * posizione sola non si capisce quale delle due sia, quindi si tengono aperte tutte le ipotesi: andare
 * avanti non costa nulla, tornare indietro o saltare un pezzo sì. Vale quella che finora costa meno.
 *
 * Lo si fa in tutti e due i versi, verso l'arrivo e verso la partenza: quello giusto è quello in cui si va
 * avanti senza che costi.
 */
class Avanzamento(private val percorso: Percorso) {

    private val tratti = percorso.punti.map { it.punto }.zipWithNext { a, b -> Tratto(a, b) }
    private val fine = percorso.punti.last().distanzaM
    private val versoArrivo = Inseguitore(percorso.punti.map { it.distanzaM })
    private val versoPartenza = Inseguitore(percorso.punti.reversed().map { fine - it.distanzaM })
    private val filtro = FiltroGps()

    /** Dove si era quando si sono confrontate le ipotesi l'ultima volta. */
    private var ultimo: PuntoTraccia? = null
    private var verso: Verso? = null

    /** @param velocita in metri al secondo, o nulla se il telefono non la dà */
    fun aggiorna(qui: PuntoTraccia, precisioneM: Float, velocita: Float? = null): Situazione {
        val siMuove = filtro.daTenere(ultimo, qui, precisioneM, velocita)
        return situazione(segui(qui, siMuove, maxOf(CONFERMA_M, precisioneM * 4.0)))
    }

    /**
     * Rifà in fretta la strada già fatta, per sapere a che punto si è anche in un anello. Risponde nulla se non ce n'è.
     *
     * Il percorso è cambiato: anche se finora lo si è fatto al contrario, come dopo «Inverti», adesso si va all'arrivo.
     */
    fun ripercorri(fatti: List<PuntoTraccia>): Situazione? {
        val ultima = fatti.lastOrNull() ?: return null
        val ogni = fatti.size / RIPASSO + 1
        for (i in fatti.indices step ogni) segui(fatti[i], siMuove = true)
        val lontano = segui(ultima, siMuove = true)
        if (verso == Verso.PARTENZA) {
            val qui = versoPartenza.posto
            verso = null
            versoPartenza.riparti(qui)
            versoArrivo.riparti(fine - qui)
        }
        return situazione(lontano)
    }

    /**
     * Porta avanti le ipotesi fin qui, e risponde quanto è lontano il percorso.
     *
     * @param siMuove falso da fermi, quando si sposta solo l'errore del GPS: allora si tengono le ipotesi di prima
     * @param confermaM quanta strada serve per capire da che parte si va
     */
    private fun segui(qui: PuntoTraccia, siMuove: Boolean, confermaM: Double = CONFERMA_M): Double {
        val distanze = tratti.map { it.piuVicino(qui.punto) }
        val lontano = distanze.minOfOrNull { it.lontanoM } ?: percorso.punti.first().punto.distanzaDa(qui.punto)
        // Lontano dal percorso il punto più vicino salta di qua e di là: resta tutto com'era quando se ne è usciti.
        if (lontano > Situazione.VICINO_M) return lontano

        // La prima volta vale come se si fosse già camminato un po'.
        val passo = ultimo?.punto?.distanzaDa(qui.punto) ?: CONFERMA_M
        versoArrivo.cerca(distanze, lontano, passo)
        // Le stesse distanze, per chi il percorso lo fa al contrario.
        versoPartenza.cerca(distanze.asReversed().map { Tratto.Vicino(it.lontanoM, 1 - it.parte) }, lontano, passo)
        if (siMuove && passo >= PASSO_M) {
            versoArrivo.conferma(confermaM)
            versoPartenza.conferma(confermaM)
            ultimo = qui
            verso = capisciVerso()
        }
        return lontano
    }

    /** Dove i due versi vanno bene tutti e due, come in un'andata e ritorno, si continua come prima. */
    private fun capisciVerso(): Verso? = when {
        versoArrivo.convince && versoPartenza.convince -> verso ?: Verso.ARRIVO
        versoArrivo.convince -> Verso.ARRIVO
        versoPartenza.convince -> Verso.PARTENZA
        else -> verso
    }

    private fun situazione(lontanoM: Double): Situazione {
        val fatti = if (verso == Verso.PARTENZA) fine - versoPartenza.posto else versoArrivo.posto
        val (prima, dopo) = percorso.punti.partition { it.distanzaM < fatti }
        return Situazione(
            lontanoM = lontanoM,
            fattiM = fatti,
            allaPartenza = resto(fatti, prima.reversed()),
            allArrivo = resto(fine - fatti, dopo),
            verso = verso,
            ultimoPasso = ultimo?.ora,
        )
    }

    private fun resto(metri: Double, punti: List<PuntoPercorso>): Resto {
        val manca = metri.coerceAtLeast(0.0)
        val (salita, discesa) = dislivelli(punti.mapNotNull { it.quotaM })
        return Resto(manca, salita, StimaTempi().calcola(manca / 1000, salita, discesa))
    }

    private companion object {
        const val PASSO_M = 15.0

        /** Con meno strada il GPS può ingannare: camminando è circa un minuto. */
        const val CONFERMA_M = 50.0

        /** Quanti punti bastano, all'incirca, per rifare la strada già fatta. */
        const val RIPASSO = 300
    }
}

/**
 * Le ipotesi di chi fa il percorso in uno dei due versi.
 *
 * @param metri dove comincia ogni tratto e dove finisce l'ultimo, da dove si parte in questo verso
 */
private class Inseguitore(private val metri: List<Double>) {

    /**
     * Dove si potrebbe essere lungo il percorso, e quanta strada strana si deve supporre per crederci.
     *
     * @property avanti quanto ci si è spostati lungo il percorso da prima; all'indietro è negativo
     */
    private class Ipotesi(val posto: Double, val costo: Double, val avanti: Double = 0.0)

    private var ipotesi: List<Ipotesi> = emptyList()

    /** Quelle appena cercate, che valgono solo se poi si confermano. */
    private var nuove: List<Ipotesi> = emptyList()

    /** Per quanti metri di fila si è andati avanti senza niente di strano. */
    private var filati = 0.0

    /** Vero se in questo verso si va avanti da un po'. */
    var convince = false
        private set

    /** Dove si è, da dove si parte in questo verso. */
    val posto: Double get() = scelta?.posto ?: 0.0

    private val scelta get() = nuove.minByOrNull { it.costo }

    /**
     * @param lontanoM quanto è lontano il percorso, nel punto più vicino
     * @param passo di quanto ci si è spostati dall'ultima conferma
     */
    fun cerca(distanze: List<Tratto.Vicino>, lontanoM: Double, passo: Double) {
        nuove = passaggi(distanze, lontanoM + INCERTEZZA_M).map { i ->
            val posto = metri[i] + (metri[i + 1] - metri[i]) * distanze[i].parte
            // Tra due tornanti vicini, camminare su uno e vedersi sempre di fianco all'altro è strano.
            val diFianco = passo * (distanze[i].lontanoM - lontanoM) / SCARTO_M
            // All'inizio è più probabile il primo passaggio, ma ci si può anche salire a metà.
            if (ipotesi.isEmpty()) Ipotesi(posto, posto * PESO_INIZIALE + diFianco)
            else ipotesi.map { Ipotesi(posto, it.costo + costo(posto - it.posto, passo) + diFianco, posto - it.posto) }.minBy { it.costo }
        }
    }

    /** Si riparte dalle ipotesi appena cercate. Per crederci servono [bastanoM] metri di fila, e di più non si contano. */
    fun conferma(bastanoM: Double) {
        val scelta = scelta ?: return
        filati = (filati + scelta.avanti - scelta.costo).coerceIn(0.0, bastanoM)
        convince = filati >= bastanoM
        ipotesi = nuove.map { Ipotesi(it.posto, it.costo - scelta.costo) }
    }

    /** Si è qui, a questi metri da dove si parte in questo verso: per crederci si deve andare avanti di nuovo per un po'. */
    fun riparti(posto: Double) {
        nuove = listOf(Ipotesi(posto, 0.0))
        ipotesi = nuove
        filati = 0.0
        convince = false
    }

    /** Quanto è strano aver fatto [avanti] metri di percorso spostandosi di [passo] metri. */
    private fun costo(avanti: Double, passo: Double): Double =
        if (avanti < 0) -3 * avanti else (avanti - 1.5 * passo).coerceAtLeast(0.0)

    /**
     * I tratti in cui il percorso passa di qui, entro la distanza data: quelli che hanno davanti chi
     * cammina, e gli spigoli, dove il punto più vicino è la fine di un tratto e l'inizio del seguente.
     */
    private fun passaggi(distanze: List<Tratto.Vicino>, entroM: Double): List<Int> = distanze.indices.filter { i ->
        val parte = distanze[i].parte
        distanze[i].lontanoM <= entroM && when (parte) {
            0.0 -> i == 0 || distanze[i - 1].parte == 1.0
            1.0 -> i == distanze.lastIndex
            else -> true
        }
    }

    private companion object {
        /** Passaggi lontani quasi uguale si possono confondere, per l'errore del GPS. */
        const val INCERTEZZA_M = 20.0

        /** Quanto dev'essere più lontano un passaggio perché camminarci costi come tutta la strada fatta. */
        const val SCARTO_M = 25.0
        const val PESO_INIZIALE = 0.1
    }
}

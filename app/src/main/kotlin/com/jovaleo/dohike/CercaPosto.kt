package com.jovaleo.dohike

import android.app.Activity
import android.app.AlertDialog
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import com.jovaleo.dohike.core.Luogo
import com.jovaleo.dohike.core.Punto
import com.jovaleo.dohike.core.RicercaPosti
import java.util.concurrent.Executors

/** Cerca un posto per nome, lo mostra sulla mappa e, se si vuole, lo aggiunge al percorso. */
class CercaPosto(
    private val activity: Activity,
    private val doveGuardo: () -> Punto,
    private val mostra: (Punto) -> Unit,
    private val aggiungi: (Punto) -> Unit,
) {
    private val ricerca = RicercaPosti()
    private val lavori = Executors.newSingleThreadExecutor()
    private var finestra: AlertDialog? = null

    /** Cambia a ogni ricerca e quando si chiude: le risposte vecchie si buttano. */
    private var richiesta = 0

    fun apri() {
        val vista = View.inflate(activity, R.layout.cerca_posto, null)
        val nome: EditText = vista.findViewById(R.id.nome_posto)
        nome.setOnEditorActionListener { _, _, _ ->
            cerca(vista)
            true
        }
        vista.findViewById<View>(R.id.avvia_ricerca).setOnClickListener { cerca(vista) }

        val nuova = AlertDialog.Builder(activity)
            .setView(vista)
            .setNegativeButton(R.string.chiudi, null)
            .setOnDismissListener { richiesta++ }
            .create()
        apri(nuova)
        nuova.window?.setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE or
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE,
        )
        nome.requestFocus()
    }

    fun chiudi() {
        richiesta++
        finestra?.dismiss()
        lavori.shutdownNow()
    }

    private fun apri(nuova: AlertDialog) {
        finestra?.dismiss()
        finestra = nuova
        nuova.show()
    }

    private fun cerca(vista: View) {
        val nome: EditText = vista.findViewById(R.id.nome_posto)
        val testo = nome.text.toString()
        if (testo.isBlank()) return

        activity.getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(nome.windowToken, 0)
        elenca(vista, emptyList())
        scrivi(vista, R.string.cerco)
        val mia = ++richiesta
        val centro = doveGuardo()
        lavori.execute {
            val esito = runCatching { ricerca.cerca(testo, centro) }
            activity.runOnUiThread {
                if (mia == richiesta) {
                    esito.onSuccess { posti ->
                        elenca(vista, posti)
                        scrivi(vista, if (posti.isEmpty()) R.string.nessun_posto else null)
                    }.onFailure {
                        Log.w("DoHike", "Ricerca non riuscita", it)
                        scrivi(vista, R.string.ricerca_non_riuscita)
                    }
                }
            }
        }
    }

    private fun scrivi(vista: View, testo: Int?) {
        val esito: TextView = vista.findViewById(R.id.esito_ricerca)
        esito.visibility = if (testo == null) View.GONE else View.VISIBLE
        testo?.let(esito::setText)
    }

    private fun elenca(vista: View, posti: List<Luogo>) {
        val elenco: ListView = vista.findViewById(R.id.posti)
        elenco.adapter = object : ArrayAdapter<Luogo>(
            activity,
            android.R.layout.simple_list_item_2,
            android.R.id.text1,
            posti,
        ) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                val riga = super.getView(position, convertView, parent)
                riga.findViewById<TextView>(android.R.id.text1).text = posti[position].nome
                riga.findViewById<TextView>(android.R.id.text2).text = descrivi(posti[position])
                return riga
            }
        }
        elenco.setOnItemClickListener { _, _, posizione, _ -> scegli(posti[posizione]) }
    }

    private fun descrivi(luogo: Luogo): String =
        if (luogo.tipo.isEmpty() || luogo.dove.isEmpty()) luogo.tipo + luogo.dove
        else activity.getString(R.string.tipo_e_dove, luogo.tipo, luogo.dove)

    /** Il posto compare al centro della mappa; la domanda sta in basso per non coprirlo. */
    private fun scegli(luogo: Luogo) {
        mostra(luogo.punto)
        val domanda = AlertDialog.Builder(activity)
            .setTitle(luogo.nome)
            .setMessage(descrivi(luogo))
            .setPositiveButton(R.string.aggiungi_al_percorso) { _, _ -> aggiungi(luogo.punto) }
            .setNegativeButton(R.string.solo_guarda, null)
            .create()
        apri(domanda)
        domanda.window?.apply {
            setGravity(Gravity.BOTTOM)
            clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
    }
}

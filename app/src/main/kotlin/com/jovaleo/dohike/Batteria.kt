package com.jovaleo.dohike

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log

/** Per risparmiare batteria un telefono può fermare la registrazione quando lo schermo è spento. */
class Batteria(private val activity: Activity) {

    private val energia = activity.getSystemService(PowerManager::class.java)
    private val memoria = activity.getSharedPreferences("batteria", Context.MODE_PRIVATE)

    /** Vero se il telefono può fermare l'app quando non la si guarda. */
    val limitaApp: Boolean get() = !energia.isIgnoringBatteryOptimizations(activity.packageName)

    /** Vero se con il risparmio energetico acceso il GPS si spegne insieme allo schermo. */
    val spegneGps: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && when (energia.locationPowerSaveMode) {
            PowerManager.LOCATION_MODE_NO_CHANGE, PowerManager.LOCATION_MODE_FOREGROUND_ONLY -> false
            else -> true
        }

    /** Si ricorda di averlo già chiesto, per non ripeterlo a ogni uscita. */
    var chiesto: Boolean
        get() = memoria.getBoolean(CHIESTO, false)
        set(valore) = memoria.edit().putBoolean(CHIESTO, valore).apply()

    /** Apre la domanda di Android che toglie il limite. */
    @SuppressLint("BatteryLife") // Il Play Store lo concede a pochi, ma l'app si installa da GitHub.
    fun togliLimite() {
        try {
            activity.startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.fromParts("package", activity.packageName, null),
                ),
            )
        } catch (e: ActivityNotFoundException) {
            Log.w("DoHike", "Limite della batteria non modificabile", e)
        }
    }

    private companion object {
        const val CHIESTO = "chiesto"
    }
}

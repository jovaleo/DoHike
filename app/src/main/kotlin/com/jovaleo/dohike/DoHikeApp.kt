package com.jovaleo.dohike

import android.app.Application
import org.mapsforge.map.android.graphics.AndroidGraphicFactory

class DoHikeApp : Application() {

    override fun onCreate() {
        super.onCreate()
        // Va fatto prima di aprire qualunque schermata con la mappa.
        AndroidGraphicFactory.createInstance(this)
    }
}

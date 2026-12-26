package com.activa73.evdata.service

import javax.inject.Inject
import javax.inject.Singleton

/**
 * État en mémoire du service d'enregistrement dans le processus courant.
 * Un processus tué par le système repart avec cet état à false, ce qui permet
 * de distinguer un enregistrement réellement actif d'un trajet resté ouvert en base.
 */
@Singleton
class TripRecordingSession @Inject constructor() {

    @Volatile
    var isServiceRecording: Boolean = false
        private set

    fun markStarted() {
        isServiceRecording = true
    }

    fun markStopped() {
        isServiceRecording = false
    }
}

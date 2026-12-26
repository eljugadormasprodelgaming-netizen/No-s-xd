package com.example.di

import android.content.Context
import com.example.data.local.OndaDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.LocalAudioScanner
import com.example.data.repository.MusicRepository
import com.example.player.EqualizerController
import com.example.player.MusicPlayerController

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: OndaDatabase by lazy { OndaDatabase.getInstance(appContext) }
    val preferencesRepository: UserPreferencesRepository by lazy {
        UserPreferencesRepository(appContext)
    }
    val audioScanner: LocalAudioScanner by lazy { LocalAudioScanner(appContext) }
    val musicRepository: MusicRepository by lazy {
        MusicRepository(database.musicDao(), audioScanner)
    }
    val equalizerController: EqualizerController by lazy {
        EqualizerController(preferencesRepository)
    }
    val playerController: MusicPlayerController by lazy {
        MusicPlayerController(appContext, musicRepository, preferencesRepository)
    }
}

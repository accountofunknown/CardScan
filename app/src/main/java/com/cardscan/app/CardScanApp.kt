package com.cardscan.app

import android.app.Application
import com.cardscan.app.data.db.CardScanDatabase
import com.cardscan.app.data.prefs.AppPreferences
import com.cardscan.app.data.repository.CardScanRepository

class CardScanApp : Application() {
    val database: CardScanDatabase by lazy {
        CardScanDatabase.build(this)
    }

    val repository: CardScanRepository by lazy {
        CardScanRepository(database)
    }

    val preferences: AppPreferences by lazy {
        AppPreferences(this)
    }
}

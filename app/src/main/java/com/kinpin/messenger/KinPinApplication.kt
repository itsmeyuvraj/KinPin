package com.kinpin.messenger

import android.app.Application
import com.kinpin.messenger.domain.crypto.E2EECryptoEngine
import com.kinpin.messenger.notifications.KinPinNotifier

class KinPinApplication : Application() {
    lateinit var cryptoEngine: E2EECryptoEngine
        private set

    override fun onCreate() {
        super.onCreate()
        cryptoEngine = E2EECryptoEngine(this)
        KinPinNotifier.createChannels(this)
    }
}

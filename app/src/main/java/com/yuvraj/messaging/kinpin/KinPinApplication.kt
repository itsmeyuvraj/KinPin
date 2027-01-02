package com.yuvraj.messaging.kinpin

import android.app.Application
import com.yuvraj.messaging.kinpin.domain.crypto.E2EECryptoEngine
import com.yuvraj.messaging.kinpin.notifications.KinPinNotifier

class KinPinApplication : Application() {
    lateinit var cryptoEngine: E2EECryptoEngine
        private set

    override fun onCreate() {
        super.onCreate()
        cryptoEngine = E2EECryptoEngine(this)
        KinPinNotifier.createChannels(this)
    }
}

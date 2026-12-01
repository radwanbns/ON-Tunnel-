package com.ontunnel.app

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import java.util.Locale

class ONTunnelApp : Application() {
    override fun attachBaseContext(base: Context) {
        val configuration = Configuration(base.resources.configuration)
        configuration.setLocale(Locale.US)
        configuration.setLayoutDirection(Locale.US)
        super.attachBaseContext(base.createConfigurationContext(configuration))
    }

    override fun onCreate() {
        super.onCreate()
        // Schedule background subscription updates (needs internet; runs without UI).
        SubscriptionSync.schedule(this)
    }
}

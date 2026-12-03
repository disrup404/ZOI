package com.chronodisrupt.zoi

import android.app.Application
import android.util.Log
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class JaneApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            val providerFactory = if (BuildConfig.DEBUG) {
                Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
                    .getMethod("getInstance")
                    .invoke(null) as AppCheckProviderFactory
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(providerFactory, true)
        } catch (error: Exception) {
            Log.e("JaneAppCheck", "provider_initialization_failed")
        }
    }
}

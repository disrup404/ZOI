package com.chronodisrupt.zoi

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class JaneApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        try {
            val isDebugBuild = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
            val providerFactory = if (isDebugBuild) {
                Class.forName("com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory")
                    .getMethod("getInstance")
                    .invoke(null) as AppCheckProviderFactory
            } else {
                PlayIntegrityAppCheckProviderFactory.getInstance()
            }
            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.installAppCheckProviderFactory(providerFactory, true)
            // Fetch the first attestation token before the first chat/TTS request.
            appCheck.getAppCheckToken(false).addOnFailureListener {
                Log.w("JaneAppCheck", "token_warmup_failed")
            }
        } catch (error: Exception) {
            Log.e("JaneAppCheck", "provider_initialization_failed")
        }
    }
}

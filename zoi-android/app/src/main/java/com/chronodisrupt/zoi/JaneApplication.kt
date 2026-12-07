package com.chronodisrupt.zoi

import android.app.Application
import android.content.pm.ApplicationInfo
import android.util.Log
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import io.sentry.android.core.SentryAndroid

class JaneApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        val isDebugBuild = (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        // Sentry receives technical diagnostics only. User content, prompts,
        // account identifiers, and session replay are intentionally excluded.
        SentryAndroid.init(this) { options ->
            options.dsn = "https://53dd68965ff8289e4b6c8209beaf33cc@o4512560443555840.ingest.de.sentry.io/4512560472719440"
            options.environment = if (isDebugBuild) "development" else "production"
            options.release = "${BuildConfig.APPLICATION_ID}@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}"
            options.isDebug = isDebugBuild
            options.isSendDefaultPii = false
            options.maxBreadcrumbs = 50
            options.tracesSampleRate = 0.0
            options.isEnableUserInteractionBreadcrumbs = false
            options.isEnableUserInteractionTracing = false
        }

        try {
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

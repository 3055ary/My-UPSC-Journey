package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"

// Firebase Console માં નોંધાવેલી Android reCAPTCHA Enterprise Site Key
private const val RECAPTCHA_SITE_KEY =
    "6LcYtUUuAAAAAJtbbrtFOTMAcb0UeJps-wHuCHbF"

private val appCheckInstalled = AtomicBoolean(false)

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        val appContext = context.applicationContext

        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }

        val firebaseAppCheck = FirebaseAppCheck.getInstance()

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)

            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey

                val prefs = appContext.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )

                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()

                Log.d(TAG, "App Check debug secret configured successfully.")
            }

            if (appCheckInstalled.compareAndSet(false, true)) {
                firebaseAppCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )

                Log.d(TAG, "Debug App Check Provider installed.")
            }
        } else {
            if (appCheckInstalled.compareAndSet(false, true)) {
                firebaseAppCheck.installAppCheckProviderFactory(
                    RecaptchaAppCheckProviderFactory.getInstance(
                        RECAPTCHA_SITE_KEY
                    )
                )

                Log.d(TAG, "reCAPTCHA Enterprise App Check Provider installed.")
            }
        }
    } catch (e: Exception) {
        appCheckInstalled.set(false)
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

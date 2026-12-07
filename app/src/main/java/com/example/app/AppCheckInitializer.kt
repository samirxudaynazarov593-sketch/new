package com.example.app

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory

private const val TAG = "AppCheckInit"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

/** Installs App Check before VoicePilot makes any Firebase AI requests. */
fun configureAppCheck(context: Context) {
    try {
        val firebaseApp = FirebaseApp.getApps(context).firstOrNull()
            ?: FirebaseApp.initializeApp(context)
            ?: throw IllegalStateException("Firebase default app could not be initialized.")

        val appCheck = FirebaseAppCheck.getInstance(firebaseApp)

        if (BuildConfig.DEBUG) {
            val debugToken = BuildConfig.FIREBASE_APPCHECK_DEBUG_TOKEN.trim()

            if (debugToken.isNotEmpty()) {
                // Firebase Android Debug Provider currently reads its debug secret from this
                // SharedPreferences entry. This is an SDK-internal convention; re-check it
                // when upgrading the Firebase App Check SDK.
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX${firebaseApp.persistenceKey}",
                    Context.MODE_PRIVATE
                )
                check(
                    prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
                ) { "Could not save the Firebase App Check debug token." }
                Log.i(TAG, "Configured the registered App Check debug token.")
            } else {
                // If no CI secret is supplied, the SDK generates a local debug token and logs it.
                Log.w(TAG, "No CI debug token supplied; Firebase will generate a local debug token.")
            }

            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.i(TAG, "Debug App Check provider installed.")
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            check(resId != 0) { "recaptcha_site_key string resource not found." }

            val siteKey = context.getString(resId)
            check(siteKey.isNotBlank()) { "recaptcha_site_key string resource is blank." }

            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.i(TAG, "reCAPTCHA App Check provider installed.")
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
        throw e
    }
}

package com.example.data.firebase

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

const val FIREBASE_PROJECT_ID = "gen-lang-client-0967000526"
const val FIREBASE_ANDROID_APP_ID = "1:1021264881352:android:65492a2ba851ee9615a7fd"

private val providerInstalled = AtomicBoolean(false)

@Volatile
var lastAppCheckDiagnosticError: String? = null
    private set

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        val appCheck = FirebaseAppCheck.getInstance()
        appCheck.setTokenAutoRefreshEnabled(true)

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val hasNewDebugToken = !debugToken.isNullOrEmpty()
            if (hasNewDebugToken) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() ensures DebugAppCheckProviderFactory sees the secret immediately.
                prefs.edit()
                    .putString(DEBUG_SECRET_KEY, debugToken)
                    .commit()
                Log.d(TAG, "App Check debug secret configured from launch Intent extra.")
            } else {
                Log.w(
                    TAG,
                    "No $DEBUG_TOKEN_EXTRA Intent extra found; DebugAppCheckProviderFactory will use the device's persisted debug UUID."
                )
            }

            if (hasNewDebugToken || providerInstalled.compareAndSet(false, true)) {
                appCheck.installAppCheckProviderFactory(
                    DebugAppCheckProviderFactory.getInstance()
                )
                Log.d(TAG, "DebugAppCheckProviderFactory installed.")
            }

            // Trigger an asynchronous non-forced token fetch so the debug secret UUID is generated
            // and persisted immediately and any attestation error is surfaced cleanly in Logcat.
            runCatching {
                appCheck.getAppCheckToken(false)
                    .addOnSuccessListener {
                        lastAppCheckDiagnosticError = null
                        Log.d(TAG, "Firebase App Check debug token verified.")
                    }
                    .addOnFailureListener { err ->
                        val localSecret = getLocalAppCheckDebugToken(context)
                        lastAppCheckDiagnosticError = err.localizedMessage ?: err.toString()
                        Log.e(
                            TAG,
                            "Firebase App Check debug token exchange failed: ${err.message}. " +
                                "Register device debug token [$localSecret] in Firebase Console -> App Check -> Apps -> ${context.packageName} -> Manage debug tokens.",
                            err
                        )
                    }
            }
        } else {
            if (providerInstalled.compareAndSet(false, true)) {
                installProductionProvider(context, appCheck)
            }
        }
    } catch (e: Exception) {
        lastAppCheckDiagnosticError = e.localizedMessage ?: e.toString()
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

private fun installProductionProvider(context: Context, appCheck: FirebaseAppCheck) {
    try {
        appCheck.installAppCheckProviderFactory(
            PlayIntegrityAppCheckProviderFactory.getInstance()
        )
        Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed for production build.")
    } catch (playIntegrityError: Exception) {
        Log.e(
            TAG,
            "PlayIntegrityAppCheckProviderFactory failed; checking reCAPTCHA fallback.",
            playIntegrityError
        )
        val resId = context.resources.getIdentifier(
            RECAPTCHA_SITE_KEY_RES,
            "string",
            context.packageName
        )
        val siteKey = if (resId != 0) context.getString(resId) else ""
        if (siteKey.isNotBlank()) {
            appCheck.installAppCheckProviderFactory(
                RecaptchaAppCheckProviderFactory.getInstance(siteKey)
            )
            Log.d(TAG, "RecaptchaAppCheckProviderFactory fallback installed.")
        } else {
            throw playIntegrityError
        }
    }
}

/**
 * Reads the device-local App Check debug secret UUID generated or injected for this debug install.
 * Always returns null in non-debug (release) builds.
 */
fun getLocalAppCheckDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    }.getOrNull()
}

/**
 * Ensures the debug token UUID has been materialized in SharedPreferences and delivers it to [onResult].
 * Always delivers null in non-debug builds.
 */
fun resolveLocalAppCheckDebugToken(context: Context, onResult: (String?) -> Unit) {
    if (!BuildConfig.DEBUG) {
        onResult(null)
        return
    }
    val existing = getLocalAppCheckDebugToken(context)
    if (!existing.isNullOrBlank()) {
        onResult(existing)
        return
    }
    runCatching {
        FirebaseAppCheck.getInstance().getAppCheckToken(false)
            .addOnCompleteListener {
                onResult(getLocalAppCheckDebugToken(context))
            }
    }.onFailure {
        onResult(getLocalAppCheckDebugToken(context))
    }
}

fun isAppCheckError(errorMessage: String?): Boolean {
    if (errorMessage.isNullOrBlank()) return false
    val normalized = errorMessage.lowercase()
    return "app check" in normalized ||
        "appcheck" in normalized ||
        "app attestation" in normalized ||
        "attestation failed" in normalized ||
        "exchangedebugtoken" in normalized ||
        "app check token is invalid" in normalized ||
        ("token is invalid" in normalized && ("firebase" in normalized || "403" in normalized)) ||
        ("403" in normalized && ("attestation" in normalized || "token" in normalized))
}

internal fun resetAppCheckInitForTests() {
    providerInstalled.set(false)
    lastAppCheckDiagnosticError = null
}

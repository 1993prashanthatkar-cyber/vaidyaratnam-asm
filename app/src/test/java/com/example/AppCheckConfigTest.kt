package com.example

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.getLocalAppCheckDebugToken
import com.example.data.firebase.isAppCheckError
import com.example.data.firebase.resetAppCheckInitForTests
import com.example.ui.components.AppCheckDebugRecoveryCard
import com.example.ui.theme.VaidyaratnamTheme
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppCheckConfigTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        resetAppCheckInitForTests()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
    }

    @Test
    fun configureAppCheck_commitsIntentDebugTokenSynchronously() {
        val sampleToken = "11111111-2222-4333-8444-555555555555"
        val intent = Intent().apply {
            putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", sampleToken)
        }

        configureAppCheck(context, intent)

        assertEquals(sampleToken, getLocalAppCheckDebugToken(context))
    }

    @Test
    fun isAppCheckError_matchesTokenAndAttestationErrorsOnly() {
        assertTrue(isAppCheckError("Firebase App Check token is invalid."))
        assertTrue(isAppCheckError("Error returned from API. code: 403 body: App attestation failed."))
        assertTrue(isAppCheckError("exchangeDebugToken failed with status 403"))

        assertFalse(isAppCheckError("Network timeout while uploading PDF"))
        assertFalse(isAppCheckError("Duplicate document detected"))
        assertFalse(isAppCheckError(null))
    }

    @Test
    fun appCheckDebugRecoveryCard_showsAndCopiesDeviceDebugToken() {
        val sampleToken = "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee"
        configureAppCheck(
            context,
            Intent().putExtra("FIREBASE_APPCHECK_DEBUG_TOKEN", sampleToken)
        )

        composeRule.setContent {
            VaidyaratnamTheme {
                AppCheckDebugRecoveryCard(errorMessage = "Firebase App Check token is invalid.")
            }
        }

        composeRule.onNodeWithTag("app_check_debug_recovery_card").assertIsDisplayed()
        composeRule.onNodeWithTag("app_check_debug_token_value").assertTextContains(sampleToken)
        composeRule.onNodeWithTag("copy_app_check_debug_token_button").performClick()

        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val copiedText = clipboard.primaryClip?.getItemAt(0)?.text?.toString()
        assertEquals(sampleToken, copiedText)
    }
}

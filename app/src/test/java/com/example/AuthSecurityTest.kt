package com.example

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.auth.SupabaseAuthManager
import com.example.data.RemoteMe
import com.example.data.SupabaseClient
import com.example.data.SupabaseConfig
import com.example.ui.screens.IncognitoSignInScreen
import com.example.ui.theme.BbcRadio2Theme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AuthSecurityTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun parseMe_defaultsApprovedToFalseWhenMissingOrNonBoolean() {
        val missing = SupabaseClient.parseMe(JSONObject().put("userId", "u1"))
        assertFalse(missing!!.approved)

        val stringTrue = SupabaseClient.parseMe(JSONObject().put("userId", "u1").put("approved", "true"))
        assertFalse(stringTrue!!.approved)

        val intOne = SupabaseClient.parseMe(JSONObject().put("userId", "u1").put("approved", 1))
        assertFalse(intOne!!.approved)

        val explicitFalse = SupabaseClient.parseMe(JSONObject().put("userId", "u1").put("approved", false))
        assertFalse(explicitFalse!!.approved)

        val explicitTrue = SupabaseClient.parseMe(JSONObject().put("userId", "u1").put("approved", true))
        assertTrue(explicitTrue!!.approved)
    }

    @Test
    fun isAuthorizedMe_rejectsNullUnapprovedOrMismatchedUid() {
        assertFalse(SupabaseClient.isAuthorizedMe(null, "u1"))
        assertFalse(SupabaseClient.isAuthorizedMe(RemoteMe("u1", "a@b.com", false), "u1"))
        assertFalse(SupabaseClient.isAuthorizedMe(RemoteMe("u-other", "a@b.com", true), "u1"))
        assertFalse(SupabaseClient.isAuthorizedMe(RemoteMe("u1", "a@b.com", true), ""))
        assertTrue(SupabaseClient.isAuthorizedMe(RemoteMe("u1", "a@b.com", true), "u1"))
    }

    @Test
    fun isSafeBaseUrl_enforcesHttpsForRemoteHosts() {
        assertFalse(SupabaseConfig.isSafeBaseUrl(""))
        assertFalse(SupabaseConfig.isSafeBaseUrl("YOUR_BACKEND_API_URL"))
        assertFalse(SupabaseConfig.isSafeBaseUrl("https://placeholder.supabase.co"))
        assertFalse(SupabaseConfig.isSafeBaseUrl("http://example.com"))
        assertFalse(SupabaseConfig.isSafeBaseUrl("https://user:pass@example.com"))
        assertTrue(SupabaseConfig.isSafeBaseUrl("https://kcnmrfoaaczmjvrfbiul.supabase.co"))
        assertTrue(SupabaseConfig.isSafeBaseUrl("http://10.0.2.2:8080"))
        assertTrue(SupabaseConfig.isSafeBaseUrl("http://localhost:8080"))
        assertTrue(SupabaseConfig.isSafeBaseUrl("http://127.0.0.1:8080"))
    }

    @Test
    fun pkceChallenge_matchesRfc7636AppendixBVector() {
        val verifier = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"
        val expectedChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM"
        assertEquals(expectedChallenge, SupabaseAuthManager.computeCodeChallengeS256(verifier))

        val generated = SupabaseAuthManager.generateCodeVerifier()
        assertTrue(generated.length >= 43)
        assertFalse(generated.contains("="))
    }

    @Test
    fun buildGoogleAuthorizeUrl_includesPkceAndRedirect() {
        val url = SupabaseAuthManager.buildGoogleAuthorizeUrl(
            supabaseUrl = "https://kcnmrfoaaczmjvrfbiul.supabase.co/",
            codeChallenge = "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
        )
        val parsed = Uri.parse(url)
        assertEquals("https", parsed.scheme)
        assertEquals("kcnmrfoaaczmjvrfbiul.supabase.co", parsed.host)
        assertEquals("/auth/v1/authorize", parsed.path)
        assertEquals("google", parsed.getQueryParameter("provider"))
        assertEquals(SupabaseConfig.OAUTH_REDIRECT_URI, parsed.getQueryParameter("redirect_to"))
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", parsed.getQueryParameter("code_challenge"))
        assertEquals("S256", parsed.getQueryParameter("code_challenge_method"))
        assertEquals("select_account", parsed.getQueryParameter("prompt"))
    }

    @Test
    fun parseOAuthCallbackUri_parsesQueryAndFragmentAndRejectsInvalidSchemes() {
        val queryOk = SupabaseAuthManager.parseOAuthCallbackUri(
            Uri.parse("bigdickradio://auth/callback?code=abc-123")
        )
        assertEquals("abc-123", queryOk?.code)
        assertNull(queryOk?.error)

        val fragmentOk = SupabaseAuthManager.parseOAuthCallbackUri(
            Uri.parse("bigdickradio://auth/callback#code=frag-456")
        )
        assertEquals("frag-456", fragmentOk?.code)
        assertNull(fragmentOk?.error)

        val queryErr = SupabaseAuthManager.parseOAuthCallbackUri(
            Uri.parse("bigdickradio://auth/callback?error=access_denied&error_description=User+denied")
        )
        assertNull(queryErr?.code)
        assertEquals("User denied", queryErr?.error)

        val fragmentErr = SupabaseAuthManager.parseOAuthCallbackUri(
            Uri.parse("bigdickradio://auth/callback#error=server_error")
        )
        assertNull(fragmentErr?.code)
        assertEquals("server_error", fragmentErr?.error)

        val missingCode = SupabaseAuthManager.parseOAuthCallbackUri(
            Uri.parse("bigdickradio://auth/callback")
        )
        assertNotNull(missingCode?.error)

        assertNull(SupabaseAuthManager.parseOAuthCallbackUri(Uri.parse("https://auth/callback?code=abc")))
        assertNull(SupabaseAuthManager.parseOAuthCallbackUri(Uri.parse("bigdickradio://evil/callback?code=abc")))
        assertNull(SupabaseAuthManager.parseOAuthCallbackUri(Uri.parse("bigdickradio://auth/other?code=abc")))
    }

    @Test
    fun incognitoSignInScreen_rendersOnlyLoginButton() {
        composeRule.setContent {
            BbcRadio2Theme {
                IncognitoSignInScreen(
                    isBusy = false,
                    onAuthError = {},
                )
            }
        }
        composeRule.onNodeWithTag("incognito_signin_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("google_signin_button").assertIsDisplayed()
        composeRule.onNodeWithText("Big Dick Radio", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("BACKEND_API_URL", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("SUPABASE_URL", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("room profile", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        composeRule.onNodeWithText("Radio").assertDoesNotExist()
    }
}

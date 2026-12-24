package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.example.data.CloudSqlApiClient
import com.example.data.RemoteMe
import com.example.ui.screens.IncognitoSignInScreen
import com.example.ui.theme.BbcRadio2Theme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
        val missing = CloudSqlApiClient.parseMe(JSONObject().put("userId", "u1"))
        assertFalse(missing!!.approved)

        val stringTrue = CloudSqlApiClient.parseMe(JSONObject().put("userId", "u1").put("approved", "true"))
        assertFalse(stringTrue!!.approved)

        val intOne = CloudSqlApiClient.parseMe(JSONObject().put("userId", "u1").put("approved", 1))
        assertFalse(intOne!!.approved)

        val explicitFalse = CloudSqlApiClient.parseMe(JSONObject().put("userId", "u1").put("approved", false))
        assertFalse(explicitFalse!!.approved)

        val explicitTrue = CloudSqlApiClient.parseMe(JSONObject().put("userId", "u1").put("approved", true))
        assertTrue(explicitTrue!!.approved)
    }

    @Test
    fun isAuthorizedMe_rejectsNullUnapprovedOrMismatchedUid() {
        assertFalse(CloudSqlApiClient.isAuthorizedMe(null, "fb-1"))
        assertFalse(CloudSqlApiClient.isAuthorizedMe(RemoteMe("u1", "fb-1", "a@b.com", false), "fb-1"))
        assertFalse(CloudSqlApiClient.isAuthorizedMe(RemoteMe("u1", "fb-other", "a@b.com", true), "fb-1"))
        assertFalse(CloudSqlApiClient.isAuthorizedMe(RemoteMe("u1", "fb-1", "a@b.com", true), ""))
        assertTrue(CloudSqlApiClient.isAuthorizedMe(RemoteMe("u1", "fb-1", "a@b.com", true), "fb-1"))
        assertTrue(CloudSqlApiClient.isAuthorizedMe(RemoteMe("u1", null, "a@b.com", true), "fb-1"))
    }

    @Test
    fun isSafeBaseUrl_enforcesHttpsForRemoteHosts() {
        assertFalse(CloudSqlApiClient.isSafeBaseUrl(""))
        assertFalse(CloudSqlApiClient.isSafeBaseUrl("YOUR_BACKEND_API_URL"))
        assertFalse(CloudSqlApiClient.isSafeBaseUrl("http://example.com"))
        assertTrue(CloudSqlApiClient.isSafeBaseUrl("https://example.com"))
        assertTrue(CloudSqlApiClient.isSafeBaseUrl("http://10.0.2.2:8080"))
        assertTrue(CloudSqlApiClient.isSafeBaseUrl("http://localhost:8080"))
        assertTrue(CloudSqlApiClient.isSafeBaseUrl("http://127.0.0.1:8080"))
    }

    @Test
    fun resolveSafeWsUrl_blocksCrossHostAndCleartextRemoteWs() {
        assertEquals(
            "wss://api.example.com/ws",
            CloudSqlApiClient.resolveSafeWsUrl("https://api.example.com", "/ws"),
        )
        assertEquals(
            "wss://api.example.com/realtime",
            CloudSqlApiClient.resolveSafeWsUrl("https://api.example.com", "wss://api.example.com/realtime"),
        )
        assertNull(
            CloudSqlApiClient.resolveSafeWsUrl("https://api.example.com", "wss://evil.example.com/ws"),
        )
        assertNull(
            CloudSqlApiClient.resolveSafeWsUrl("https://api.example.com", "ws://api.example.com/ws"),
        )
        assertNull(
            CloudSqlApiClient.resolveSafeWsUrl("https://api.example.com", "//evil.example.com/ws"),
        )
        assertEquals(
            "ws://10.0.2.2:8080/ws",
            CloudSqlApiClient.resolveSafeWsUrl("http://10.0.2.2:8080", "/ws"),
        )
    }

    @Test
    fun resolveSafeRelativePath_rejectsExternalOrTraversalPaths() {
        assertEquals("/api/spec", CloudSqlApiClient.resolveSafeRelativePath("/api/spec", "/api/spec"))
        assertEquals("/api/v2/spec", CloudSqlApiClient.resolveSafeRelativePath("api/v2/spec", "/api/spec"))
        assertEquals("/api/spec", CloudSqlApiClient.resolveSafeRelativePath("//evil.example.com/spec", "/api/spec"))
        assertEquals("/api/spec", CloudSqlApiClient.resolveSafeRelativePath("https://evil.example.com/spec", "/api/spec"))
        assertEquals("/api/spec", CloudSqlApiClient.resolveSafeRelativePath("/api/../admin", "/api/spec"))
    }

    @Test
    fun incognitoSignInScreen_rendersOnlyLoginButton() {
        composeRule.setContent {
            BbcRadio2Theme {
                IncognitoSignInScreen(
                    isBusy = false,
                    onAuthSuccess = {},
                    onAuthError = {},
                )
            }
        }
        composeRule.onNodeWithTag("incognito_signin_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("google_signin_button").assertIsDisplayed()
        composeRule.onNodeWithText("Big Dick Radio", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("BACKEND_API_URL", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("room profile", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        composeRule.onNodeWithText("Radio").assertDoesNotExist()
    }
}

package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.example.data.SupabaseConfig
import com.example.notifications.AntiSpamDecision
import com.example.notifications.NotificationAntiSpamGuard
import com.example.notifications.NotificationKind
import com.example.notifications.NotificationSettings
import com.example.notifications.RoomNotificationManager
import com.example.ui.screens.AppUpdateDialog
import com.example.ui.screens.AppUpdateHeaderTitle
import com.example.ui.theme.BbcRadio2Theme
import com.example.update.ApkUpdateManifest
import com.example.update.AppUpdateClient
import com.example.update.AppUpdateStatus
import com.example.update.AppUpdateUiState
import com.example.update.AppUpdateVersionComparator
import com.example.update.SemanticVersion
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class AppUpdateTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleManifest(
        available: Boolean = true,
        configured: Boolean = true,
        filename: String = "app-latest.apk",
        downloadUrl: String = "/api/apk/latest",
        tagName: String? = "v5.7.0",
        releaseName: String? = "Release v5.7.0",
        sizeBytes: Long? = 12_345_678L,
        updatedAt: String? = "2026-12-25T10:00:00Z",
    ): ApkUpdateManifest {
        val json = JSONObject()
            .put("available", available)
            .put("configured", configured)
            .put("filename", filename)
            .put("downloadUrl", downloadUrl)
        if (tagName != null) json.put("tagName", tagName)
        if (releaseName != null) json.put("releaseName", releaseName)
        if (sizeBytes != null) json.put("sizeBytes", sizeBytes)
        if (updatedAt != null) json.put("updatedAt", updatedAt)
        return AppUpdateClient.parseManifest(json)
    }

    @Test
    fun parseManifest_parsesFullSampleAndMissingOptionalFields() {
        val full = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "filename": "app-latest.apk",
                  "downloadUrl": "/api/apk/latest",
                  "tagName": "v1.2.3",
                  "releaseName": "Release name",
                  "sizeBytes": 12345678,
                  "updatedAt": "2026-12-25T00:00:00Z"
                }
                """.trimIndent()
            )
        )
        assertTrue(full.available)
        assertTrue(full.configured)
        assertEquals("app-latest.apk", full.filename)
        assertEquals("/api/apk/latest", full.downloadUrl)
        assertEquals("v1.2.3", full.tagName)
        assertEquals("Release name", full.releaseName)
        assertEquals(12_345_678L, full.sizeBytes)
        assertNotNull(full.updatedAtMs)
        assertEquals("v1.2.3", full.displayBadgeLabel())
        assertEquals("11.8 MB", full.formattedSize())

        val minimal = AppUpdateClient.parseManifest(
            JSONObject().put("available", false).put("configured", false)
        )
        assertFalse(minimal.available)
        assertFalse(minimal.configured)
        assertEquals("app-latest.apk", minimal.filename)
        assertEquals("/api/apk/latest", minimal.downloadUrl)
        assertNull(minimal.tagName)
        assertNull(minimal.releaseName)
        assertNull(minimal.sizeBytes)
        assertNull(minimal.updatedAtMs)
    }

    @Test
    fun semanticVersionAndComparator_handleSemVerPreReleaseAndDowngrades() {
        val v123 = SemanticVersion.parse("v1.2.3")!!
        val v124 = SemanticVersion.parse("v1.2.4")!!
        val v56 = SemanticVersion.parse("5.6")!!
        val v570Rc1 = SemanticVersion.parse("v5.7.0-rc1")!!
        val v570 = SemanticVersion.parse("v5.7.0")!!

        assertTrue(v124 > v123)
        assertTrue(v570 > v570Rc1)
        assertTrue(v570Rc1 > v56)
        assertFalse(v123 > v56)

        assertTrue(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = sampleManifest(tagName = "v5.7.0"),
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = sampleManifest(tagName = "v5.6"),
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = sampleManifest(tagName = "v1.2.3"),
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = sampleManifest(available = false, configured = true, tagName = "v9.0.0"),
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = sampleManifest(available = true, configured = false, tagName = "v9.0.0"),
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )
        assertTrue(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = sampleManifest(tagName = "latest", releaseName = "Hotfix v5.7.1"),
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )
    }

    @Test
    fun versionComparator_handlesReleaseNameBuildCodesAndFingerprint() {
        val v57Build57 = sampleManifest(
            tagName = "latest",
            releaseName = "Big Dick Radio v5.7 (build 57 · debug)",
            updatedAt = "2026-12-25T10:00:00Z",
        )
        val v57Build58 = sampleManifest(
            tagName = "latest",
            releaseName = "Big Dick Radio v5.7 (build 58 · debug)",
            updatedAt = "2026-12-25T10:00:00Z",
        )

        assertEquals(57, v57Build57.parsedBuildCode)
        assertEquals(58, v57Build58.parsedBuildCode)
        assertNotEquals(v57Build57.fingerprint, v57Build58.fingerprint)
        assertEquals("bbc_radio2_app_updates_v2", RoomNotificationManager.CHANNEL_APP_UPDATES)

        assertTrue(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = v57Build57,
                installedVersionName = "5.6",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
                installedVersionCode = 56,
            )
        )
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = v57Build57,
                installedVersionName = "5.7",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
                installedVersionCode = 57,
            )
        )
        assertTrue(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = v57Build58,
                installedVersionName = "5.7",
                installedBuildTimestampMs = 1_000_000L,
                lastInstalledRemoteUpdatedAtMs = 0L,
                installedVersionCode = 57,
            )
        )
    }

    @Test
    fun versionComparator_rollingLatestUsesGraceWindowAndInstalledTimestamp() {
        val baseBuildMs = 1_798_192_800_000L // 2026-12-25T10:00:00Z
        val manifest = sampleManifest(
            tagName = "latest",
            releaseName = "Latest Build (debug)",
            updatedAt = "2026-12-25T10:02:00Z",
        )
        // Within 3m grace window: must not trigger update
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = manifest,
                installedVersionName = "5.6",
                installedBuildTimestampMs = baseBuildMs,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )

        val newerManifest = sampleManifest(
            tagName = "latest",
            releaseName = "Latest Build (debug)",
            updatedAt = "2026-12-25T10:04:00Z",
        )
        // Past 3m grace window: triggers update
        assertTrue(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = newerManifest,
                installedVersionName = "5.6",
                installedBuildTimestampMs = baseBuildMs,
                lastInstalledRemoteUpdatedAtMs = 0L,
            )
        )

        // Already installed remote updatedAt suppresses loop
        assertFalse(
            AppUpdateVersionComparator.isUpdateAvailable(
                manifest = newerManifest,
                installedVersionName = "5.6",
                installedBuildTimestampMs = baseBuildMs,
                lastInstalledRemoteUpdatedAtMs = newerManifest.updatedAtMs!!,
            )
        )
    }

    @Test
    fun updateClient_enforcesSafeUrlsAndSanitizesFilenames() {
        val base = "https://big-dick-radio.ai.studio"
        assertEquals(
            "$base/api/apk/latest",
            AppUpdateClient.resolveSafeDownloadUrl(base, "/api/apk/latest"),
        )
        assertEquals(
            "$base/api/apk/v2",
            AppUpdateClient.resolveSafeDownloadUrl(base, "https://big-dick-radio.ai.studio/api/apk/v2"),
        )
        assertNull(AppUpdateClient.resolveSafeDownloadUrl(base, "https://evil.example/app.apk"))
        assertNull(AppUpdateClient.resolveSafeDownloadUrl(base, "//evil.example/app.apk"))
        assertNull(AppUpdateClient.resolveSafeDownloadUrl(base, "http://big-dick-radio.ai.studio/api/apk/latest"))
        assertNull(AppUpdateClient.resolveSafeDownloadUrl(base, "/api/../secret"))
        assertNull(AppUpdateClient.resolveSafeDownloadUrl(base, "https://user:pass@big-dick-radio.ai.studio/api/apk/latest"))

        assertEquals("evil.apk", AppUpdateClient.sanitizeApkFilename("../../evil.apk"))
        assertEquals("build_1.apk", AppUpdateClient.sanitizeApkFilename("dir/build 1"))
        assertEquals("app-latest.apk", AppUpdateClient.sanitizeApkFilename("..."))
    }

    @Test
    fun updateClient_prefersSyncedPartyWebUrlAndFallsBackSafely() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        try {
            SupabaseConfig.clearSyncedWebUrl(ctx)
            assertEquals(
                AppUpdateClient.DEFAULT_UPDATE_BASE_URL,
                AppUpdateClient.resolveUpdateBaseUrl(ctx),
            )

            SupabaseConfig.updateSyncedWebUrl(ctx, "https://radio.example.com///")
            assertEquals(
                "https://radio.example.com",
                AppUpdateClient.resolveUpdateBaseUrl(ctx),
            )

            SupabaseConfig.updateSyncedWebUrl(ctx, "http://evil.example")
            assertEquals(
                AppUpdateClient.DEFAULT_UPDATE_BASE_URL,
                AppUpdateClient.resolveUpdateBaseUrl(ctx),
            )
        } finally {
            SupabaseConfig.clearSyncedWebUrl(ctx)
        }
    }

    @Test
    fun antiSpamGuard_deliversAppUpdatesImmediatelyWhileRespectingToggles() {
        val guard = NotificationAntiSpamGuard()
        val settings = NotificationSettings()
        val now = 1_798_192_800_000L

        val chatDecision = guard.evaluate(
            settings = settings,
            kind = NotificationKind.CHAT_MESSAGES,
            dedupKey = "chat:1",
            isOwnAction = false,
            nowMs = now,
        )
        assertTrue(chatDecision is AntiSpamDecision.Allow)

        // Update notification immediately after chat (within 2s global gap) is still allowed
        val updateDecision = guard.evaluate(
            settings = settings,
            kind = NotificationKind.APP_UPDATES,
            dedupKey = "app_update:v5.7.0",
            isOwnAction = false,
            nowMs = now + 500L,
        )
        assertTrue(updateDecision is AntiSpamDecision.Allow)

        // Master disabled suppresses APP_UPDATES
        assertTrue(
            guard.evaluate(
                settings = settings.copy(masterEnabled = false),
                kind = NotificationKind.APP_UPDATES,
                dedupKey = "app_update:v5.8.0",
                isOwnAction = false,
                nowMs = now + 10_000L,
            ) is AntiSpamDecision.Suppress
        )

        // Temporary mute suppresses APP_UPDATES
        assertTrue(
            guard.evaluate(
                settings = settings.copy(mutedUntilMs = now + 60_000L),
                kind = NotificationKind.APP_UPDATES,
                dedupKey = "app_update:v5.9.0",
                isOwnAction = false,
                nowMs = now + 10_000L,
            ) is AntiSpamDecision.Suppress
        )

        // Kind toggle off suppresses APP_UPDATES
        val kindOffMap = settings.kindEnabled.toMutableMap().apply { put(NotificationKind.APP_UPDATES, false) }
        assertTrue(
            guard.evaluate(
                settings = settings.copy(kindEnabled = kindOffMap),
                kind = NotificationKind.APP_UPDATES,
                dedupKey = "app_update:v6.0.0",
                isOwnAction = false,
                nowMs = now + 10_000L,
            ) is AntiSpamDecision.Suppress
        )
    }

    @Test
    fun headerTitle_showsVersionAndHidesBadgeWhenUpToDate() {
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateHeaderTitle(
                    updateState = AppUpdateUiState(
                        installedVersion = "5.6",
                        status = AppUpdateStatus.UP_TO_DATE,
                    ),
                    onClick = {},
                )
            }
        }
        composeRule.onNodeWithText("Big Dick Radio").assertIsDisplayed()
        composeRule.onNodeWithTag("header_app_version").assertIsDisplayed()
        composeRule.onNodeWithText("v5.6").assertIsDisplayed()
        composeRule.onNodeWithTag("header_update_badge").assertDoesNotExist()
    }

    @Test
    fun headerTitle_showsUpdateBadgeWhenAvailableDownloadingOrReady() {
        val manifest = sampleManifest(tagName = "v5.7.0")
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateHeaderTitle(
                    updateState = AppUpdateUiState(
                        installedVersion = "5.6",
                        status = AppUpdateStatus.UPDATE_AVAILABLE,
                        manifest = manifest,
                    ),
                    onClick = {},
                )
            }
        }
        composeRule.onNodeWithTag("header_app_version").assertIsDisplayed()
        composeRule.onNodeWithTag("header_update_badge").assertIsDisplayed()
        composeRule.onNodeWithText("v5.7.0").assertIsDisplayed()
    }

    @Test
    fun headerTitle_showsInstallBadgeWhenReadyToInstall() {
        val manifest = sampleManifest(tagName = "v5.7.0")
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateHeaderTitle(
                    updateState = AppUpdateUiState(
                        installedVersion = "5.6",
                        status = AppUpdateStatus.READY_TO_INSTALL,
                        manifest = manifest,
                    ),
                    onClick = {},
                )
            }
        }
        composeRule.onNodeWithTag("header_update_badge").assertIsDisplayed()
        composeRule.onNodeWithText("Install").assertIsDisplayed()
    }

    @Test
    fun headerTitle_showsProgressBadgeWhenDownloading() {
        val manifest = sampleManifest(tagName = "v5.7.0")
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateHeaderTitle(
                    updateState = AppUpdateUiState(
                        installedVersion = "5.6",
                        status = AppUpdateStatus.DOWNLOADING,
                        manifest = manifest,
                        downloadBytesRead = 50L,
                        downloadTotalBytes = 100L,
                    ),
                    onClick = {},
                )
            }
        }
        composeRule.onNodeWithTag("header_update_badge").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertIsDisplayed()
    }

    @Test
    fun updateDialog_rendersAvailableDownloadPermissionAndReadyStates() {
        val manifest = sampleManifest(tagName = "v5.7.0", releaseName = "Studio Update 5.7")
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateDialog(
                    state = AppUpdateUiState(
                        installedVersion = "5.6",
                        installedVersionCode = 56,
                        status = AppUpdateStatus.UPDATE_AVAILABLE,
                        manifest = manifest,
                    ),
                    onCheckAgain = {},
                    onDownloadAndInstall = {},
                    onInstallNow = {},
                    onOpenInstallSettings = {},
                    onCancelDownload = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("App Updates").assertIsDisplayed()
        composeRule.onNodeWithText("v5.6 (build 56)").assertIsDisplayed()
        composeRule.onNodeWithText("Studio Update 5.7").assertIsDisplayed()
        composeRule.onNodeWithTag("update_download_install_button").assertIsDisplayed()
    }

    @Test
    fun updateDialog_rendersDownloadingProgressAndCancel() {
        val manifest = sampleManifest(tagName = "v5.7.0")
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateDialog(
                    state = AppUpdateUiState(
                        installedVersion = "5.6",
                        status = AppUpdateStatus.DOWNLOADING,
                        manifest = manifest,
                        downloadBytesRead = 6_000_000L,
                        downloadTotalBytes = 12_000_000L,
                    ),
                    onCheckAgain = {},
                    onDownloadAndInstall = {},
                    onInstallNow = {},
                    onOpenInstallSettings = {},
                    onCancelDownload = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithTag("update_download_progress").assertIsDisplayed()
        composeRule.onNodeWithText("50%").assertIsDisplayed()
        composeRule.onNodeWithTag("update_cancel_download_button").assertIsDisplayed()
    }

    @Test
    fun updateDialog_rendersUnknownSourcesPermissionPrompt() {
        val manifest = sampleManifest(tagName = "v5.7.0")
        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateDialog(
                    state = AppUpdateUiState(
                        installedVersion = "5.6",
                        status = AppUpdateStatus.NEEDS_INSTALL_PERMISSION,
                        manifest = manifest,
                    ),
                    onCheckAgain = {},
                    onDownloadAndInstall = {},
                    onInstallNow = {},
                    onOpenInstallSettings = {},
                    onCancelDownload = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithTag("update_open_install_settings_button").assertIsDisplayed()
        composeRule.onNodeWithText("Allow & Install").assertIsDisplayed()
    }
}

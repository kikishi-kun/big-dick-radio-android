package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.ui.screens.AppUpdateDialog
import com.example.ui.screens.WhatsNewDialog
import com.example.ui.theme.BbcRadio2Theme
import com.example.update.ApkUpdateManifest
import com.example.update.AppChangelogParser
import com.example.update.AppChangelogRepository
import com.example.update.AppUpdateClient
import com.example.update.AppUpdateCoordinator
import com.example.update.AppUpdatePrefs
import com.example.update.AppUpdateStatus
import com.example.update.AppUpdateUiState
import com.example.update.ChangelogEntry
import com.example.update.ChangelogSource
import com.example.update.PostUpdateNotice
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
class AppChangelogTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun parseMarkdownNotes_extractsCleanBulletsAndSkipsBoilerplate() {
        val body = """
            ## What's New in v5.11 (build 61)
            - **Swipe navigation** between main tabs
            * Persistent `changelog` visible before & after updating
            • Fixed [radio reconnect](https://example.com) timeout
            
            Automated debug APK v5.11 (build 61) built from commit abc1234.
            Asset: `app-latest.apk`
        """.trimIndent()

        val notes = AppChangelogParser.parseMarkdownNotes(body)
        assertEquals(
            listOf(
                "Swipe navigation between main tabs",
                "Persistent changelog visible before & after updating",
                "Fixed radio reconnect timeout",
            ),
            notes,
        )
    }

    @Test
    fun parseManifest_readsReleaseNotesAndRoundTripsJson() {
        val manifest = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "filename": "app-latest.apk",
                  "downloadUrl": "/api/apk/latest",
                  "tagName": "v5.11",
                  "releaseName": "Big Dick Radio v5.11 (build 61)",
                  "sizeBytes": 14000000,
                  "updatedAt": "2026-12-26T12:00:00Z",
                  "body": "## What's New\n- Added dark glow polish\n- Faster stream startup\nAsset: app-latest.apk"
                }
                """.trimIndent()
            )
        )

        assertEquals(
            listOf("Added dark glow polish", "Faster stream startup"),
            manifest.displayChanges(),
        )

        val roundTripped = ApkUpdateManifest.fromJson(manifest.toJson())
        assertEquals(manifest.displayChanges(), roundTripped.displayChanges())
        assertEquals("5.11", roundTripped.toChangelogEntry()?.normalizedVersion)
        assertEquals(61, roundTripped.toChangelogEntry()?.versionCode)
    }

    @Test
    fun bundledChangelog_loadsFromAssetsAndMergesWithPersistedHistory() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bundled = AppChangelogRepository.loadBundled(context)
        assertTrue("Bundled changelog should not be empty", bundled.isNotEmpty())
        assertTrue(bundled.any { it.normalizedVersion == "5.10" })

        val remoteOnly = ChangelogEntry(
            version = "5.11",
            versionCode = 61,
            date = "2026-12-26",
            changes = listOf("New feature from server release"),
            source = ChangelogSource.INSTALLED_HISTORY,
        )
        val merged = AppChangelogParser.mergeEntries(bundled, listOf(remoteOnly))
        assertEquals("5.11", merged.first().normalizedVersion)
        assertTrue(merged.any { it.normalizedVersion == "5.10" })
    }

    @Test
    fun promotePendingInstall_persistsRemoteChangelogAndCreatesPostUpdateNotice() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppUpdateCoordinator.ensureInitialized(context)
        val prefs = AppUpdatePrefs(context)
        prefs.clearPendingInstall()
        prefs.savePendingPostUpdateNotice(null)
        prefs.saveLastSeenVersion(60, "5.10")
        prefs.savePendingInstall(
            remoteUpdatedAtMs = 1_798_300_000_000L,
            buildTimestampMs = 1_798_200_000_000L,
            packageLastUpdateTimeMs = 1_000L,
            previousVersion = "5.10",
            previousVersionCode = 60,
            targetVersion = "5.11",
            targetVersionCode = 61,
            releaseName = "Big Dick Radio v5.11 (build 61)",
            changelog = listOf("Added live equalizer presets", "Reduced audio buffering"),
        )

        val promoted = AppUpdateCoordinator.promotePendingInstallIfCompleted(
            appCtx = context,
            installedVersionName = "5.11",
            installedVersionCode = 61,
            installedBuildTimestampMs = 1_798_350_000_000L,
        )
        assertTrue(promoted)

        val notice = prefs.loadPendingPostUpdateNotice()
        assertNotNull(notice)
        assertEquals("5.10", notice?.previousVersion)
        assertEquals("5.11", notice?.currentVersion)
        assertTrue(
            notice?.entries?.any { it.changes.contains("Added live equalizer presets") } == true
        )

        val history = AppChangelogRepository.loadFullHistory(context, prefs)
        assertTrue(history.any { it.normalizedVersion == "5.11" && it.changes.contains("Reduced audio buffering") })

        // Session sign-out clears cached manifest but preserves changelog history
        prefs.clearSession()
        assertTrue(prefs.loadChangelogHistory().any { it.normalizedVersion == "5.11" })

        AppUpdateCoordinator.dismissPostUpdateNotice(context)
        assertNull(prefs.loadPendingPostUpdateNotice())
    }

    @Test
    fun detectDirectAppUpdate_generatesNoticeAcrossSkippedVersions() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = AppUpdatePrefs(context)
        prefs.clearPendingInstall()
        prefs.savePendingPostUpdateNotice(null)
        prefs.saveLastSeenVersion(57, "5.7")

        AppUpdateCoordinator.ensureInitialized(context)
        val notice = AppUpdateCoordinator.detectDirectAppUpdate(
            appCtx = context,
            installedVersionName = "5.10",
            installedVersionCode = 60,
        )
        assertNotNull(notice)
        assertEquals("5.7", notice?.previousVersion)
        assertEquals("5.10", notice?.currentVersion)
        val versions = notice?.entries?.map { it.normalizedVersion }.orEmpty()
        assertTrue(versions.contains("5.10"))
        assertTrue(versions.contains("5.9"))
        assertTrue(versions.contains("5.8"))
        assertFalse(versions.contains("5.7"))
    }

    @Test
    fun updateDialog_showsIncomingChangelogBeforeUpdatingAndHistoryAfter() {
        val manifest = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "filename": "app-latest.apk",
                  "downloadUrl": "/api/apk/latest",
                  "tagName": "v5.11",
                  "releaseName": "Big Dick Radio v5.11",
                  "changes": ["Pre-update changelog bullet one", "Pre-update changelog bullet two"]
                }
                """.trimIndent()
            )
        )
        val history = listOf(
            ChangelogEntry(
                version = "5.10",
                versionCode = 60,
                date = "2026-12-25",
                changes = listOf("Swipe left and right between screens"),
            )
        )

        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateDialog(
                    state = AppUpdateUiState(
                        installedVersion = "5.10",
                        installedVersionCode = 60,
                        status = AppUpdateStatus.UPDATE_AVAILABLE,
                        manifest = manifest,
                        changelogHistory = history,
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
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("update_incoming_changelog").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("What's in this update").assertIsDisplayed()
        composeRule.onNodeWithText("Pre-update changelog bullet one").assertIsDisplayed()
        composeRule.onNodeWithTag("changelog_history_section").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun whatsNewDialog_displaysPostUpdateChangesAndDismisses() {
        var dismissed = false
        val notice = PostUpdateNotice(
            previousVersion = "5.9",
            previousVersionCode = 59,
            currentVersion = "5.10",
            currentVersionCode = 60,
            entries = listOf(
                ChangelogEntry(
                    version = "5.10",
                    versionCode = 60,
                    date = "2026-12-25",
                    title = "Swipe Navigation & Always-On Changelog",
                    changes = listOf("Swipe left and right between main screens"),
                )
            ),
        )

        composeRule.setContent {
            BbcRadio2Theme {
                WhatsNewDialog(
                    notice = notice,
                    onViewFullChangelog = {},
                    onDismiss = { dismissed = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Updated to v5.10").assertIsDisplayed()
        composeRule.onNodeWithText("Upgraded from v5.9").assertIsDisplayed()
        composeRule.onNodeWithText("Swipe left and right between main screens").assertIsDisplayed()
        composeRule.onNodeWithTag("whats_new_dismiss_button").performClick()
        assertTrue(dismissed)
    }

    @Test
    fun parseManifest_handlesNestedReleaseSnakeCaseEmptyChangesAndCommitObjects() {
        val manifest = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "filename": "app-latest.apk",
                  "downloadUrl": "/api/apk/latest",
                  "tag_name": "v5.17",
                  "release_name": "Big Dick Radio v5.17 (build 67)",
                  "changes": [],
                  "release_notes": "Includes the latest Big Dick Radio fixes and improvements.",
                  "release": {
                    "body": "## What's New in v5.17 (build 67)\\n- Added status manager quick edit\\n- Automated changelog generation bundled into every APK\\nBuilt from commit `12345678` on 2026-12-26.",
                    "html_url": "https://github.com/acme/bdr/releases/tag/latest"
                  }
                }
                """.trimIndent()
            )
        )
        assertTrue(manifest.hasSpecificReleaseNotes())
        assertEquals(
            listOf(
                "Added status manager quick edit",
                "Automated changelog generation bundled into every APK",
            ),
            manifest.displayChanges(),
        )
        assertEquals("https://github.com/acme/bdr/releases/tag/latest", manifest.releaseUrl)
        assertEquals(
            "https://api.github.com/repos/acme/bdr/releases/tags/latest",
            AppUpdateClient.parseGitHubReleaseApiUrl(manifest.releaseUrl),
        )
        assertNull(AppUpdateClient.parseGitHubReleaseApiUrl("https://evil.example/acme/bdr/releases/latest"))

        val commitManifest = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "tagName": "v5.18",
                  "commits": [
                    {"commit": {"message": "chore: bump app version to 5.18 (68) [skip ci]"}},
                    {"commit": {"message": "feat: add release notes fallback\n\nExtra details"}}
                  ]
                }
                """.trimIndent()
            )
        )
        assertEquals(listOf("feat: add release notes fallback"), commitManifest.displayChanges())
    }

    @Test
    fun enrichFromApk_readsBundledChangelogWhenManifestHasNoNotes() {
        val tempApk = java.io.File.createTempFile("test_update_", ".apk")
        try {
            java.util.zip.ZipOutputStream(tempApk.outputStream()).use { zip ->
                zip.putNextEntry(java.util.zip.ZipEntry("assets/changelog.json"))
                val json = """
                    [
                      {
                        "version": "5.17",
                        "versionCode": 67,
                        "date": "2026-12-26",
                        "title": "Status Polish",
                        "changes": ["Fixed release notes display in App Updates"]
                      }
                    ]
                """.trimIndent()
                zip.write(json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val bareManifest = AppUpdateClient.parseManifest(
                JSONObject(
                    """
                    {
                      "available": true,
                      "configured": true,
                      "filename": "app-latest.apk",
                      "downloadUrl": "/api/apk/latest",
                      "tagName": "latest",
                      "releaseName": "Big Dick Radio v5.17 (build 67)"
                    }
                    """.trimIndent()
                )
            )
            assertFalse(bareManifest.hasSpecificReleaseNotes())

            val enriched = AppUpdateCoordinator.enrichFromApkIfNeeded(bareManifest, tempApk)
            assertTrue(enriched.hasSpecificReleaseNotes())
            assertEquals(
                listOf("Fixed release notes display in App Updates"),
                enriched.displayChanges(),
            )
        } finally {
            tempApk.delete()
        }
    }

    @Test
    fun updateDialog_showsLoadingAndRefreshAffordanceWhenNotesMissing() {
        val emptyManifest = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "filename": "app-latest.apk",
                  "downloadUrl": "/api/apk/latest",
                  "tagName": "v5.17",
                  "releaseName": "Big Dick Radio v5.17 (build 67)",
                  "changes": ["Includes the latest Big Dick Radio fixes and improvements."]
                }
                """.trimIndent()
            )
        )
        var refreshClicked = false

        composeRule.setContent {
            BbcRadio2Theme {
                AppUpdateDialog(
                    state = AppUpdateUiState(
                        installedVersion = "5.16",
                        installedVersionCode = 66,
                        status = AppUpdateStatus.UPDATE_AVAILABLE,
                        manifest = emptyManifest,
                        isRefreshingReleaseNotes = false,
                    ),
                    onCheckAgain = {},
                    onDownloadAndInstall = {},
                    onInstallNow = {},
                    onOpenInstallSettings = {},
                    onCancelDownload = {},
                    onDismiss = {},
                    onRefreshNotes = { refreshClicked = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("update_refresh_notes_button").performScrollTo().performClick()
        assertTrue(refreshClicked)
    }

    @Test
    fun updateState_effectiveIncomingManifestFallsBackToMatchingHistoryEntry() {
        val bareManifest = AppUpdateClient.parseManifest(
            JSONObject(
                """
                {
                  "available": true,
                  "configured": true,
                  "tagName": "latest",
                  "releaseName": "Big Dick Radio v5.17 (build 67)"
                }
                """.trimIndent()
            )
        )
        val state = AppUpdateUiState(
            installedVersion = "5.16",
            installedVersionCode = 66,
            status = AppUpdateStatus.UPDATE_AVAILABLE,
            manifest = bareManifest,
            changelogHistory = listOf(
                ChangelogEntry(
                    version = "5.17",
                    versionCode = 67,
                    changes = listOf("History-backed release note"),
                ),
            ),
        )
        assertTrue(state.hasIncomingReleaseNotes)
        assertEquals(listOf("History-backed release note"), state.effectiveIncomingChanges())
    }
}

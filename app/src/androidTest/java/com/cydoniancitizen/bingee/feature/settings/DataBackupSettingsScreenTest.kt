package com.cydoniancitizen.bingee.feature.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.cydoniancitizen.bingee.R
import com.cydoniancitizen.bingee.core.designsystem.theme.BingeeTheme
import com.cydoniancitizen.bingee.data.importexport.BackupPreview
import com.cydoniancitizen.bingee.testutil.TestLocaleRule
import com.cydoniancitizen.bingee.testutil.localizedTestContext
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DataBackupSettingsScreenTest {
    @get:Rule(order = 0)
    val localeRule = TestLocaleRule()

    private val context get() = localizedTestContext

    @get:Rule(order = 1)
    val composeRule = createComposeRule()

    @Test
    fun backupActionsAndTvTimeImportAreReachable() {
        val tvTimeOpened = AtomicBoolean(false)

        composeRule.setContent {
            BingeeTheme {
                DataBackupSettingsContent(
                    backupState = BackupUiState(),
                    onSaveBackup = {},
                    onShareBackup = {},
                    onRestoreBackup = {},
                    onConfirmRestore = {},
                    onCancelRestore = {},
                    onDismissBackupFeedback = {},
                    onOpenTvTimeImport = { tvTimeOpened.set(true) },
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithText(context.getString(R.string.settings_backup_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.backup_save)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.backup_share)).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.backup_restore)).performScrollTo().assertIsDisplayed()
        composeRule.onNode(hasText(context.getString(R.string.tvtime_import_open_action)) and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNode(
            hasText(context.getString(R.string.tvtime_import_open_action)) and hasClickAction()
        ).performClick()
        assertTrue(tvTimeOpened.get())
    }

    @Test
    fun restorePreviewUsesLocalizedTitleMovieAndSeriesCounts() {
        fun preview(mediaCount: Int, movieCount: Int, seriesCount: Int) = BackupPreview(
            schemaVersion = 3,
            exportedAt = "2026-11-30T12:00:00Z",
            mediaCount = mediaCount,
            movieCount = movieCount,
            seriesCount = seriesCount,
            libraryCount = 0,
            watchedMovieCount = 0,
            watchedEpisodeCount = 0,
            ratingCount = 0,
            currentLibraryCount = 0,
            notificationLeadDays = 0,
            notifyMovieReleases = false,
            notifySeasonPremieres = false,
            notifyEpisodeAirings = false
        )

        val previewState = mutableStateOf(preview(0, 0, 0))
        composeRule.setContent {
            BingeeTheme {
                DataBackupSettingsContent(
                    backupState = BackupUiState(
                        operation = BackupOperation.PREVIEW_READY,
                        preview = previewState.value
                    ),
                    onSaveBackup = {},
                    onShareBackup = {},
                    onRestoreBackup = {},
                    onConfirmRestore = {},
                    onCancelRestore = {},
                    onDismissBackupFeedback = {},
                    onOpenTvTimeImport = {},
                    onBack = {}
                )
            }
        }

        val english = context.resources.configuration.locales[0].language == "en"
        val cases = listOf(
            Triple(0, 0, 0) to if (english) {
                "Incoming: 0 titles (0 movies, 0 series)."
            } else {
                "In arrivo: 0 titoli (0 film, 0 serie)."
            },
            Triple(1, 1, 0) to if (english) {
                "Incoming: 1 title (1 movie, 0 series)."
            } else {
                "In arrivo: 1 titolo (1 film, 0 serie)."
            },
            Triple(1, 0, 1) to if (english) {
                "Incoming: 1 title (0 movies, 1 series)."
            } else {
                "In arrivo: 1 titolo (0 film, 1 serie)."
            },
            Triple(2, 2, 0) to if (english) {
                "Incoming: 2 titles (2 movies, 0 series)."
            } else {
                "In arrivo: 2 titoli (2 film, 0 serie)."
            },
            Triple(2, 0, 2) to if (english) {
                "Incoming: 2 titles (0 movies, 2 series)."
            } else {
                "In arrivo: 2 titoli (0 film, 2 serie)."
            },
            Triple(2, 1, 1) to if (english) {
                "Incoming: 2 titles (1 movie, 1 series)."
            } else {
                "In arrivo: 2 titoli (1 film, 1 serie)."
            }
        )

        cases.forEach { (counts, expectedText) ->
            composeRule.runOnIdle {
                previewState.value = preview(counts.first, counts.second, counts.third)
            }
            composeRule.onNodeWithText(expectedText).assertIsDisplayed()
        }
    }
}

package app.voxlocal.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.voxlocal.AppGraph
import app.voxlocal.FakeSettingsRepository
import app.voxlocal.IdleDownloadCoordinator
import app.voxlocal.VoxLocalViewModelFactory
import app.voxlocal.data.catalog.FixtureCatalog
import app.voxlocal.data.catalog.ShippingCatalog
import app.voxlocal.domain.screen.HistoryScreenState
import app.voxlocal.domain.screen.HomeScreenState
import app.voxlocal.domain.screen.ModelDetailScreenState
import app.voxlocal.domain.screen.ModelsScreenState
import app.voxlocal.domain.screen.modelDetailState
import app.voxlocal.domain.screen.modelsScreenState
import app.voxlocal.ui.history.HistoryScreen
import app.voxlocal.ui.home.HomeScreen
import app.voxlocal.ui.models.ModelDetailScreen
import app.voxlocal.ui.models.ModelsScreen
import app.voxlocal.ui.onboarding.OnboardingScreen
import app.voxlocal.ui.theme.VoxLocalTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SDK 35 matches robolectric.properties. SDK 36+ needs JDK 21, and Actions uses JDK 17. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class ShellScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun onboardingShowsTheNameTaglineAndTheUncheckedGboardExpectation() {
        var continued = false
        var openedSettings = false
        var openedKeyboard = false
        var openedOverlay = false
        var openedAccessibility = false
        compose.setContent {
            VoxLocalTheme {
                OnboardingScreen(
                    onContinue = { continued = true },
                    onVoiceSettings = { openedSettings = true },
                    onKeyboardSettings = { openedKeyboard = true },
                    onOverlaySettings = { openedOverlay = true },
                    onAccessibilitySettings = { openedAccessibility = true },
                )
            }
        }
        compose.onNodeWithText("VoxLocal").assertIsDisplayed()
        compose.onNodeWithText("Voice AI. Completely on-device.").assertIsDisplayed()
        compose.onNodeWithText(
            "Gboard is expected not to use another app's voice recognition. That has not been checked on this phone.",
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(
            "Dictation uses the microphone on this phone. Audio stays on the device. Home asks for permission when you tap Microphone.",
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Choose VoxLocal in the system voice-input settings. This app cannot select it for you.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Voice input settings").performScrollTo().performClick()
        assertTrue(openedSettings)
        compose.onNodeWithText(
            "Enable VoxLocal in the keyboard settings, then switch to Voice input. Use that when the keyboard you type with does not call system voice input.",
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Keyboard settings").performScrollTo().performClick()
        assertTrue(openedKeyboard)
        compose.onNodeWithText(
            "A button can sit on top of the app you are typing in. Your keyboard stays. Tap the button to record. Tap the check mark to stop and place the text in the field. Tap X to discard the recording.",
        ).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Display over other apps").performScrollTo().performClick()
        assertTrue(openedOverlay)
        compose.onNodeWithText("Accessibility settings").performScrollTo().performClick()
        assertTrue(openedAccessibility)
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        assertTrue(continued)
    }

    @Test
    fun homeIsIdleWithNoModelAndNoTranscript() {
        compose.setContent {
            VoxLocalTheme {
                HomeScreen(
                    state = HomeScreenState.Unavailable,
                    onMicrophone = {},
                    onCancel = {},
                    onCopy = {},
                    onSetup = {},
                )
            }
        }
        compose.onNodeWithText("Idle").assertIsDisplayed()
        compose.onNodeWithText("No speech model").assertIsDisplayed()
        compose.onNodeWithText("No text yet").assertIsDisplayed()
        compose.onNodeWithText("Downloads are not available yet.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Transcription is not available yet.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Microphone").performScrollTo().assertIsNotEnabled()
        compose.onNodeWithText("Cancel").assertIsNotEnabled()
        compose.onNodeWithText("Copy").assertIsNotEnabled()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test
    fun homeEnablesTheMicrophoneWhenDictationIsWired() {
        compose.setContent {
            VoxLocalTheme {
                HomeScreen(
                    state = HomeScreenState.Unavailable.copy(transcriptionAvailable = true),
                    onMicrophone = {},
                    onCancel = {},
                    onCopy = {},
                    onSetup = {},
                )
            }
        }
        compose.onNodeWithText("Idle").assertIsDisplayed()
        compose.onNodeWithText("Microphone").performScrollTo().assertIsEnabled()
        compose.onNodeWithText("Transcription is not available yet.").assertDoesNotExist()
        compose.onNodeWithText("Downloads are not available yet.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test
    fun modelsHaveNoPolishSwitchAndNoDownload() {
        compose.setContent {
            VoxLocalTheme {
                ModelsScreen(state = ModelsScreenState.Empty, onOpenDetail = {})
            }
        }
        compose.onNodeWithText("No speech models.").assertIsDisplayed()
        compose.onNodeWithText("The language model is not available yet.").assertIsDisplayed()
        compose.onNodeWithText("Downloads are not available yet.").assertIsDisplayed()
        compose.onNodeWithText("Transcription is not available yet.").assertIsDisplayed()
        compose.onAllNodes(switchRole()).assertCountEquals(0)
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
    }

    @Test
    fun theSpeechFixtureIsVisibleAndCannotBeRun() {
        compose.setContent {
            VoxLocalTheme {
                ModelsScreen(state = FixtureCatalog.modelsScreenState(), onOpenDetail = {})
            }
        }
        compose.onNodeWithText("Fixture ASR (not a real model)").assertIsDisplayed()
        compose.onNodeWithText("Fixture — not a real model").assertIsDisplayed()
        compose.onNodeWithText("The language model is not available yet.").assertIsDisplayed()
        compose.onNodeWithText("Downloads are not available yet.").assertIsDisplayed()
        compose.onNodeWithText("Transcription is not available yet.").assertIsDisplayed()
        compose.onNodeWithText("No speech models.").assertDoesNotExist()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
        compose.onNodeWithText("example.invalid").assertDoesNotExist()
        compose.onAllNodes(switchRole()).assertCountEquals(0)
    }

    @Test
    fun fixtureDetailShowsSizeLicenseAndLanguageWithoutADownload() {
        compose.setContent {
            VoxLocalTheme {
                ModelDetailScreen(state = FixtureCatalog.modelDetailState())
            }
        }
        compose.onNodeWithText("Fixture ASR (not a real model)").assertIsDisplayed()
        compose.onNodeWithText("Fixture — not a real model").assertIsDisplayed()
        compose.onNodeWithText("32 bytes").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("fixture").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("en").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Not a real model.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("No model is selected.").assertDoesNotExist()
        compose.onNodeWithText("Not available yet.").assertDoesNotExist()
        compose.onNodeWithText("Download").assertDoesNotExist()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
        compose.onNodeWithText("example.invalid").assertDoesNotExist()
    }

    @Test
    fun whisperSmallCanBeDownloadedAndTheFixtureCannot() {
        compose.setContent {
            VoxLocalTheme {
                ModelsScreen(state = ShippingCatalog.modelsScreenState(), onOpenDetail = {})
            }
        }
        compose.onNodeWithText("Whisper Small").assertIsDisplayed()
        compose.onNodeWithText("Qwen 0.5B").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("Download").assertCountEquals(2)
        compose.onNodeWithText("Fixture ASR (not a real model)").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Fixture — not a real model").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("The language model is not available yet.").assertDoesNotExist()
        compose.onNodeWithText("Downloads are not available yet.").assertDoesNotExist()
        compose.onNodeWithText("Transcription is not available yet.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
        compose.onNodeWithText("huggingface.co").assertDoesNotExist()
        compose.onAllNodes(switchRole()).assertCountEquals(0)
    }

    @Test
    fun whisperSmallDetailShowsTheFetchedFileWithoutAUrl() {
        compose.setContent {
            VoxLocalTheme {
                ModelDetailScreen(state = ShippingCatalog.modelDetailState())
            }
        }
        compose.onNodeWithText("Whisper Small").assertIsDisplayed()
        compose.onNodeWithText("Download").assertIsDisplayed()
        compose.onNodeWithText("269.8 MB").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Apache-2.0").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("multilingual").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Not measured.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Not a real model.").assertDoesNotExist()
        compose.onNodeWithText("Downloads are not available yet.").assertDoesNotExist()
        compose.onNodeWithText("huggingface.co").assertDoesNotExist()
    }

    @Test
    fun modelDetailDoesNotInventAModel() {
        compose.setContent {
            VoxLocalTheme {
                ModelDetailScreen(state = ModelDetailScreenState.Empty)
            }
        }
        compose.onNodeWithText("No model is selected.").assertIsDisplayed()
        compose.onNodeWithText("Downloads are not available yet.").assertIsDisplayed()
        compose.onNodeWithText("Transcription is not available yet.").assertIsDisplayed()
        compose.onAllNodesWithText("Not available yet.").assertCountEquals(4)
        compose.onNodeWithText("Download").assertDoesNotExist()
    }

    @Test
    fun historyIsEmptyAndDeleteStaysOff() {
        var deleted = false
        compose.setContent {
            VoxLocalTheme {
                HistoryScreen(state = HistoryScreenState.Empty, onDeleteAll = { deleted = true })
            }
        }
        compose.onNodeWithText("No transcripts yet.").assertIsDisplayed()
        compose.onNodeWithText("Delete all").assertIsNotEnabled()
        assertFalse(deleted)
    }

    @Test
    fun historyDeleteAsksBeforeItRuns() {
        var deleted = 0
        compose.setContent {
            VoxLocalTheme {
                HistoryScreen(
                    state = HistoryScreenState(entryCount = 1),
                    onDeleteAll = { deleted += 1 },
                )
            }
        }
        compose.onNodeWithText("Delete all").performClick()
        compose.onNodeWithText("Delete all transcripts?").assertIsDisplayed()
        compose.onNodeWithText("Keep").performClick()
        assertEquals(0, deleted)
        compose.onNodeWithText("Delete all").performClick()
        compose.onNodeWithText("Delete").performClick()
        assertEquals(1, deleted)
    }

    @Test
    fun navigationReachesEveryScreen() {
        val repository = FakeSettingsRepository()
        val factory = VoxLocalViewModelFactory(
            AppGraph(repository, FixtureCatalog, IdleDownloadCoordinator),
        )
        compose.setContent {
            VoxLocalTheme {
                AppNavHost(factory)
            }
        }
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Continue").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Continue").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Idle").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("No speech model").assertIsDisplayed()
        compose.onNodeWithText("Microphone").assertIsNotEnabled()

        compose.onNodeWithText("Models").performClick()
        compose.onNodeWithText("Fixture ASR (not a real model)").assertIsDisplayed()
        compose.onNodeWithText("Fixture — not a real model").assertIsDisplayed()
        compose.onNodeWithText("The language model is not available yet.").assertIsDisplayed()
        compose.onAllNodes(switchRole()).assertCountEquals(0)
        compose.onNodeWithText("example.invalid").assertDoesNotExist()
        compose.onNodeWithText("Model detail").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodesWithText("Not a real model.").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("32 bytes").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("fixture").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("en").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Not a real model.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("No model is selected.").assertDoesNotExist()
        compose.onNodeWithContentDescription("Back").performClick()
        compose.onNodeWithText("Fixture ASR (not a real model)").assertIsDisplayed()

        compose.onNodeWithText("History").performClick()
        compose.onNodeWithText("No transcripts yet.").assertIsDisplayed()
        compose.onNodeWithText("Delete all").assertIsNotEnabled()

        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Voice AI. Completely on-device.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Speech engine is not loaded.").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("60 seconds").performScrollTo().assertIsDisplayed()
        compose.onAllNodes(switchRole()).assertCountEquals(1)
        compose.onNodeWithText("Add a trailing space").performScrollTo().performClick()
        compose.waitUntil(timeoutMillis = 5_000) { repository.current().trailingSpace }

        compose.onNodeWithText("Home").performClick()
        compose.onNodeWithText("Idle").assertIsDisplayed()
        compose.onNodeWithText("Transcribe").assertDoesNotExist()
        compose.onNodeWithText("Download").assertDoesNotExist()
    }
}

private fun switchRole(): SemanticsMatcher =
    SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)

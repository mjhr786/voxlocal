package app.voxlocal.speech

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Constraints
import app.voxlocal.domain.session.DictationState
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** SDK 35 matches robolectric.properties. SDK 36+ needs JDK 21, and Actions uses JDK 17. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class, qualifiers = "w480dp-h800dp")
class VoiceImePanelTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun stripKeepsAHeightWhenTheKeyboardGivesItNone() {
        val measured = AtomicInteger(0)
        compose.setContent {
            MaterialTheme {
                Layout(
                    content = {
                        VoiceImePanel(
                            state = DictationState.Idle,
                            onStart = {},
                            onStop = {},
                            onCancel = {},
                            onCopy = {},
                        )
                    },
                ) { measurables, constraints ->
                    val placeable = measurables.first().measure(
                        constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity),
                    )
                    measured.set(placeable.height)
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                }
            }
        }
        compose.onNodeWithText("Microphone").assertIsDisplayed()
        compose.onNodeWithText("Idle").assertIsDisplayed()
        val height = measured.get()
        val minPx = with(compose.density) { VoiceImeStripMinHeight.roundToPx() }
        val maxPx = with(compose.density) { VoiceImeStripMaxHeight.roundToPx() }
        assertTrue("strip height was $height", height in minPx..maxPx)
    }
}

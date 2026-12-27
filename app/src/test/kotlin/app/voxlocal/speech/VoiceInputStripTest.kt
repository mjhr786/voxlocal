package app.voxlocal.speech

import android.app.Application
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class VoiceInputStripTest {
    @Test
    fun unboundedMeasureKeepsAVisibleFloor() {
        val context = RuntimeEnvironment.getApplication()
        val strip = voiceInputStrip(context, View(context))
        strip.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        val floor = (VoiceImeStripMinHeight.value * context.resources.displayMetrics.density).toInt()
        assertTrue(strip.measuredHeight >= floor)
        assertTrue(strip.getChildAt(0).layoutParams.height == FrameLayout.LayoutParams.WRAP_CONTENT)
    }

    @Test
    fun theKeyboardWindowKeepsTheStripHeight() {
        assertEquals(240, voiceStripWindowHeightPx(1f))
        assertEquals(600, voiceStripWindowHeightPx(2.5f))
        assertEquals(0, voiceStripInsetTop(decorHeight = 600, stripHeight = 600))
        assertEquals(1400, voiceStripInsetTop(decorHeight = 2000, stripHeight = 600))
        assertEquals(0, voiceStripInsetTop(decorHeight = 0, stripHeight = 600))
    }

    @Test
    fun aHiddenTextFieldAsksForTheStripOnce() {
        assertTrue(shouldShowVoiceStrip(EditorInfo.TYPE_CLASS_TEXT, inputViewAlreadyShown = false))
        assertFalse(shouldShowVoiceStrip(EditorInfo.TYPE_CLASS_TEXT, inputViewAlreadyShown = true))
        assertFalse(shouldShowVoiceStrip(EditorInfo.TYPE_NULL, inputViewAlreadyShown = false))
    }
}

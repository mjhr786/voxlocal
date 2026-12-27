package app.voxlocal.domain.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleGateTest {
    private val notes = FocusedField(editable = true, password = false, ownApp = false)
    private val password = FocusedField(editable = true, password = true, ownApp = false)
    private val own = FocusedField(editable = true, password = false, ownApp = true)

    @Test
    fun anEditableFieldInAnotherAppCanShowAndReceiveText() {
        assertTrue(bubbleMayInsert(notes))
        assertTrue(bubbleMayShow(notes, sessionLive = false, keyguardLocked = false))
    }

    @Test
    fun aPasswordFieldStaysClosedUntilASessionNeedsTheStopControl() {
        assertFalse(bubbleMayInsert(password))
        assertFalse(bubbleMayShow(password, sessionLive = false, keyguardLocked = false))
        assertTrue(bubbleMayShow(password, sessionLive = true, keyguardLocked = false))
    }

    @Test
    fun thisAppAndALockedScreenDoNotShowAnIdleButton() {
        assertFalse(bubbleMayInsert(own))
        assertFalse(bubbleMayShow(own, sessionLive = false, keyguardLocked = false))
        assertFalse(bubbleMayShow(notes, sessionLive = false, keyguardLocked = true))
        assertFalse(bubbleMayShow(null, sessionLive = false, keyguardLocked = false))
        assertTrue(bubbleMayShow(null, sessionLive = true, keyguardLocked = true))
    }

    @Test
    fun recordingCanStopAndAFinishedSessionReturnsToTheIdleButton() {
        assertEquals(
            BubbleChrome(recording = true, canStop = true, canCancel = true),
            chromeFor(HomePhase.Recording),
        )
        assertEquals(
            BubbleChrome(recording = true, canStop = false, canCancel = true),
            chromeFor(HomePhase.Transcribing),
        )
        assertEquals(
            BubbleChrome(recording = false, canStop = false, canCancel = false),
            chromeFor(HomePhase.Completed),
        )
    }
}

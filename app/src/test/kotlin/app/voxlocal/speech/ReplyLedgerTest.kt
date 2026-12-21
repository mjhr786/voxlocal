package app.voxlocal.speech

import android.speech.SpeechRecognizer
import app.voxlocal.domain.session.FailReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReplyLedgerTest {
    @Test
    fun readyAndResultsHappenOnce() {
        val ledger = ReplyLedger()
        ledger.open("s")
        assertTrue(ledger.ready("s"))
        assertFalse(ledger.ready("s"))
        assertTrue(ledger.beginTerminal("s"))
        ledger.markDelivered("s")
        assertTrue(ledger.delivered("s"))
        assertFalse(ledger.beginTerminal("s"))
    }

    @Test
    fun aSuppressedSessionSendsNothing() {
        val ledger = ReplyLedger()
        ledger.open("s")
        ledger.suppress("s")
        assertFalse(ledger.ready("s"))
        assertFalse(ledger.beginTerminal("s"))
        assertFalse(ledger.delivered("s"))
    }

    @Test
    fun anUnknownSessionSendsNothing() {
        val ledger = ReplyLedger()
        assertFalse(ledger.ready("missing"))
        assertFalse(ledger.beginTerminal("missing"))
    }

    @Test
    fun aMicThatOpensBeforeTheCallbackIsReadyOnce() {
        val ledger = ReplyLedger()
        assertFalse(ledger.onMic("s"))
        assertTrue(ledger.prepareCallback("s"))
        assertFalse(ledger.ready("s"))
        assertFalse(ledger.onMic("s"))
    }

    @Test
    fun aCancelBeforeTheCallbackSendsNothing() {
        val ledger = ReplyLedger()
        ledger.suppress("s")
        assertFalse(ledger.onMic("s"))
        assertFalse(ledger.prepareCallback("s"))
        assertFalse(ledger.ready("s"))
        assertFalse(ledger.beginTerminal("s"))
    }

    @Test
    fun localFailuresDoNotUseNetworkCodes() {
        assertEquals(SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS, recognitionError(FailReason.NoPermission))
        assertEquals(SpeechRecognizer.ERROR_RECOGNIZER_BUSY, recognitionError(FailReason.Busy))
        assertEquals(SpeechRecognizer.ERROR_SPEECH_TIMEOUT, recognitionError(FailReason.NoSpeech))
        assertEquals(SpeechRecognizer.ERROR_NO_MATCH, recognitionError(FailReason.Empty))
        assertEquals(SpeechRecognizer.ERROR_AUDIO, recognitionError(FailReason.AudioInit))
        assertEquals(SpeechRecognizer.ERROR_AUDIO, recognitionError(FailReason.AudioOverrun))
        assertEquals(SpeechRecognizer.ERROR_AUDIO, recognitionError(FailReason.Interrupted))
        assertEquals(SpeechRecognizer.ERROR_CLIENT, recognitionError(FailReason.Engine))
        assertEquals(SpeechRecognizer.ERROR_CLIENT, recognitionError(FailReason.NotLoaded))
        assertEquals(SpeechRecognizer.ERROR_CLIENT, recognitionError(FailReason.SecretField))
        val network = setOf(SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER)
        FailReason.entries.forEach { reason ->
            assertFalse(network.contains(recognitionError(reason)))
        }
    }
}

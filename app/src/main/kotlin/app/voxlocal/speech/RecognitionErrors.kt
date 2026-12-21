package app.voxlocal.speech

import android.speech.SpeechRecognizer
import app.voxlocal.domain.session.FailReason

/** Local failures stay local. A keyboard must not be told to check a connection. */
internal fun recognitionError(reason: FailReason): Int = when (reason) {
    FailReason.NoPermission -> SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
    FailReason.Busy -> SpeechRecognizer.ERROR_RECOGNIZER_BUSY
    FailReason.NoSpeech -> SpeechRecognizer.ERROR_SPEECH_TIMEOUT
    FailReason.Empty -> SpeechRecognizer.ERROR_NO_MATCH
    FailReason.Interrupted,
    FailReason.AudioInit,
    FailReason.AudioOverrun,
    -> SpeechRecognizer.ERROR_AUDIO
    FailReason.SecretField,
    FailReason.NotLoaded,
    FailReason.Engine,
    -> SpeechRecognizer.ERROR_CLIENT
}

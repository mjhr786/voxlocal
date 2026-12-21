package app.voxlocal.speech

import android.text.InputType
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class InputSensitivityTest {
    @Test
    fun passwordVariationsAreSecret() {
        assertTrue(secret(InputType.TYPE_CLASS_TEXT, InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertTrue(secret(InputType.TYPE_CLASS_TEXT, InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD))
        assertTrue(secret(InputType.TYPE_CLASS_TEXT, InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
        assertTrue(
            InputSensitivity.isSecret(
                InputType.TYPE_CLASS_TEXT or
                    InputType.TYPE_TEXT_VARIATION_PASSWORD or
                    InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,
            ),
        )
        assertTrue(secret(InputType.TYPE_CLASS_NUMBER, InputType.TYPE_NUMBER_VARIATION_PASSWORD))
    }

    @Test
    fun plainTextIsNotSecret() {
        assertFalse(secret(InputType.TYPE_CLASS_TEXT, InputType.TYPE_TEXT_VARIATION_NORMAL))
        assertFalse(secret(InputType.TYPE_CLASS_TEXT, InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertFalse(secret(InputType.TYPE_CLASS_NUMBER, InputType.TYPE_NUMBER_VARIATION_NORMAL))
        assertFalse(InputSensitivity.isSecret(InputType.TYPE_NULL))
    }

    private fun secret(clazz: Int, variation: Int): Boolean = InputSensitivity.isSecret(clazz or variation)
}

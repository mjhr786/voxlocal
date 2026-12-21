package app.voxlocal.speech

import android.text.InputType

/**
 * Password detection uses the class and variation masks.
 * A raw equality check would miss flags that sit in other bits.
 */
object InputSensitivity {
    fun isSecret(inputType: Int): Boolean {
        val clazz = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val textSecret = clazz == InputType.TYPE_CLASS_TEXT && variation in TEXT_SECRETS
        val numberSecret = clazz == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        return textSecret || numberSecret
    }

    private val TEXT_SECRETS = intArrayOf(
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
    )
}

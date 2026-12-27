package app.voxlocal.domain.text

import org.junit.Assert.assertEquals
import org.junit.Test

class FieldSpliceTest {
    @Test
    fun anEmptyFieldReceivesTheText() {
        assertEquals("hello", spliceAtSelection("", -1, -1, "hello"))
        assertEquals("hello", spliceAtSelection("", 0, 0, "hello"))
    }

    @Test
    fun aCursorInsertsAndASelectionIsReplaced() {
        assertEquals("abXcd", spliceAtSelection("abcd", 2, 2, "X"))
        assertEquals("aXcd", spliceAtSelection("abcd", 1, 2, "X"))
    }

    @Test
    fun aRangePastTheEndAppendsAndAnEmptyInsertionChangesNothing() {
        assertEquals("abcdhello", spliceAtSelection("abcd", 99, 120, "hello"))
        assertEquals("ab", spliceAtSelection("ab", 0, 0, ""))
    }
}

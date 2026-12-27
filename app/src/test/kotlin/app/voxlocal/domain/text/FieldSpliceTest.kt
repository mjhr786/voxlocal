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

    @Test
    fun anEmptyFieldDropsItsHintBeforeTheRecordingIsAdded() {
        val search = textWithoutHint("Ask anything", "Ask anything", showingHint = true)
        assertEquals("hello", spliceAtSelection(search, -1, -1, "hello"))
        val message = textWithoutHint("Message", "Message", showingHint = false)
        assertEquals("hello", spliceAtSelection(message, -1, -1, "hello"))
        assertEquals("", textWithoutHint("Ask anything", null, showingHint = true))
    }

    @Test
    fun realTextStaysWhenItIsNotTheHint() {
        assertEquals("hello", textWithoutHint("hello", "Message", showingHint = false))
        assertEquals(
            "Ask anything today",
            textWithoutHint("Ask anything today", "Ask anything", showingHint = false),
        )
    }
}

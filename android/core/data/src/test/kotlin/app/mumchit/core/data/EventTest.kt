package app.mumchit.core.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EventTest {
    @Test
    fun keepsOnlyListedProps() {
        assertEquals("""{"count":2}""", Event.APP_ADD.clean(mapOf("count" to 2, "pkg" to "x", "label" to "y")).toString())
    }

    @Test
    fun packageNamesAndWrittenTextNeverGetIn() {
        for (v in listOf("com.instagram.android", "오늘은 쉬자", "take a rest", "", "a".repeat(81))) {
            assertEquals("""{"key":"k"}""", Event.SETTING_CHANGE.clean(mapOf("key" to "k", "value" to v)).toString())
        }
    }

    @Test
    fun missingValuesAreLeftOut() {
        assertEquals("""{"method":"TYPING","outcome":"LEFT"}""",
            Event.INTERVENTION_RESULT.clean(mapOf("method" to "TYPING", "outcome" to "LEFT", "minutes" to null)).toString())
    }

    @Test
    fun onlyPauseScreenEventsNeedConsent() {
        assertEquals(listOf("intervention_shown", "intervention_step", "intervention_result", "time_up_result", "limited_open"), Event.pauseKeys)
        assertTrue(Event.INTERVENTION_SHOWN.background)
        assertFalse(Event.SCREEN_VIEW.background)
        assertFalse(Event.DAILY_STATE.pause)
    }

    @Test
    fun keysAreUnique() = assertEquals(Event.entries.size, Event.entries.map { it.key }.toSet().size)
}

package com.ivor.ivormusic.data.stream

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BotCheckVerdictTest {
    private val start = 1_000_000L
    private val minute = 60_000L

    @After fun clear() = BotCheckVerdict.reset()

    /** Someone who keeps pressing Retry must not stay on the refused token. */
    @Test fun refusalsDuringTheHoldDoNotExtendIt() {
        BotCheckVerdict.note("a", start)
        BotCheckVerdict.note("a", start + minute)
        BotCheckVerdict.note("b", start + 2 * minute)

        assertTrue(BotCheckVerdict.isActive(start + 3 * minute - 1))
        assertFalse(BotCheckVerdict.isActive(start + 3 * minute))
    }

    @Test fun aRefusalAfterTheHoldStartsANewOne() {
        BotCheckVerdict.note("a", start)
        BotCheckVerdict.note("a", start + 4 * minute)

        assertTrue(BotCheckVerdict.isActive(start + 6 * minute))
    }
}

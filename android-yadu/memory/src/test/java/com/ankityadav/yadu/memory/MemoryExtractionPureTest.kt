package com.ankityadav.yadu.memory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryExtractionPureTest {

    @Test
    fun ephemeralTurnsAreIgnored() {
        val out = MemoryExtractionPure.analyzeTurn("Hello", emptyList())
        assertTrue(out.ignoredEphemeral)
        assertTrue(out.autoSaved.isEmpty())
    }

    @Test
    fun conflictAndSensitiveDetailsRequireApproval() {
        val first = MemoryExtractionPure.analyzeTurn("My name is Ankit", emptyList()).autoSaved
        assertEquals(1, first.size)

        val conflict = MemoryExtractionPure.analyzeTurn("My name is Vikram", first)
        assertTrue(conflict.autoSaved.isEmpty())
        assertEquals(1, conflict.pending.size)

        val sensitive = MemoryExtractionPure.analyzeTurn("Remember that my bank PIN is 1234", emptyList())
        assertTrue(sensitive.autoSaved.isEmpty())
        assertTrue(sensitive.pending.first().sensitive)
    }
}

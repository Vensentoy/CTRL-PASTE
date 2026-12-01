package com.revyu.app.widget.hub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HubPageTest {

    @Test
    fun pageOrderIsStable() {
        assertEquals(
            listOf(HubPage.HOME, HubPage.FLASHCARD, HubPage.QUIZ, HubPage.QNA, HubPage.EXAM),
            HubPage.values().toList()
        )
    }

    @Test
    fun fromIndexRoundTrips() {
        HubPage.values().forEach { assertEquals(it, HubPage.fromIndex(it.ordinal)) }
    }

    @Test
    fun fromIndexFallsBackToHomeWhenOutOfRange() {
        assertEquals(HubPage.HOME, HubPage.fromIndex(-1))
        assertEquals(HubPage.HOME, HubPage.fromIndex(99))
    }

    @Test
    fun onlyHomeHasNoSessionAndPrefixesAreUnique() {
        assertNull(HubPage.HOME.sessionPrefix)
        val prefixes = HubPage.values().mapNotNull { it.sessionPrefix }
        assertEquals(4, prefixes.size)
        assertEquals(prefixes.size, prefixes.toSet().size)
        assertTrue(prefixes.all { it.startsWith("hub_") })
    }
}
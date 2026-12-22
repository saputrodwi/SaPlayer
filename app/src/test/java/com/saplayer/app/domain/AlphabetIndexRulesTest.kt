package com.saplayer.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class AlphabetIndexRulesTest {

    @Test
    fun letterFor_foldsAccentsAndGroupsNonLatin() {
        assertEquals("A", AlphabetIndexRules.letterFor("  Ayu"))
        assertEquals("E", AlphabetIndexRules.letterFor("Éclair"))
        assertEquals("N", AlphabetIndexRules.letterFor("Ñandú"))
        assertEquals(AlphabetIndexRules.OTHER, AlphabetIndexRules.letterFor("123"))
        assertEquals(AlphabetIndexRules.OTHER, AlphabetIndexRules.letterFor(""))
        assertEquals(AlphabetIndexRules.OTHER, AlphabetIndexRules.letterFor(null))
        assertEquals(AlphabetIndexRules.OTHER, AlphabetIndexRules.letterFor("東京"))
    }

    @Test
    fun build_ordersAZThenSymbolWithFirstItemIndex() {
        val labels = listOf("Night", "Ayu", "123 Intro", "Apple", "#Tag", "Band")
        val sections = AlphabetIndexRules.build(labels)

        assertEquals(listOf("A", "B", "N", "#"), sections.map { it.letter })
        assertEquals(1, sections.first { it.letter == "A" }.itemIndex)
        assertEquals(5, sections.first { it.letter == "B" }.itemIndex)
        assertEquals(0, sections.first { it.letter == "N" }.itemIndex)
        assertEquals(2, sections.first { it.letter == "#" }.itemIndex)
    }

    @Test
    fun build_returnsEmptyForEmptyList() {
        assertEquals(emptyList<AlphabetSection>(), AlphabetIndexRules.build(emptyList()))
    }
}

package com.example.slimflow

import org.junit.Assert.assertEquals
import org.junit.Test

class ListFormatterTest {

    @Test
    fun wordsBecomeBullets() {
        assertEquals("- Butter\n- Milk\n- Eggs", ListFormatter.format("butter milk eggs", true))
    }

    @Test
    fun commasAndAndAreSeparators() {
        assertEquals("- Butter\n- Milk\n- Eggs", ListFormatter.format("butter, milk and eggs", true))
    }

    @Test
    fun dutchListWithFillers() {
        assertEquals("- Boter\n- Melk\n- Eieren", ListFormatter.format("uh boter, uhm melk en eieren", true))
    }

    @Test
    fun fillersAreRemovedFromItems() {
        assertEquals("- Butter\n- Milk", ListFormatter.format("uh butter, like milk, you know", true))
    }

    @Test
    fun rawModeKeepsFillers() {
        assertEquals("- Uh butter\n- Milk", ListFormatter.format("uh butter, milk", false))
    }

    @Test
    fun multiWordItemsWithCommasStayTogether() {
        assertEquals("- Peanut butter\n- Milk", ListFormatter.format("peanut butter, milk", true))
    }

    @Test
    fun blankInputGivesBlank() {
        assertEquals("", ListFormatter.format("   ", true))
        assertEquals("", ListFormatter.format("uh uhm", true))
    }

    @Test
    fun fillerFilterRemovesSpokenFillers() {
        assertEquals("butter milk", FillerFilter.remove("uh butter uhm milk"))
        assertEquals("I want milk", FillerFilter.remove("I like, you know, sort of want milk"))
        assertEquals("boter", FillerFilter.remove("zeg maar nou boter"))
    }
}

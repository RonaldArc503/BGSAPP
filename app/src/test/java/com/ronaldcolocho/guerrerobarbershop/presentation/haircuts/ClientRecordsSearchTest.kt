package com.ronaldcolocho.guerrerobarbershop.presentation.haircuts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClientRecordsSearchTest {
    @Test
    fun matchesNamesRegardlessOfCaseAndAccents() {
        assertEquals("maria nunez", "María Núñez".searchableName())
        assertTrue("José Hernández".searchableName().contains("HERNANDEZ".searchableName()))
    }
}

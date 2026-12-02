package pt.familia.connect.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Regras puras da interface simplificada (sem Android). */
class RegrasTest {

    @Test
    fun `mesmo número com e sem indicativo`() {
        assertTrue(MissedCalls.samePhone("+351 912 345 018", "912345018"))
        assertTrue(MissedCalls.samePhone("00351912345018", "+351912345018"))
        assertTrue(MissedCalls.samePhone("912-345-018", "912 345 018"))
    }

    @Test
    fun `números diferentes não se confundem`() {
        assertFalse(MissedCalls.samePhone("912345018", "912345019"))
        assertFalse(MissedCalls.samePhone(null, "912345018"))
        assertFalse(MissedCalls.samePhone("", "912345018"))
    }

    @Test
    fun `números curtos comparam-se por inteiro`() {
        assertTrue(MissedCalls.samePhone("112", "112"))
        assertFalse(MissedCalls.samePhone("112", "8112"))
    }

    @Test
    fun `iniciais do nome`() {
        assertEquals("AS", initialsOf("Ana Silva"))
        assertEquals("JP", initialsOf("João Maria Pereira"))
        assertEquals("AN", initialsOf("ana"))
        assertEquals("MS", initialsOf("Maria-Sousa"))
        assertEquals("AS", initialsOf("Ana (1) Silva"))
    }

    @Test
    fun `contacto sem letras mostra ícone de pessoa`() {
        assertEquals("👤", initialsOf("+351 912 345 018"))
        assertEquals("👤", initialsOf(""))
    }
}

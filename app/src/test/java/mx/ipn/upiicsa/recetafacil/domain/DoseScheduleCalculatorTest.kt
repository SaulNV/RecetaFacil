package mx.ipn.upiicsa.recetafacil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DoseScheduleCalculatorTest {

    private val start = LocalDateTime.of(2026, 12, 1, 8, 0)

    @Test
    fun cada8HorasPor5Dias_generaQuinceTomas() {
        val doses = DoseScheduleCalculator.calculate(start, everyHours = 8, durationDays = 5)
        assertEquals(15, doses.size)
        assertEquals(start, doses.first())
        assertEquals(LocalDateTime.of(2026, 12, 6, 0, 0), doses.last())
    }

    @Test
    fun cada24HorasPor7Dias_generaSieteTomas() {
        val doses = DoseScheduleCalculator.calculate(start, everyHours = 24, durationDays = 7)
        assertEquals(7, doses.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun frecuenciaCero_lanzaExcepcion() {
        DoseScheduleCalculator.calculate(start, everyHours = 0, durationDays = 5)
    }

    @Test
    fun horaYaPasada_iniciaManana() {
        val now = LocalDateTime.of(2026, 12, 1, 17, 0)
        val first = DoseScheduleCalculator.firstDoseAt(now, hour = 8, minute = 0)
        assertEquals(LocalDateTime.of(2026, 12, 2, 8, 0), first)
    }

    @Test
    fun horaFutura_iniciaHoy() {
        val now = LocalDateTime.of(2026, 12, 1, 17, 0)
        val first = DoseScheduleCalculator.firstDoseAt(now, hour = 20, minute = 0)
        assertEquals(LocalDateTime.of(2026, 12, 1, 20, 0), first)
    }

    @Test
    fun validador_bloqueaCamposVaciosYFueraDeRango() {
        val errors = MedicationValidator.validate(
            MedicationForm(name = "", everyHours = "abc", durationDays = "400")
        )
        assertEquals("Campo obligatorio", errors[FormField.NAME])
        assertEquals("Escribe solo números", errors[FormField.EVERY_HOURS])
        assertEquals("Debe estar entre 1 y 365 días", errors[FormField.DURATION_DAYS])
    }

    @Test
    fun validador_aceptaFormularioCorrecto() {
        val errors = MedicationValidator.validate(
            MedicationForm(name = "Paracetamol", everyHours = "8", durationDays = "5")
        )
        assertTrue(errors.isEmpty())
    }

    @Test
    fun adherencia() {
        assertEquals(75, AdherenceCalculator.percent(taken = 3, skipped = 1, missed = 0))
        assertNull(AdherenceCalculator.percent(0, 0, 0))
    }
}

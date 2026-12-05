package mx.ipn.upiicsa.recetafacil.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrescriptionParserTest {

    @Test
    fun lineaUnica_extraeTodosLosCampos() {
        val meds = PrescriptionParser.parse("Paracetamol 500 mg, 1 tableta cada 8 horas por 5 días")
        assertEquals(1, meds.size)
        val m = meds[0]
        assertEquals("Paracetamol", m.name)
        assertEquals("500 mg", m.strength)
        assertEquals("1 tableta", m.doseText)
        assertEquals(8, m.everyHours)
        assertEquals(5, m.durationDays)
        assertTrue(m.isComplete)
    }

    @Test
    fun recetaCompleta_ignoraEncabezadoYSeparaMedicamentos() {
        val text = """
            Dr. Juan Pérez López
            Cédula Profesional 1234567
            Paciente: María García   Edad: 72 años
            Peso 70 kg  TA 120/80 mmHg
            1. AMOXICILINA cápsulas 500mg
            Tomar 1 cápsula c/8 hrs por 7 días
            2. Ibuprofeno 400 mg
            una tableta cada 12 horas durante 3 dias
            3. Omeprazol 20 mg 1 cápsula diaria por 2 semanas
        """.trimIndent()

        val meds = PrescriptionParser.parse(text)
        assertEquals(3, meds.size)

        assertEquals("Amoxicilina", meds[0].name)
        assertEquals("500 mg", meds[0].strength)
        assertEquals("1 cápsula", meds[0].doseText)
        assertEquals(8, meds[0].everyHours)
        assertEquals(7, meds[0].durationDays)

        assertEquals("Ibuprofeno", meds[1].name)
        assertEquals("1 tableta", meds[1].doseText)
        assertEquals(12, meds[1].everyHours)
        assertEquals(3, meds[1].durationDays)

        assertEquals("Omeprazol", meds[2].name)
        assertEquals(24, meds[2].everyHours)
        assertEquals(14, meds[2].durationDays)
    }

    @Test
    fun jarabe_conConcentracionCompuesta_noConfundeLaDosisConOtroMedicamento() {
        val text = """
            Ambroxol jarabe 15 mg/5 ml
            tomar 5 ml cada 8 horas por 5 días
        """.trimIndent()
        val meds = PrescriptionParser.parse(text)
        assertEquals(1, meds.size)
        assertEquals("Ambroxol", meds[0].name)
        assertEquals("15 mg/5 ml", meds[0].strength)
        assertEquals("5 ml", meds[0].doseText)
        assertEquals(8, meds[0].everyHours)
    }

    @Test
    fun vecesAlDia_seConvierteAHoras() {
        assertEquals(8, PrescriptionParser.parseEveryHours("1 tableta 3 veces al día"))
        assertEquals(12, PrescriptionParser.parseEveryHours("dos veces al dia"))
    }

    @Test
    fun duracionEnSemanasYMeses() {
        assertEquals(14, PrescriptionParser.parseDurationDays("por 2 semanas"))
        assertEquals(30, PrescriptionParser.parseDurationDays("durante un mes"))
    }

    @Test
    fun camposNoLegibles_quedanNulosParaRevision() {
        val meds = PrescriptionParser.parse("Loratadina 10 mg tomar según indicación")
        assertEquals(1, meds.size)
        assertNull(meds[0].everyHours)
        assertNull(meds[0].durationDays)
        assertTrue(!meds[0].isComplete)
    }

    @Test
    fun textoSinMedicamentos_regresaListaVacia() {
        assertTrue(PrescriptionParser.parse("Hospital General\nConsultorio 5").isEmpty())
        assertTrue(PrescriptionParser.parse("").isEmpty())
    }
}

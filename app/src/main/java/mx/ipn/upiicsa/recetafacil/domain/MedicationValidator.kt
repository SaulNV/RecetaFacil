package mx.ipn.upiicsa.recetafacil.domain

import kotlin.math.roundToInt

/** Medicamento tal como está en el formulario de revisión (todo texto). */
data class MedicationForm(
    val name: String = "",
    val strength: String = "",
    val doseText: String = "",
    val everyHours: String = "",
    val durationDays: String = "",
    val instructions: String = "",
) {
    companion object {
        fun from(p: ParsedMedication) = MedicationForm(
            name = p.name,
            strength = p.strength.orEmpty(),
            doseText = p.doseText.orEmpty(),
            everyHours = p.everyHours?.toString().orEmpty(),
            durationDays = p.durationDays?.toString().orEmpty(),
            instructions = p.instructions,
        )
    }
}

enum class FormField { NAME, EVERY_HOURS, DURATION_DAYS }

/** Validación de entradas antes de insertar en Room (caso de prueba CP-01). */
object MedicationValidator {

    fun validate(form: MedicationForm): Map<FormField, String> {
        val errors = mutableMapOf<FormField, String>()
        if (form.name.isBlank()) errors[FormField.NAME] = "Campo obligatorio"

        val hours = form.everyHours.trim().toIntOrNull()
        when {
            form.everyHours.isBlank() -> errors[FormField.EVERY_HOURS] = "Campo obligatorio"
            hours == null -> errors[FormField.EVERY_HOURS] = "Escribe solo números"
            hours !in 1..72 -> errors[FormField.EVERY_HOURS] = "Debe estar entre 1 y 72 horas"
        }

        val days = form.durationDays.trim().toIntOrNull()
        when {
            form.durationDays.isBlank() -> errors[FormField.DURATION_DAYS] = "Campo obligatorio"
            days == null -> errors[FormField.DURATION_DAYS] = "Escribe solo números"
            days !in 1..365 -> errors[FormField.DURATION_DAYS] = "Debe estar entre 1 y 365 días"
        }
        return errors
    }
}

object AdherenceCalculator {
    /** Porcentaje de tomas confirmadas sobre las que ya vencieron. Null si aún no hay. */
    fun percent(taken: Int, skipped: Int, missed: Int): Int? {
        val total = taken + skipped + missed
        return if (total == 0) null else (taken * 100.0 / total).roundToInt()
    }
}

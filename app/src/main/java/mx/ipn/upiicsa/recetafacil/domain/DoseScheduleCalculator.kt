package mx.ipn.upiicsa.recetafacil.domain

import java.time.LocalDateTime

/**
 * Calcula los horarios de cada toma a partir de la frecuencia y la duración.
 * Kotlin puro: se prueba con JUnit sin emulador.
 */
object DoseScheduleCalculator {

    const val MAX_DOSES = 500

    /**
     * Ejemplo: inicio 08:00, cada 8 h, 5 días -> 15 tomas, la última el día 5 a las 00:00.
     * La fecha de fin es exclusiva: start + durationDays.
     */
    fun calculate(start: LocalDateTime, everyHours: Int, durationDays: Int): List<LocalDateTime> {
        require(everyHours in 1..72) { "La frecuencia debe estar entre 1 y 72 horas" }
        require(durationDays in 1..365) { "La duración debe estar entre 1 y 365 días" }
        val end = start.plusDays(durationDays.toLong())
        return generateSequence(start) { it.plusHours(everyHours.toLong()) }
            .takeWhile { it.isBefore(end) }
            .take(MAX_DOSES)
            .toList()
    }

    /** Fin del tratamiento (exclusivo). */
    fun endOf(start: LocalDateTime, durationDays: Int): LocalDateTime =
        start.plusDays(durationDays.toLong())

    /**
     * Primera toma a la hora elegida por el usuario. Si esa hora ya pasó hoy
     * (con 1 minuto de tolerancia), el tratamiento empieza mañana.
     */
    fun firstDoseAt(now: LocalDateTime, hour: Int, minute: Int): LocalDateTime {
        val today = now.toLocalDate().atTime(hour, minute)
        return if (today.isBefore(now.minusMinutes(1))) today.plusDays(1) else today
    }
}

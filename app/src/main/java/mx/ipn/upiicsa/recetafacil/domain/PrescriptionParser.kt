package mx.ipn.upiicsa.recetafacil.domain

/**
 * Resultado del análisis de un medicamento dentro del texto de la receta.
 * Los campos nulos son los que el OCR no pudo identificar: la pantalla de
 * revisión los marca para que el usuario los complete.
 */
data class ParsedMedication(
    val name: String,
    val strength: String? = null,
    val doseText: String? = null,
    val everyHours: Int? = null,
    val durationDays: Int? = null,
    val instructions: String = "",
) {
    val isComplete: Boolean
        get() = name.isNotBlank() && everyHours != null && durationDays != null
}

/**
 * Convierte el texto plano devuelto por ML Kit en una lista de medicamentos.
 *
 * Es Kotlin puro (sin dependencias de Android) para poder probarlo con JUnit
 * en la JVM. Estrategia:
 *  1. Una línea que contiene una concentración (500 mg, 5 ml, 1 g...) precedida
 *     de un nombre inicia un nuevo medicamento.
 *  2. Las líneas siguientes sin concentración son indicaciones de ese medicamento.
 *  3. Las líneas anteriores al primer medicamento (datos del médico, paciente)
 *     se ignoran.
 */
object PrescriptionParser {

    private val IC = setOf(RegexOption.IGNORE_CASE)

    // (?!\p{L}) evita que "g" coincida dentro de "gotas", etc. y funciona con acentos.
    private val STRENGTH = Regex(
        """(\d+(?:[.,]\d+)?)\s*(mg|mcg|µg|g|ml|ui|%)(?!\p{L})""", IC
    )
    private val STRENGTH_SUFFIX = Regex("""^\s*/\s*(\d+(?:[.,]\d+)?)\s*(ml)(?!\p{L})""", IC)
    private val LIST_MARKER = Regex("""^\s*(?:\d{1,2}\s*[.)\-]+|[-•*])\s*""")
    private val FREQ_HOURS = Regex(
        """(?:cada|c\s*/)\s*(\d{1,2})\s*(?:h|hr|hrs|horas?)(?!\p{L})""", IC
    )
    private val TIMES_PER_DAY = Regex(
        """(\d|una|dos|tres|cuatro)\s*(?:vez|veces)\s*(?:al|por|x)\s*d[ií]a""", IC
    )
    private val ONCE_DAILY = Regex("""(?:diari[oa]|cada\s+d[ií]a|c\s*/\s*24)""", IC)
    private val DURATION = Regex(
        """(?:por|durante|x)\s*(\d{1,3}|un|una|dos|tres|cuatro|cinco|seis|siete|ocho|diez|catorce|quince|treinta)\s*(d[ií]as?|semanas?|mes(?:es)?)(?!\p{L})""",
        IC
    )
    private val DOSE = Regex(
        """(\d+(?:[.,]\d+)?|1/2|½|una?|media|medio|dos|tres)\s*(tabletas?|tabs?\.?|c[aá]psulas?|caps?\.?|grageas?|comprimidos?|pastillas?|gotas|sobres?|cucharadas?|cucharaditas?|inhalaci[oó]n(?:es)?|disparos?|ml|parches?|[oó]vulos?|supositorios?)(?!\p{L})""",
        IC
    )
    private val FORM_WORDS = Regex(
        """(?<!\p{L})(tabletas?|c[aá]psulas?|grageas?|comprimidos?|suspensi[oó]n|soluci[oó]n|ung[uü]ento|crema|jarabe|gotas)(?!\p{L})""",
        IC
    )
    private val INSTRUCTION_WORDS = setOf(
        "tomar", "toma", "tome", "aplicar", "aplique", "administrar", "dar", "ingerir",
        "cada", "por", "durante", "oral", "una", "uno", "dosis", "cucharada", "tableta",
        "tabletas", "capsula", "cápsula", "gotas"
    )
    private val NUMBER_WORDS = mapOf(
        "un" to 1, "una" to 1, "uno" to 1, "dos" to 2, "tres" to 3, "cuatro" to 4,
        "cinco" to 5, "seis" to 6, "siete" to 7, "ocho" to 8, "diez" to 10,
        "catorce" to 14, "quince" to 15, "treinta" to 30
    )

    fun parse(rawText: String): List<ParsedMedication> {
        val blocks = mutableListOf<Block>()
        rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .forEach { line ->
                val header = detectHeader(line)
                if (header != null) {
                    blocks += header
                } else {
                    blocks.lastOrNull()?.rest?.add(line)
                }
            }
        return blocks.map { it.toParsed() }
    }

    /** Devuelve un bloque nuevo si la línea inicia un medicamento, o null si es una indicación. */
    private fun detectHeader(line: String): Block? {
        val strength = STRENGTH.find(line)
        val startsWithMarker = LIST_MARKER.find(line)?.range?.first == 0
        val block: Block = when {
            strength != null -> {
                var strengthText = "${strength.groupValues[1]} ${strength.groupValues[2].lowercase()}"
                var remainder = line.substring(strength.range.last + 1)
                STRENGTH_SUFFIX.find(remainder)?.let { s ->
                    strengthText += "/${s.groupValues[1]} ml"
                    remainder = remainder.substring(s.range.last + 1)
                }
                Block(cleanName(line.substring(0, strength.range.first)), strengthText, remainder)
            }
            startsWithMarker -> {
                // "2. Loratadina 1 tableta..." sin concentración: nombre hasta la primera dosis/frecuencia
                val cut = listOfNotNull(
                    DOSE.find(line)?.range?.first,
                    FREQ_HOURS.find(line)?.range?.first,
                    DURATION.find(line)?.range?.first,
                    TIMES_PER_DAY.find(line)?.range?.first,
                ).minOrNull() ?: line.length
                Block(cleanName(line.substring(0, cut)), null, line.substring(cut))
            }
            else -> return null
        }
        val hasRealWord = block.name.split(" ").any { word ->
            word.length >= 4 && word.lowercase() !in INSTRUCTION_WORDS && word.any { it.isLetter() }
        }
        return if (hasRealWord) block else null
    }

    private fun cleanName(prefix: String): String {
        val noMarker = prefix.replace(LIST_MARKER, "")
        val noForm = FORM_WORDS.replace(noMarker, " ")
        val candidate = (if (noForm.isBlank()) noMarker else noForm)
            .replace(Regex("""\s+"""), " ")
            .trim { it.isWhitespace() || it in ",.;:-()" }
        return candidate.split(" ").joinToString(" ") { word ->
            word.lowercase().replaceFirstChar { it.uppercase() }
        }
    }

    private class Block(val name: String, val strength: String?, val remainder: String) {
        val rest = mutableListOf<String>()

        fun toParsed(): ParsedMedication {
            val indications = (listOf(remainder) + rest).joinToString(" ")
                .replace(Regex("""\s+"""), " ")
                .trim { it.isWhitespace() || it in ",.;:-" }
            return ParsedMedication(
                name = name,
                strength = strength,
                doseText = DOSE.find(indications)?.let { normalizeDose(it) },
                everyHours = parseEveryHours(indications),
                durationDays = parseDurationDays(indications),
                instructions = indications,
            )
        }
    }

    private fun normalizeDose(m: MatchResult): String {
        val qty = m.groupValues[1].lowercase()
        val amount = when (qty) {
            "1/2", "½", "media", "medio" -> "1/2"
            else -> NUMBER_WORDS[qty]?.toString() ?: qty
        }
        return "$amount ${m.groupValues[2].lowercase()}"
    }

    internal fun parseEveryHours(text: String): Int? {
        FREQ_HOURS.find(text)?.let { return it.groupValues[1].toInt().takeIf { h -> h in 1..72 } }
        TIMES_PER_DAY.find(text)?.let {
            val n = it.groupValues[1].toIntOrNull() ?: NUMBER_WORDS[it.groupValues[1].lowercase()] ?: return null
            return if (n in 1..24) 24 / n else null
        }
        if (ONCE_DAILY.containsMatchIn(text)) return 24
        return null
    }

    internal fun parseDurationDays(text: String): Int? {
        val m = DURATION.find(text) ?: return null
        val n = m.groupValues[1].toIntOrNull() ?: NUMBER_WORDS[m.groupValues[1].lowercase()] ?: return null
        val unit = m.groupValues[2].lowercase()
        val days = when {
            unit.startsWith("semana") -> n * 7
            unit.startsWith("mes") -> n * 30
            else -> n
        }
        return days.takeIf { it in 1..365 }
    }
}

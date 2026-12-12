package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data

import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.toDuration

enum class VocabWritingAssist(val configValue: String) {
    StartDots("start_dots"),
    TraceStrokes("trace_strokes")
}

class VocabWritingAssistConfiguration private constructor(
    private val rules: List<Rule>
) {

    fun assistsFor(interval: Duration): Set<VocabWritingAssist> =
        rules.firstOrNull { it.matches(interval) }?.assists.orEmpty()

    private data class Rule(
        val comparison: Comparison,
        val threshold: Duration,
        val assists: Set<VocabWritingAssist>
    ) {
        fun matches(interval: Duration): Boolean = comparison.matches(interval, threshold)
    }

    private enum class Comparison {
        LessThan,
        LessThanOrEqual,
        GreaterThan,
        GreaterThanOrEqual,
        Equal;

        fun matches(interval: Duration, threshold: Duration): Boolean = when (this) {
            LessThan -> interval < threshold
            LessThanOrEqual -> interval <= threshold
            GreaterThan -> interval > threshold
            GreaterThanOrEqual -> interval >= threshold
            Equal -> interval == threshold
        }
    }

    companion object {
        private val comparisonPattern =
            Regex("""^(<=|>=|<|>|==|=)\s*(\d+(?:\.\d+)?)\s*([mhd])$""")

        fun parse(configText: String): VocabWritingAssistConfiguration {
            val rules = configText.lineSequence()
                .mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore('#').trim()
                    if (line.isEmpty()) return@mapIndexedNotNull null

                    val parts = line.split(':', limit = 2)
                    require(parts.size == 2) {
                        "Invalid vocab writing assist rule on line ${index + 1}: expected ':'"
                    }

                    val predicate = comparisonPattern.matchEntire(parts[0].trim())
                        ?: throw IllegalArgumentException(
                            "Invalid vocab writing assist predicate on line ${index + 1}"
                        )

                    val thresholdValue = predicate.groupValues[2].toDouble()
                    val thresholdUnit = when (predicate.groupValues[3]) {
                        "m" -> DurationUnit.MINUTES
                        "h" -> DurationUnit.HOURS
                        "d" -> DurationUnit.DAYS
                        else -> error("Unsupported duration unit")
                    }
                    val threshold = thresholdValue.toDuration(thresholdUnit)

                    val assistValues = parts[1].split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                    require(assistValues.isNotEmpty()) {
                        "Invalid vocab writing assist rule on line ${index + 1}: specify an assist or none"
                    }
                    require(assistValues.size == 1 || "none" !in assistValues) {
                        "'none' cannot be combined with other assists on line ${index + 1}"
                    }

                    val assists = assistValues.mapNotNull { value ->
                        VocabWritingAssist.entries.firstOrNull { it.configValue == value }
                            ?: if (value == "none") null
                            else throw IllegalArgumentException(
                                "Unknown vocab writing assist '$value' on line ${index + 1}"
                            )
                    }.toSet()

                    val comparison = when (predicate.groupValues[1]) {
                        "<" -> Comparison.LessThan
                        "<=" -> Comparison.LessThanOrEqual
                        ">" -> Comparison.GreaterThan
                        ">=" -> Comparison.GreaterThanOrEqual
                        "=", "==" -> Comparison.Equal
                        else -> error("Unsupported interval comparison")
                    }

                    Rule(comparison, threshold, assists)
                }
                .toList()

            return VocabWritingAssistConfiguration(rules)
        }
    }
}

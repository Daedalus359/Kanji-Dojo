package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data

import ua.syt0r.kanji.core.srs.fsrs.FsrsCardStatus
import kotlin.time.Duration
import kotlin.time.DurationUnit
import kotlin.time.toDuration

sealed interface VocabWritingAssist {
    data object StartDots : VocabWritingAssist
    data class TraceStrokes(val fraction: Double = 1.0) : VocabWritingAssist
    data class SliderTrace(val defaultFraction: Double) : VocabWritingAssist
}

class VocabWritingAssistConfiguration private constructor(
    private val rules: List<Rule>
) {

    fun assistsFor(
        interval: Duration,
        sessionRepeats: Int = 0,
        fsrsStatus: FsrsCardStatus = FsrsCardStatus.New,
        fsrsDifficulty: Double? = null
    ): Set<VocabWritingAssist> {
        val context = EvaluationContext(
            interval = interval,
            sessionRepeats = sessionRepeats,
            fsrsStatus = fsrsStatus,
            fsrsDifficulty = fsrsDifficulty
        )
        return rules.firstOrNull { it.matches(context) }?.assists.orEmpty()
    }

    private data class EvaluationContext(
        val interval: Duration,
        val sessionRepeats: Int,
        val fsrsStatus: FsrsCardStatus,
        val fsrsDifficulty: Double?
    )

    private data class Rule(
        val predicate: Predicate,
        val assists: Set<VocabWritingAssist>
    ) {
        fun matches(context: EvaluationContext): Boolean = predicate.matches(context)
    }

    private sealed interface Predicate {
        fun matches(context: EvaluationContext): Boolean
    }

    private data class AndPredicate(
        val left: Predicate,
        val right: Predicate
    ) : Predicate {
        override fun matches(context: EvaluationContext) =
            left.matches(context) && right.matches(context)
    }

    private data class OrPredicate(
        val left: Predicate,
        val right: Predicate
    ) : Predicate {
        override fun matches(context: EvaluationContext) =
            left.matches(context) || right.matches(context)
    }

    private data class DurationPredicate(
        val comparison: Comparison,
        val threshold: Duration
    ) : Predicate {
        override fun matches(context: EvaluationContext) =
            comparison.matches(context.interval, threshold)
    }

    private data class RepeatCountPredicate(
        val comparison: Comparison,
        val threshold: Int
    ) : Predicate {
        override fun matches(context: EvaluationContext) =
            comparison.matches(context.sessionRepeats, threshold)
    }

    private data class DifficultyPredicate(
        val comparison: Comparison,
        val threshold: Double
    ) : Predicate {
        override fun matches(context: EvaluationContext) =
            context.fsrsDifficulty?.let { comparison.matches(it, threshold) } ?: false
    }

    private data class StatusPredicate(
        val status: FsrsCardStatus
    ) : Predicate {
        override fun matches(context: EvaluationContext) = context.fsrsStatus == status
    }

    private enum class Comparison {
        LessThan,
        LessThanOrEqual,
        GreaterThan,
        GreaterThanOrEqual,
        Equal;

        fun matches(value: Duration, threshold: Duration): Boolean = when (this) {
            LessThan -> value < threshold
            LessThanOrEqual -> value <= threshold
            GreaterThan -> value > threshold
            GreaterThanOrEqual -> value >= threshold
            Equal -> value == threshold
        }

        fun matches(value: Int, threshold: Int): Boolean = when (this) {
            LessThan -> value < threshold
            LessThanOrEqual -> value <= threshold
            GreaterThan -> value > threshold
            GreaterThanOrEqual -> value >= threshold
            Equal -> value == threshold
        }

        fun matches(value: Double, threshold: Double): Boolean = when (this) {
            LessThan -> value < threshold
            LessThanOrEqual -> value <= threshold
            GreaterThan -> value > threshold
            GreaterThanOrEqual -> value >= threshold
            Equal -> value == threshold
        }

        companion object {
            fun parse(value: String, lineNumber: Int): Comparison = when (value) {
                "<" -> LessThan
                "<=" -> LessThanOrEqual
                ">" -> GreaterThan
                ">=" -> GreaterThanOrEqual
                "=", "==" -> Equal
                else -> VocabWritingAssistConfiguration.invalid(
                    lineNumber,
                    "unsupported comparison '$value'"
                )
            }
        }
    }

    private class PredicateParser(
        expression: String,
        private val lineNumber: Int
    ) {

        private val tokens = VocabWritingAssistConfiguration.tokenize(expression, lineNumber)
        private var position = 0

        fun parse(): Predicate {
            val predicate = parseOr()
            if (position != tokens.size) {
                VocabWritingAssistConfiguration.invalid(
                    lineNumber,
                    "unexpected token '${tokens[position]}'"
                )
            }
            return predicate
        }

        private fun parseOr(): Predicate {
            var predicate = parseAnd()
            while (consume("OR")) {
                predicate = OrPredicate(predicate, parseAnd())
            }
            return predicate
        }

        private fun parseAnd(): Predicate {
            var predicate = parsePrimary()
            while (consume("AND")) {
                predicate = AndPredicate(predicate, parsePrimary())
            }
            return predicate
        }

        private fun parsePrimary(): Predicate {
            if (consume("(")) {
                val predicate = parseOr()
                expect(")")
                return predicate
            }
            return parseComparison()
        }

        private fun parseComparison(): Predicate {
            val field = nextToken("expected a predicate field")
            val comparisonToken = nextToken("expected a comparison after '$field'")
            val comparison = Comparison.parse(comparisonToken, lineNumber)
            val value = nextToken("expected a value after '$comparisonToken'")

            return when (field) {
                "interval" -> {
                    val match = durationPattern.matchEntire(value)
                        ?: VocabWritingAssistConfiguration.invalid(
                            lineNumber,
                            "interval values must be durations using m, h, or d"
                        )
                    val durationValue = match.groupValues[1].toDouble()
                    val unit = when (match.groupValues[2]) {
                        "m" -> DurationUnit.MINUTES
                        "h" -> DurationUnit.HOURS
                        "d" -> DurationUnit.DAYS
                        else -> VocabWritingAssistConfiguration.invalid(
                            lineNumber,
                            "unsupported interval duration unit"
                        )
                    }
                    DurationPredicate(comparison, durationValue.toDuration(unit))
                }

                "session_repeats" -> {
                    val threshold = value.toIntOrNull()
                        ?: VocabWritingAssistConfiguration.invalid(
                            lineNumber,
                            "session_repeats requires an integer value"
                        )
                    RepeatCountPredicate(comparison, threshold)
                }

                "fsrs.difficulty" -> {
                    val threshold = value.toDoubleOrNull()
                        ?.takeIf { it.isFinite() }
                        ?: VocabWritingAssistConfiguration.invalid(
                            lineNumber,
                            "fsrs.difficulty requires a decimal value"
                        )
                    DifficultyPredicate(comparison, threshold)
                }

                "fsrs.status" -> {
                    if (comparison != Comparison.Equal) {
                        VocabWritingAssistConfiguration.invalid(
                            lineNumber,
                            "fsrs.status only supports '=' or '=='"
                        )
                    }
                    val status = FsrsCardStatus.entries.firstOrNull {
                        it.name.equals(value, ignoreCase = true)
                    } ?: VocabWritingAssistConfiguration.invalid(
                        lineNumber,
                        "unknown FSRS status '$value'"
                    )
                    StatusPredicate(status)
                }

                else -> VocabWritingAssistConfiguration.invalid(
                    lineNumber,
                    "unknown predicate field '$field'"
                )
            }
        }

        private fun consume(token: String): Boolean {
            if (tokens.getOrNull(position) != token) return false
            position++
            return true
        }

        private fun expect(token: String) {
            if (!consume(token)) {
                VocabWritingAssistConfiguration.invalid(lineNumber, "expected '$token'")
            }
        }

        private fun nextToken(error: String): String =
            tokens.getOrNull(position++)
                ?: VocabWritingAssistConfiguration.invalid(lineNumber, error)
    }

    companion object {
        private val tokenPattern = Regex(
            """\s*(<=|>=|==|=|<|>|\(|\)|AND\b|OR\b|[A-Za-z_][A-Za-z0-9_.]*|\d+(?:\.\d+)?[mhd]?)"""
        )
        private val durationPattern = Regex("""^(\d+(?:\.\d+)?)([mhd])$""")
        private val assistPattern = Regex("""^([a-z_]+)(?:\((\d+(?:\.\d+)?)\))?$""")

        fun parse(configText: String): VocabWritingAssistConfiguration {
            val rules = configText.lineSequence()
                .mapIndexedNotNull { index, rawLine ->
                    val line = rawLine.substringBefore('#').trim()
                    if (line.isEmpty()) return@mapIndexedNotNull null

                    val parts = line.split(':', limit = 2)
                    require(parts.size == 2) {
                        "Invalid vocab writing assist rule on line ${index + 1}: expected ':'"
                    }

                    val predicate = PredicateParser(
                        expression = parts[0].trim(),
                        lineNumber = index + 1
                    ).parse()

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
                        if (value == "none") {
                            null
                        } else {
                            parseAssist(value, index + 1)
                        }
                    }.toSet()

                    Rule(predicate, assists)
                }
                .toList()

            return VocabWritingAssistConfiguration(rules)
        }

        private fun parseAssist(value: String, lineNumber: Int): VocabWritingAssist {
            val match = assistPattern.matchEntire(value)
                ?: throw IllegalArgumentException(
                    "Invalid vocab writing assist '$value' on line $lineNumber"
                )
            val name = match.groupValues[1]
            val argument = match.groupValues[2].takeIf { it.isNotEmpty() }?.toDouble()

            fun fraction(default: Double? = null): Double {
                val parsed = argument ?: default
                    ?: throw IllegalArgumentException(
                        "Vocab writing assist '$name' requires a fraction on line $lineNumber"
                    )
                require(parsed in 0.0..1.0) {
                    "Vocab writing assist '$name' fraction must be between 0.0 and 1.0 on line $lineNumber"
                }
                return parsed
            }

            return when (name) {
                "start_dots" -> {
                    require(argument == null) {
                        "Vocab writing assist 'start_dots' does not accept an argument on line $lineNumber"
                    }
                    VocabWritingAssist.StartDots
                }

                "trace_strokes" -> VocabWritingAssist.TraceStrokes(fraction(default = 1.0))
                "slider_trace" -> VocabWritingAssist.SliderTrace(fraction())
                else -> throw IllegalArgumentException(
                    "Unknown vocab writing assist '$name' on line $lineNumber"
                )
            }
        }

        private fun tokenize(expression: String, lineNumber: Int): List<String> {
            val tokens = mutableListOf<String>()
            var consumedThrough = 0
            tokenPattern.findAll(expression).forEach { match ->
                if (!expression.substring(consumedThrough, match.range.first).isBlank()) {
                    invalid(lineNumber, "invalid predicate syntax")
                }
                tokens += match.value.trim()
                consumedThrough = match.range.last + 1
            }
            if (!expression.substring(consumedThrough).isBlank()) {
                invalid(lineNumber, "invalid predicate syntax")
            }
            return tokens
        }

        private fun invalid(lineNumber: Int, reason: String): Nothing =
            throw IllegalArgumentException(
                "Invalid vocab writing assist predicate on line $lineNumber: $reason"
            )
    }
}

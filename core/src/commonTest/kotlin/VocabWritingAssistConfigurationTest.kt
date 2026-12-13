import ua.syt0r.kanji.core.srs.fsrs.FsrsCardStatus
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabWritingAssist
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabWritingAssistConfiguration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.test.assertFailsWith

class VocabWritingAssistConfigurationTest {

    @Test
    fun usesTheFirstMatchingRuleAndSupportsAllAssistCombinations() {
        val config = VocabWritingAssistConfiguration.parse(
            """
                # Inline comments and blank lines are allowed.
                <1m: start_dots, trace_strokes
                <10m: trace_strokes
                >=1h: none
                >30m: start_dots
            """.trimIndent()
        )

        assertEquals(
            setOf(VocabWritingAssist.StartDots, VocabWritingAssist.TraceStrokes()),
            config.assistsFor(30.seconds)
        )
        assertEquals(
            setOf(VocabWritingAssist.TraceStrokes()),
            config.assistsFor(5.minutes)
        )
        assertEquals(
            setOf(VocabWritingAssist.StartDots),
            config.assistsFor(45.minutes)
        )
        assertEquals(emptySet(), config.assistsFor(2.hours))
        assertEquals(emptySet(), config.assistsFor(2.days))
    }

    @Test
    fun supportsHoursDaysAndInclusiveComparisons() {
        val config = VocabWritingAssistConfiguration.parse(
            """
                <=1h: trace_strokes
                =1d: start_dots
            """.trimIndent()
        )

        assertEquals(
            setOf(VocabWritingAssist.TraceStrokes()),
            config.assistsFor(1.hours)
        )
        assertEquals(
            setOf(VocabWritingAssist.StartDots),
            config.assistsFor(1.days)
        )
        assertEquals(emptySet(), config.assistsFor(2.days))
    }

    @Test
    fun rejectsUnknownAssistValues() {
        assertFailsWith<IllegalArgumentException> {
            VocabWritingAssistConfiguration.parse("<1m: unknown_assist")
        }
    }

    @Test
    fun supportsBooleanExpressionsWithParenthesesAndAndPrecedence() {
        val config = VocabWritingAssistConfiguration.parse(
            """
                interval < 2m OR interval < 10m AND session_repeats >= 2: start_dots
                (fsrs.status == relearning OR fsrs.difficulty >= 8.5) AND session_repeats >= 1: trace_strokes
            """.trimIndent()
        )

        assertEquals(
            setOf(VocabWritingAssist.StartDots),
            config.assistsFor(interval = 5.minutes, sessionRepeats = 2)
        )
        assertEquals(
            setOf(VocabWritingAssist.StartDots),
            config.assistsFor(interval = 1.minutes, sessionRepeats = 0)
        )
        assertEquals(
            setOf(VocabWritingAssist.TraceStrokes()),
            config.assistsFor(
                interval = 5.minutes,
                sessionRepeats = 1,
                fsrsStatus = FsrsCardStatus.Review,
                fsrsDifficulty = 8.5
            )
        )
        assertEquals(
            setOf(VocabWritingAssist.TraceStrokes()),
            config.assistsFor(
                interval = 5.minutes,
                sessionRepeats = 1,
                fsrsStatus = FsrsCardStatus.Relearning
            )
        )
        assertEquals(
            emptySet(),
            config.assistsFor(
                interval = 5.minutes,
                sessionRepeats = 0,
                fsrsStatus = FsrsCardStatus.Review,
                fsrsDifficulty = 9.0
            )
        )
    }

    @Test
    fun sessionRepeatPredicateDoesNotMatchTheFirstReviewOrMissingDifficulty() {
        val config = VocabWritingAssistConfiguration.parse(
            """
                session_repeats >= 1: start_dots
                fsrs.difficulty >= 8.5: trace_strokes
            """.trimIndent()
        )

        assertEquals(emptySet(), config.assistsFor(interval = 1.minutes))
        assertEquals(
            setOf(VocabWritingAssist.StartDots),
            config.assistsFor(interval = 1.minutes, sessionRepeats = 1)
        )
        assertEquals(
            setOf(VocabWritingAssist.TraceStrokes()),
            config.assistsFor(interval = 1.minutes, fsrsDifficulty = 8.5)
        )
    }

    @Test
    fun rejectsInvalidStatusComparisonsAndDurationUseOnOtherFields() {
        assertFailsWith<IllegalArgumentException> {
            VocabWritingAssistConfiguration.parse("fsrs.status > review: none")
        }
        assertFailsWith<IllegalArgumentException> {
            VocabWritingAssistConfiguration.parse("session_repeats >= 2m: none")
        }
    }

    @Test
    fun parsesParameterizedTraceAssistsAndDefaultsBareTraceToAllStrokes() {
        val config = VocabWritingAssistConfiguration.parse(
            """
                fsrs.status == new: trace_strokes
                session_repeats >= 1: trace_strokes(0.01), slider_trace(0.5)
            """.trimIndent()
        )

        assertEquals(
            setOf(VocabWritingAssist.TraceStrokes()),
            config.assistsFor(interval = 0.seconds, fsrsStatus = FsrsCardStatus.New)
        )
        assertEquals(
            setOf(
                VocabWritingAssist.TraceStrokes(fraction = 0.01),
                VocabWritingAssist.SliderTrace(defaultFraction = 0.5)
            ),
            config.assistsFor(
                interval = 0.seconds,
                sessionRepeats = 1,
                fsrsStatus = FsrsCardStatus.Review
            )
        )
    }

    @Test
    fun rejectsInvalidTraceAssistFractionsAndMissingSliderFraction() {
        assertFailsWith<IllegalArgumentException> {
            VocabWritingAssistConfiguration.parse("interval == 0m: trace_strokes(1.1)")
        }
        assertFailsWith<IllegalArgumentException> {
            VocabWritingAssistConfiguration.parse("interval == 0m: slider_trace")
        }
    }
}

import kotlinx.datetime.Instant
import ua.syt0r.kanji.core.srs.SrsCard
import ua.syt0r.kanji.core.srs.fsrs.FsrsCard
import ua.syt0r.kanji.core.srs.fsrs.FsrsCardParams
import ua.syt0r.kanji.core.srs.fsrs.FsrsCardStatus
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.shouldShowVocabWritingStrokeStartDots
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class VocabPracticeStrokeGuideTest {

    @Test
    fun showsDotsOnlyForExistingCardsUnderTenMinutes() {
        assertFalse(SrsCard(newCard()).shouldShowVocabWritingStrokeStartDots())
        assertTrue(SrsCard(existingCard(5.minutes)).shouldShowVocabWritingStrokeStartDots())
        assertFalse(SrsCard(existingCard(10.minutes)).shouldShowVocabWritingStrokeStartDots())
    }

    private fun newCard() = FsrsCard(
        status = FsrsCardStatus.New,
        params = FsrsCardParams.New,
        interval = Duration.ZERO,
        lapses = 0,
        repeats = 0
    )

    private fun existingCard(interval: Duration) = FsrsCard(
        status = FsrsCardStatus.Relearning,
        params = FsrsCardParams.Existing(
            difficulty = 5.0,
            stability = 1.0,
            reviewTime = Instant.fromEpochMilliseconds(0)
        ),
        interval = interval,
        lapses = 1,
        repeats = 1
    )
}

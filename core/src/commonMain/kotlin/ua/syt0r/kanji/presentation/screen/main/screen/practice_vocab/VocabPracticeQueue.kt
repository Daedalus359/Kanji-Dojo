package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.async
import org.jetbrains.compose.resources.ExperimentalResourceApi
import ua.syt0r.kanji.Res
import ua.syt0r.kanji.core.analytics.AnalyticsManager
import ua.syt0r.kanji.core.srs.SrsCardRepository
import ua.syt0r.kanji.core.srs.SrsScheduler
import ua.syt0r.kanji.core.srs.fsrs.FsrsCardParams
import ua.syt0r.kanji.core.time.TimeUtils
import ua.syt0r.kanji.core.user_data.database.ReviewHistoryRepository
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.BasePracticeQueue
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeQueue
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeItemData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeQueueItem
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeQueueItemDescriptor
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabPracticeQueueState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabSummaryItem
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabWritingAssistConfiguration
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.use_case.GetVocabPracticeFlashcardDataUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.use_case.GetVocabPracticeReadingDataUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.use_case.GetVocabPracticeSummaryItemUseCase
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.use_case.GetVocabPracticeWritingDataUseCase

import kotlinx.datetime.Instant
import ua.syt0r.kanji.core.srs.LetterPracticeType
import ua.syt0r.kanji.core.srs.SrsPracticeType
import ua.syt0r.kanji.core.user_data.database.ReviewHistoryItem
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWritingReview
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

import ua.syt0r.kanji.core.srs.withDueDateNotAfter

typealias VocabPracticeQueue = PracticeQueue<VocabPracticeQueueState, VocabPracticeQueueItemDescriptor>

private typealias BaseVocabPracticeQueue =
        BasePracticeQueue<VocabPracticeQueueState, VocabPracticeQueueItemDescriptor, VocabPracticeQueueItem, VocabSummaryItem>

class DefaultVocabPracticeQueue(
    private val coroutineScope: CoroutineScope,
    timeUtils: TimeUtils,
    srsCardRepository: SrsCardRepository,
    srsScheduler: SrsScheduler,
    private val getFlashcardReviewStateUseCase: GetVocabPracticeFlashcardDataUseCase,
    private val getReadingReviewStateUseCase: GetVocabPracticeReadingDataUseCase,
    private val getWritingReviewStateUseCase: GetVocabPracticeWritingDataUseCase,
    private val getSummaryItemUseCase: GetVocabPracticeSummaryItemUseCase,
    reviewHistoryRepository: ReviewHistoryRepository,
    analyticsManager: AnalyticsManager
) : BaseVocabPracticeQueue(
    practiceScope = coroutineScope,
    timeUtils = timeUtils,
    srsCardRepository = srsCardRepository,
    reviewHistoryRepository = reviewHistoryRepository,
    srsScheduler = srsScheduler,
    analyticsManager = analyticsManager
), VocabPracticeQueue {

    private val vocabWritingAssistConfiguration by lazy {
        coroutineScope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
            loadVocabWritingAssistConfiguration()
        }
    }

    @OptIn(ExperimentalResourceApi::class)
    private suspend fun loadVocabWritingAssistConfiguration() =
        VocabWritingAssistConfiguration.parse(
            Res.readBytes("files/vocab_writing_assist_config.txt").decodeToString()
        )

    override suspend fun VocabPracticeQueueItemDescriptor.toQueueItem(): VocabPracticeQueueItem {
        val srsCardKey = practiceType.dataType.toSrsKey(cardId)
        val existingSrsCard = srsCardRepository.get(srsCardKey)
        return VocabPracticeQueueItem(
            descriptor = this,
            srsCardKey = srsCardKey,
            srsCard = existingSrsCard ?: srsScheduler.newCard(),
            deckId = deckId,
            repeats = 0,
            totalMistakes = 0,
            data = coroutineScope.async(Dispatchers.IO, start = CoroutineStart.LAZY) {
                when (this@toQueueItem) {
                    is VocabPracticeQueueItemDescriptor.Flashcard -> {
                        getFlashcardReviewStateUseCase(this@toQueueItem)
                    }

                    is VocabPracticeQueueItemDescriptor.ReadingPicker -> {
                        getReadingReviewStateUseCase(this@toQueueItem)
                    }

                    is VocabPracticeQueueItemDescriptor.Writing -> {
                        getWritingReviewStateUseCase(this@toQueueItem)
                    }
                }
            }
        )
    }

    override fun createSummaryItem(queueItem: VocabPracticeQueueItem, totalReviews: Deferred<Int>): VocabSummaryItem {
        return getSummaryItemUseCase(queueItem, totalReviews)
    }

    override fun getLoadingState(): VocabPracticeQueueState = VocabPracticeQueueState.Loading

    override suspend fun getReviewState(
        item: VocabPracticeQueueItem,
        answers: PracticeAnswers
    ): VocabPracticeQueueState {
        val itemData = item.data.await()
        val reviewState = when (itemData) {
            is VocabPracticeItemData.Writing -> itemData.toReviewState(
                coroutineScope = coroutineScope,
                assists = vocabWritingAssistConfiguration.await()
                    .assistsFor(
                        interval = item.srsCard.interval,
                        sessionRepeats = item.repeats,
                        fsrsStatus = item.srsCard.fsrsCard.status,
                        fsrsDifficulty = (item.srsCard.fsrsCard.params as? FsrsCardParams.Existing)
                            ?.difficulty
                    )
            )

            else -> itemData.toReviewState(coroutineScope)
        }

        return VocabPracticeQueueState.Review(
            progress = getProgress(),
            state = reviewState,
            answers = answers
        )
    }

    override fun getSummaryState(): VocabPracticeQueueState {
        return VocabPracticeQueueState.Summary(
            duration = timeUtils.now() - practiceStartInstant,
            items = summaryItems.values.toList()
        )
    }

    override suspend fun onAnswerSubmitted(
        item: VocabPracticeQueueItem,
        answer: PracticeAnswer,
        reviewTime: Instant,
        reviewDuration: Duration
    ) {
        if (item.descriptor !is VocabPracticeQueueItemDescriptor.Writing) {
            return
        }

        /*
         * Grade 1 is FSRS "Again". A character is credited only when:
         *
         * 1. the word-writing answer was not Again, and
         * 2. the stroke evaluator marked that character as correct.
         *
         * Hard, Good, and Easy are all considered successfully completed
         * word reviews.
         */
        if (answer.srsAnswer.grade <= AGAIN_GRADE) {
            return
        }

        answer.characterWritingReviews
            .asSequence()
            .filter { it.isCorrect }
            .filter { it.character.isNotEmpty() }
            .distinctBy { it.character }
            .forEach { characterReview ->
                saveCharacterWritingReview(
                    characterReview = characterReview,
                    answer = answer,
                    reviewTime = reviewTime,
                    deckId = item.deckId
                )
            }
    }

    private suspend fun saveCharacterWritingReview(
        characterReview: CharacterWritingReview,
        answer: PracticeAnswer,
        reviewTime: Instant,
        deckId: Long
    ) {
        val characterKey = LetterPracticeType.Writing.toSrsKey(
            characterReview.character
        )

        val currentCard = srsCardRepository.get(characterKey)
            ?: srsScheduler.newCard()

        val characterSrsAnswer = srsScheduler
            .answers(currentCard, reviewTime)
            .all()
            .firstOrNull { it.grade == answer.srsAnswer.grade }
            ?: return

        val calculatedCharacterDueDate =
            characterSrsAnswer.card.expectedReview ?: return

        val previousCharacterDueDate = currentCard.expectedReview

        val wordDueDate = answer.srsAnswer.card.expectedReview

        
        val newDueDate = when {
            previousCharacterDueDate == null && wordDueDate == null ->
                calculatedCharacterDueDate

            else -> {
                val previousDue = previousCharacterDueDate ?: Instant.DISTANT_PAST
                val wordDue = wordDueDate ?: Instant.DISTANT_PAST
                maxOf(
                    previousDue, //don't make a char due sooner after a word review
                    minOf(
                        calculatedCharacterDueDate, 
                        maxOf(previousDue, wordDue)//if increasing due date, don't go beyond the new word due date
                    )
                )
            }
        }

        val cappedCharacterCard = characterSrsAnswer.card
            .withDueDateNotAfter(
                dueDate = newDueDate,
                reviewTime = reviewTime
            )

        srsCardRepository.update(
            key = characterKey,
            card = cappedCharacterCard
        )

        reviewHistoryRepository.addReview(
            ReviewHistoryItem(
                key = characterKey.itemKey,
                practiceType = SrsPracticeType.LetterWriting.value,
                timestamp = reviewTime,
                duration = Duration.ZERO,
                grade = characterSrsAnswer.grade,
                mistakes = characterReview.mistakes,
                deckId = deckId
            )
        )
    }

    private companion object {
        private const val AGAIN_GRADE = 1
    }

}
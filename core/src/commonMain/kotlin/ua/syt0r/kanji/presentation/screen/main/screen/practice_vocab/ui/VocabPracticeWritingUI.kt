package ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowOutward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import ua.syt0r.kanji.core.app_data.data.JapaneseWord
import ua.syt0r.kanji.presentation.common.AutopaddedScrollableColumn
import ua.syt0r.kanji.presentation.common.theme.extraColorScheme
import ua.syt0r.kanji.presentation.common.ui.CenteredBoxWithSide
import ua.syt0r.kanji.presentation.common.ui.LocalOrientation
import ua.syt0r.kanji.presentation.common.ui.Orientation
import ua.syt0r.kanji.presentation.common.ui.kanji.KanjiSize
import ua.syt0r.kanji.presentation.common.ui.kanji.KanjiStrokeMask
import ua.syt0r.kanji.presentation.common.ui.kanji.getCharacterStrokeCountForFraction
import ua.syt0r.kanji.presentation.common.ui.kanji.getCharacterStrokeMask
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWriter
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWriterDecorations
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWritingProgress
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ExpandablePracticeAnswerButtonsRow
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.ExpandableVocabPracticeAnswersRowState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswer
import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.PracticeAnswers
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabCharacterWritingData
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabReviewState
import ua.syt0r.kanji.presentation.screen.main.screen.practice_vocab.data.VocabWritingAssist

import ua.syt0r.kanji.presentation.screen.main.screen.practice_common.CharacterWritingReview
import kotlin.math.roundToInt

@Composable
fun VocabPracticeWritingUI(
    reviewState: VocabReviewState.Writing,
    answers: PracticeAnswers,
    answerSelected: (PracticeAnswer) -> Unit,
    onInfoClick: () -> Unit,
    onFeedbackClick: (JapaneseWord) -> Unit
) {

    AutoSwitchSelectedItemLaunchedEffect(reviewState)

    //val handleAnswer = { answer: PracticeAnswer ->
    //    val updatedAnswer = answer.copy(
    //        mistakes = reviewState.charactersData
    //            .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
    //            .map { it.writerState.progress.value }
    //            .filterIsInstance<CharacterWritingProgress.Completed>()
    //            .sumOf { it.mistakes }
    //    )
    //    answerSelected(updatedAnswer)
    //}
    val handleAnswer = { answer: PracticeAnswer ->
        val completedCharacters = reviewState.charactersData
            .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
            .mapNotNull { characterData ->
                val progress = characterData.writerState.progress.value
                    as? CharacterWritingProgress.Completed
                    ?: return@mapNotNull null

                CharacterWritingReview(
                    character = characterData.character,
                    mistakes = progress.mistakes,
                    isCorrect = progress.isCorrect
                )
            }

        val updatedAnswer = answer.copy(
            mistakes = completedCharacters.sumOf { it.mistakes },
            characterWritingReviews = completedCharacters
        )

        answerSelected(updatedAnswer)
    }    

    val revealAnswer = remember(reviewState) {
        derivedStateOf {
            reviewState.charactersData.filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                .all { it.writerState.progress.value is CharacterWritingProgress.Completed }
        }
    }

    val showAnswerButtons = remember(reviewState) {
        derivedStateOf {
            reviewState.charactersData.filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                .all { it.writerState.progress.value is CharacterWritingProgress.Completed.Idle }
        }
    }

    val updatedState = rememberUpdatedState(showAnswerButtons to answers)

    val answersRowState = remember {
        derivedStateOf {
            val (updatedShowNextButtonState, updatedAnswers) = updatedState.value
            ExpandableVocabPracticeAnswersRowState(
                answers = updatedAnswers,
                showButton = updatedShowNextButtonState.value
            )
        }
    }

    val selectedReviewState = rememberUpdatedState(reviewState.selected.value)

    Box(
        modifier = Modifier.fillMaxSize()
    ) {

        when (LocalOrientation.current) {
            Orientation.Portrait -> {
                AutopaddedScrollableColumn(
                    modifier = Modifier.fillMaxSize(),
                    bottomOverlayContent = {
                        Input(
                            state = selectedReviewState,
                            assists = reviewState.assists,
                            modifier = Modifier.fillMaxWidth()
                                .padding(20.dp)
                                .wrapContentSize()
                                .widthIn(max = 400.dp)
                                .aspectRatio(1f, matchHeightConstraintsFirst = true)
                        )
                    }
                ) {

                    Progress(
                        reviewState = reviewState,
                        onInfoClick = onInfoClick,
                        revealAnswer = revealAnswer,
                        modifier = Modifier.fillMaxSize().padding(20.dp)
                    )

                }
            }

            Orientation.Landscape -> {
                Row {

                    Progress(
                        reviewState = reviewState,
                        onInfoClick = onInfoClick,
                        revealAnswer = revealAnswer,
                        modifier = Modifier.weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(20.dp)
                    )

                    Input(
                        state = selectedReviewState,
                        assists = reviewState.assists,
                        modifier = Modifier.weight(1f)
                            .fillMaxHeight()
                            .padding(20.dp)
                            .wrapContentSize()
                            .widthIn(max = 400.dp)
                            .aspectRatio(1f, matchHeightConstraintsFirst = true)
                    )

                }
            }
        }

        ExpandablePracticeAnswerButtonsRow(
            state = answersRowState,
            onClick = handleAnswer,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

    }

}

@Composable
private fun Progress(
    reviewState: VocabReviewState.Writing,
    revealAnswer: State<Boolean>,
    onInfoClick: () -> Unit,
    modifier: Modifier,
) {

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {

        CenteredBoxWithSide(
            modifier = Modifier,
            placeSideContentAtStart = false,
            centerContent = {
                Text(
                    text = reviewState.meaning,
                    style = MaterialTheme.typography.displaySmall,
                    textAlign = TextAlign.Center
                )
            },
            sideContent = {
                IconButton(
                    enabled = revealAnswer.value,
                    onClick = onInfoClick
                ) {
                    Icon(Icons.Default.ArrowOutward, null)
                }
            },
        )

        if (reviewState.showKanaReading) {
            Text(
                text = reviewState.kanaReading,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
        }

        val lazyListState = rememberLazyListState()
        LaunchedEffect(lazyListState) {
            snapshotFlow { lazyListState.layoutInfo.totalItemsCount }
                .collect { count ->
                    val visible = reviewState.charactersData.filter(::isCharacterVisible)
                    println(
                        "DBG layoutItems=$count visible=${visible.size} " +
                            "chars=${visible.map { it.character }}"
                    )
                }
        }


        AutoscrollCharacterIndicatorRowLaunchedEffect(reviewState, lazyListState)

        LazyRow(
            modifier = Modifier,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            state = lazyListState
        ) {
            items(
                items = reviewState.charactersData.filter(::isCharacterVisible)
            ) { characterData ->
                CharacterStateIndicator(
                    characterData = characterData,
                    selectedState = reviewState.selected
                )
            }

            item {
                val currentCharacter = reviewState.charactersData
                    .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                    .firstOrNull { characterData ->
                        !(characterData.writerState.progress.value
                            is CharacterWritingProgress.Completed)
                    }

                if (currentCharacter != null) {
                    CharacterStateIndicator(
                        characterData = currentCharacter,
                        selectedState = reviewState.selected
                    )
                }
            }
        }
    }

}

@Composable
private fun Input(
    state: State<VocabCharacterWritingData>,
    assists: Set<VocabWritingAssist>,
    modifier: Modifier
) {
    val characterData = state.value as? VocabCharacterWritingData.WithStrokes

    val sliderTrace = assists.filterIsInstance<VocabWritingAssist.SliderTrace>().firstOrNull()
    val traceStrokes = assists.filterIsInstance<VocabWritingAssist.TraceStrokes>().firstOrNull()
    val traceFraction = sliderTrace?.defaultFraction ?: traceStrokes?.fraction
    val totalStrokes = characterData?.writerState?.strokes?.size ?: 0
    val defaultStrokeCount = traceFraction?.let {
        getCharacterStrokeCountForFraction(totalStrokes, it)
    } ?: 0

    var previewStrokeCount by remember(characterData, defaultStrokeCount) {
        mutableIntStateOf(defaultStrokeCount)
    }

    Column(modifier = modifier) {

        CharacterWriterDecorations(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = remember {
                derivedStateOf {
                    state.value.let { it as? VocabCharacterWritingData.WithStrokes }?.writerState
                }
            }
        ) {
            Crossfade(
                targetState = state.value
            ) {
                when (it) {
                    is VocabCharacterWritingData.NoStrokes -> {}
                    is VocabCharacterWritingData.WithStrokes -> {
                        WritingCharacterInput(
                            characterData = it,
                            assists = assists,
                            previewStrokeCount = previewStrokeCount
                        )
                    }
                }
            }
        }

        if (sliderTrace != null && totalStrokes > 0) {
            Slider(
                value = previewStrokeCount.toFloat(),
                onValueChange = { previewStrokeCount = it.roundToInt() },
                valueRange = 0f..totalStrokes.toFloat(),
                steps = (totalStrokes - 1).coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}


@Composable
private fun WritingCharacterInput(
    characterData: VocabCharacterWritingData.WithStrokes,
    assists: Set<VocabWritingAssist>,
    previewStrokeCount: Int
) {
    val sliderTrace = assists.filterIsInstance<VocabWritingAssist.SliderTrace>().firstOrNull()
    val traceStrokes = assists.filterIsInstance<VocabWritingAssist.TraceStrokes>().firstOrNull()
    val traceFraction = sliderTrace?.defaultFraction ?: traceStrokes?.fraction

    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().weight(1f)
        ) {
            val drawingAreaSize = minOf(maxWidth, maxHeight)
            Box(
                modifier = Modifier.size(drawingAreaSize).align(Alignment.Center)
            ) {
                if (traceFraction != null) {
                    KanjiStrokeMask(
                        strokes = getCharacterStrokeMask(
                            strokes = characterData.writerState.strokes,
                            strokeCount = previewStrokeCount
                        ),
                        modifier = Modifier.fillMaxSize(),
                        strokeColor = MaterialTheme.colorScheme.onSurface,
                        alpha = 0.35f
                    )
                }
                CharacterWriter(
                    state = characterData.writerState,
                    modifier = Modifier.fillMaxSize()
                )
                if (VocabWritingAssist.StartDots in assists) {
                    StrokeStartDots(characterData.strokeStartPoints)
                }
            }
        }
    }
}


@Composable
private fun StrokeStartDots(points: List<Offset>) {
    val color = MaterialTheme.extraColorScheme.success
    Canvas(Modifier.fillMaxSize()) {
        val scaleX = size.width / KanjiSize
        val scaleY = size.height / KanjiSize
        points.forEach { point ->
            drawCircle(
                color = color,
                radius = 3.dp.toPx(),
                center = Offset(point.x * scaleX, point.y * scaleY)
            )
        }
    }
}

private enum class CharacterWritingDisplayState { NoWritingData, Writing, Correct, Failed }

private fun isCharacterVisible(
    characterData: VocabCharacterWritingData
): Boolean {
    return characterData is VocabCharacterWritingData.WithStrokes &&
        characterData.writerState.progress.value is CharacterWritingProgress.Completed
}

@Composable
private fun CharacterStateIndicator(
    characterData: VocabCharacterWritingData,
    selectedState: MutableState<VocabCharacterWritingData>
) {

    val state = when (characterData) {
        is VocabCharacterWritingData.NoStrokes -> {
            CharacterWritingDisplayState.NoWritingData
        }

        is VocabCharacterWritingData.WithStrokes -> {
            when (val status = characterData.writerState.progress.value) {
                CharacterWritingProgress.Writing -> {
                    CharacterWritingDisplayState.Writing
                }

                is CharacterWritingProgress.Completed -> {
                    if (status.isCorrect) CharacterWritingDisplayState.Correct
                    else CharacterWritingDisplayState.Failed
                }

            }
        }
    }

    val borderColor = when (state) {
        CharacterWritingDisplayState.NoWritingData,
        CharacterWritingDisplayState.Writing -> MaterialTheme.colorScheme.surfaceVariant

        CharacterWritingDisplayState.Failed -> MaterialTheme.colorScheme.error
        CharacterWritingDisplayState.Correct -> MaterialTheme.extraColorScheme.success
    }

    val textColor = when (state) {
        CharacterWritingDisplayState.NoWritingData -> MaterialTheme.colorScheme
            .onSurface.copy(alpha = 0.6f)

        CharacterWritingDisplayState.Writing -> MaterialTheme.colorScheme.surfaceVariant
        CharacterWritingDisplayState.Correct,
        CharacterWritingDisplayState.Failed -> MaterialTheme.colorScheme.onSurface
    }

    Column(
        modifier = Modifier.width(IntrinsicSize.Max),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {

        Text(
            text = if (characterData.character.isEmpty()) " " else characterData.character,
            color = textColor,
            modifier = Modifier
                .size(40.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    enabled = state != CharacterWritingDisplayState.NoWritingData
                ) { selectedState.value = characterData }
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(2.dp, borderColor, MaterialTheme.shapes.small)
                .wrapContentSize()
        )

        Box(
            Modifier.fillMaxWidth()
                .height(2.dp)
                .padding(horizontal = 4.dp)
                .clip(CircleShape)
                .background(
                    when (characterData == selectedState.value) {
                        true -> MaterialTheme.colorScheme.onSurface
                        false -> MaterialTheme.colorScheme.surface
                    }
                )
        )

    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@Composable
private fun AutoSwitchSelectedItemLaunchedEffect(reviewState: VocabReviewState.Writing) {
    LaunchedEffect(reviewState) {
        val completedItemIndexes = mutableSetOf<Int>()
        val selectedStateToIndexFlow = snapshotFlow {
            val selected = reviewState.selected.value
            val index = reviewState.charactersData.indexOf(selected)
            selected to index
        }

        selectedStateToIndexFlow.filter { (state, index) -> !completedItemIndexes.contains(index) }
            // Filters selected data with completed statuses only
            .flatMapLatest { (state: VocabCharacterWritingData, index: Int) ->
                if (state !is VocabCharacterWritingData.WithStrokes)
                    return@flatMapLatest flow<Int> { }

                val writingStatusFlow = snapshotFlow { state.writerState.progress.value }
                writingStatusFlow.filterIsInstance<CharacterWritingProgress.Completed>()
                    .map { index }
            }
            .onEach { index ->
                completedItemIndexes.add(index)
                delay(800)
                val nextState = reviewState.charactersData
                    .filterIsInstance<VocabCharacterWritingData.WithStrokes>()
                    .find { it.writerState.progress.value !is CharacterWritingProgress.Completed }
                    ?: return@onEach
                reviewState.selected.value = nextState
            }
            .collect()
    }
}

//@Composable
//fun AutoscrollCharacterIndicatorRowLaunchedEffect(
//    reviewState: VocabReviewState.Writing,
//    lazyListState: LazyListState
//) {
//    LaunchedEffect(reviewState) {
//        snapshotFlow { reviewState.selected.value }
//            .collectLatest {
//                val index = reviewState.charactersData.indexOf(it)
//
//                val offset = lazyListState.layoutInfo.visibleItemsInfo.firstOrNull()
  //                  ?.size?.times(3) ?: return@collectLatest
//
//                val firstVisibleItemIndex = lazyListState.firstVisibleItemIndex
//                if (index < firstVisibleItemIndex + 3)
//                    lazyListState.animateScrollToItem(index, -offset)
//
//                val lastVisibleItemIndex = lazyListState.layoutInfo.visibleItemsInfo.last().index
//                if (index > lastVisibleItemIndex - 3)
//                    lazyListState.animateScrollToItem(index, offset)
//            }
//    }
//}

@Composable
fun AutoscrollCharacterIndicatorRowLaunchedEffect(
    reviewState: VocabReviewState.Writing,
    lazyListState: LazyListState
) {
    LaunchedEffect(reviewState) {
        snapshotFlow {
            reviewState.charactersData.filter(::isCharacterVisible)
        }.collectLatest { visibleCharacters ->

            if (visibleCharacters.isEmpty()) {
                return@collectLatest
            }

            val selectedIndex = visibleCharacters.indexOf(reviewState.selected.value)

            val targetIndex = if (selectedIndex >= 0) {
                selectedIndex
            } else {
                visibleCharacters.lastIndex
            }

            lazyListState.animateScrollToItem(targetIndex)
        }
    }
}
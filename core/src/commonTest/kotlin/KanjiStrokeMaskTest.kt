import androidx.compose.ui.graphics.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import ua.syt0r.kanji.presentation.common.ui.kanji.getCharacterStrokeCountForFraction
import ua.syt0r.kanji.presentation.common.ui.kanji.getCharacterStrokeMask

class KanjiStrokeMaskTest {

    @Test
    fun returnsTheRequestedPrefixOfCharacterStrokes() {
        val strokes = listOf(Path(), Path(), Path())

        val mask = getCharacterStrokeMask(strokes, strokeCount = 2)

        assertEquals(2, mask.size)
        assertSame(strokes[0], mask[0])
        assertSame(strokes[1], mask[1])
    }

    @Test
    fun clampsStrokeCountToAvailableStrokes() {
        val strokes = listOf(Path(), Path())

        assertEquals(2, getCharacterStrokeMask(strokes, strokeCount = 5).size)
        assertEquals(0, getCharacterStrokeMask(strokes, strokeCount = -1).size)
    }

    @Test
    fun roundsFractionalStrokeCountsUp() {
        assertEquals(2, getCharacterStrokeCountForFraction(totalStrokes = 3, fraction = 0.5))
        assertEquals(1, getCharacterStrokeCountForFraction(totalStrokes = 5, fraction = 0.01))
        assertEquals(0, getCharacterStrokeCountForFraction(totalStrokes = 5, fraction = 0.0))
        assertEquals(5, getCharacterStrokeCountForFraction(totalStrokes = 5, fraction = 1.0))
    }
}

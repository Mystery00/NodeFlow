package app.mystery0.nodeflow.core.designsystem.component

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ImageDragFeedbackTest {
    @Test
    fun upwardAndZeroOffsetKeepImageAndBackgroundIntact() {
        for (offset in listOf(-80f, 0f)) {
            assertThat(imageDragFeedback(offset, 140f)).isEqualTo(ImageDragFeedback(1f, 1f, false))
        }
    }

    @Test
    fun halfwayProgressShrinksAndFadesWithoutDismissal() {
        val halfway = imageDragFeedback(70f, 140f)
        assertThat(halfway.scale).isWithin(0.001f).of(0.89f)
        assertThat(halfway.alpha).isWithin(0.001f).of(0.6f)
        assertThat(halfway.dismiss).isFalse()
    }

    @Test
    fun thresholdIsInclusiveAndVisualsClampAfterIt() {
        assertThat(imageDragFeedback(279f, 280f).dismiss).isFalse()
        val end = imageDragFeedback(280f, 280f)
        assertThat(end.dismiss).isTrue()
        assertThat(end.scale).isWithin(0.001f).of(0.78f)
        assertThat(end.alpha).isWithin(0.001f).of(0.2f)
        assertThat(imageDragFeedback(900f, 280f)).isEqualTo(end)
    }
}

package app.mystery0.nodeflow.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class NodeFlowShapesTest {
    @Test
    fun roundedCornersIncreaseFromControlsToDialogs() {
        with(NodeFlowShapes) {
            assertThat(listOf(extraSmall, small, medium, large, extraLarge))
                .containsExactlyElementsIn(listOf(4, 8, 12, 16, 28).map { RoundedCornerShape(it.dp) })
                .inOrder()
        }
    }
}
